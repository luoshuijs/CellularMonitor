package dev.cellularmonitor.core.root

import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants.EAGAIN
import android.system.OsConstants.EINTR
import android.system.OsConstants.EPIPE
import android.system.OsConstants.F_GETFL
import android.system.OsConstants.F_SETFL
import android.system.OsConstants.O_NONBLOCK
import android.system.OsConstants.POLLIN
import android.system.OsConstants.POLLOUT
import android.system.StructPollfd
import android.util.Log
import dev.cellularmonitor.IReaderSession
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CompletableFuture
import kotlin.concurrent.thread

internal class ReaderSubscriber(
    private val output: ParcelFileDescriptor,
    private val finished: (ReaderSubscriber, Int) -> Int
) : IReaderSession.Stub() {
    private val cancel = ParcelFileDescriptor.createPipe()
    private val queue = ArrayBlockingQueue<ByteArray>(32)
    private val done = CompletableFuture<Int>()
    private val eof = ByteArray(0)
    @Volatile private var ending: Int? = null

    fun offer(line: String) = offer((line + "\n").toByteArray())

    @Synchronized
    fun offer(line: ByteArray) {
        if (ending == null && !queue.offer(line)) {
            Log.w("ReaderService", "Closing slow reader subscriber")
            interrupt(3)
        }
    }

    @Synchronized
    fun end(code: Int) {
        if (ending == null) {
            ending = code
            queue.offer(eof)
        }
    }

    @Synchronized
    private fun interrupt(code: Int) {
        if (ending == null) ending = code
        cancel[1].close()
        queue.clear()
        queue.offer(eof)
    }

    override fun stop() = interrupt(0)
    override fun exitCode() = done.get()

    companion object {
        init { System.loadLibrary("readerpipe") }
    }

    private external fun blockBrokenPipeSignal(): Boolean

    fun start() {
        try {
            thread(name = "reader-client") { runWriter() }
        } catch (e: Throwable) {
            cancel.forEach { it.close() }
            throw e
        }
    }

    private fun runWriter() {
        var code = 0
        try {
            forward()
        } catch (e: ErrnoException) {
            if (e.errno != EPIPE) {
                Log.w("ReaderService", "reader subscriber write failed", e)
                code = 3
            }
        } catch (e: Exception) {
            Log.w("ReaderService", "reader subscriber failed", e)
            code = 3
        } finally {
            try {
                // Detach before EOF so a subsequent open starts a fresh last-client subscription.
                val result = finished(this, ending ?: code)
                output.close()
                done.complete(result)
            } catch (e: Throwable) {
                done.completeExceptionally(e)
            } finally {
                output.close()
                cancel[0].close()
                synchronized(this) { cancel[1].close() }
            }
        }
    }

    private fun forward() {
        check(blockBrokenPipeSignal())
        val sink = output.fileDescriptor
        Os.fcntlInt(sink, F_SETFL, Os.fcntlInt(sink, F_GETFL, 0) or O_NONBLOCK)
        val fds = arrayOf(
            StructPollfd().apply { fd = cancel[0].fileDescriptor; events = POLLIN.toShort() },
            StructPollfd().apply { fd = sink; events = POLLOUT.toShort() }
        )
        while (true) {
            if (ending != null && queue.isEmpty()) return
            val line = queue.take()
            if (line === eof) return
            var offset = 0
            while (offset < line.size) {
                try {
                    Os.poll(fds, -1)
                    if (fds[0].revents.toInt() != 0 || fds[1].revents.toInt() and POLLOUT == 0) return
                    offset += Os.write(sink, line, offset, line.size - offset)
                } catch (e: ErrnoException) {
                    if (e.errno != EINTR && e.errno != EAGAIN) throw e
                }
            }
        }
    }
}


