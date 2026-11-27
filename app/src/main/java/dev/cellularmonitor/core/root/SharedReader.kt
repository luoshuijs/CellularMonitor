package dev.cellularmonitor.core.root

import android.os.ParcelFileDescriptor
import android.util.Log
import dev.cellularmonitor.IReaderSession
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread

internal class SharedReader(private val executable: File, private val mode: String) {
    private class Group(val reader: ReaderProcess) {
        val subscribers = mutableSetOf<ReaderSubscriber>()
        var state: String? = null
    }

    private var current: Group? = null
    private var closed = false
    private val sessions = mutableSetOf<ReaderSubscriber>()

    @Synchronized
    fun open(output: ParcelFileDescriptor): IReaderSession {
        try {
            check(!closed) { "Reader service destroyed" }
            val group = current ?: startGroup()
            try {
                val subscriber = ReaderSubscriber(output) { client, code ->
                    synchronized(this) {
                        sessions.remove(client)
                        group.subscribers.remove(client)
                        val exit = stopIfEmpty(group)
                        if (code != 0) code else exit
                    }
                }
                group.state?.let(subscriber::offer)
                subscriber.start()
                group.subscribers.add(subscriber)
                sessions.add(subscriber)
                return subscriber
            } catch (e: Throwable) {
                stopIfEmpty(group)
                throw e
            }
        } catch (e: Throwable) {
            output.close()
            throw e
        }
    }

    private fun startGroup(): Group {
        val group = Group(ReaderProcess.start(executable, mode))
        try {
            thread(name = "reader-$mode") { dispatch(group) }
        } catch (e: Throwable) {
            group.reader.finish()
            throw e
        }
        current = group
        return group
    }

    private fun stopIfEmpty(group: Group): Int {
        if (current !== group || group.subscribers.isNotEmpty()) return 0
        current = null
        return group.reader.finish()
    }

    private fun dispatch(group: Group) {
        var failed = false
        try {
            group.reader.lines.useLines { lines ->
                lines.forEach { line ->
                    val bytes = (line + "\n").toByteArray()
                    synchronized(this) {
                        if (line.startsWith("DCI_STATE ")) group.state = line
                        group.subscribers.forEach { it.offer(bytes) }
                    }
                }
            }
        } catch (e: IOException) {
            synchronized(this) {
                if (current === group) {
                    Log.w("ReaderService", "$mode reader socket failed", e)
                    failed = true
                }
            }
        } finally {
            synchronized(this) {
                if (current === group) {
                    current = null
                    val exit = group.reader.finish()
                    val code = if (failed && exit == 0) 3 else exit
                    if (code != 0) Log.w("ReaderService", "$mode reader exited with code $code")
                    group.subscribers.forEach { it.end(code) }
                }
            }
        }
    }

    @Synchronized
    fun close() {
        closed = true
        sessions.forEach { it.stop() }
    }
}
