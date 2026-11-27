package dev.cellularmonitor.core.root

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import com.topjohnwu.superuser.ipc.RootService
import dev.cellularmonitor.IReaderService
import dev.cellularmonitor.IReaderSession
import dev.cellularmonitor.R
import java.io.Closeable
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

internal class ReaderConnection private constructor() : ServiceConnection, Closeable {
    private val main = Handler(Looper.getMainLooper())
    private val connected = CompletableFuture<IReaderService>()
    private var session: IReaderSession? = null
    lateinit var inputStream: ParcelFileDescriptor.AutoCloseInputStream
        private set

    override fun onServiceConnected(name: ComponentName, binder: IBinder) {
        connected.complete(IReaderService.Stub.asInterface(binder))
    }

    override fun onServiceDisconnected(name: ComponentName) {
        connected.completeExceptionally(IOException("Root service disconnected"))
    }

    fun exitCode() = checkNotNull(session).exitCode()

    private val closed = java.util.concurrent.atomic.AtomicBoolean()

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        try {
            session?.stop()
        } catch (_: android.os.DeadObjectException) {
        } finally {
            if (::inputStream.isInitialized) inputStream.close()
            main.post { RootService.unbind(this) }
        }
    }

    companion object {
        fun open(context: Context, dci: Boolean): ReaderConnection {
            requireRootShell()
            val connection = ReaderConnection()
            connection.main.post {
                runCatching {
                    RootService.bind(
                        Intent(context, ReaderRootService::class.java),
                        connection
                    )
                }
                    .onFailure { connection.connected.completeExceptionally(it) }
            }
            try {
                val service = connection.connected.get(30, TimeUnit.SECONDS)
                val pipe = ParcelFileDescriptor.createPipe()
                connection.inputStream = ParcelFileDescriptor.AutoCloseInputStream(pipe[0])
                pipe[1].use { connection.session = service.open(dci, it) }
                return connection
            } catch (e: java.util.concurrent.TimeoutException) {
                connection.close()
                throw IOException(context.getString(R.string.root_bind_timeout), e)
            } catch (e: Exception) {
                connection.close()
                throw e
            }
        }
    }
}


