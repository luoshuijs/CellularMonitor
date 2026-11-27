package dev.cellularmonitor.core.root

import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.util.Log
import java.io.BufferedReader
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

internal class ReaderProcess private constructor(
    private val child: Process,
    private val socket: LocalSocket,
    val lines: BufferedReader
) {
    fun finish(): Int {
        runCatching { child.outputStream.close() }
        runCatching { socket.close() }
        return reap(child)
    }

    companion object {
        private fun reap(child: Process): Int {
            if (!child.waitFor(3, TimeUnit.SECONDS)) {
                Log.w("ReaderService", "Reader did not stop, terminating it")
                child.destroyForcibly()
            }
            return child.waitFor()
        }

        fun start(executable: File, mode: String): ReaderProcess {
            val address = "dev.nrmonitor.reader." + UUID.randomUUID()
            val child = ProcessBuilder(executable.path, mode, address).apply {
                environment()["LD_LIBRARY_PATH"] = "/vendor/lib64"
                redirectError(ProcessBuilder.Redirect.INHERIT)
            }.start()
            val socket = LocalSocket()
            try {
                child.inputStream.bufferedReader().use {
                    check(it.readLine() == "READY") { "$mode reader failed to listen" }
                }
                socket.connect(LocalSocketAddress(address, LocalSocketAddress.Namespace.ABSTRACT))
                check(socket.peerCredentials.uid == android.os.Process.myUid()) { "Unexpected reader peer" }
                socket.soTimeout = 5000
                val lines = socket.inputStream.bufferedReader()
                val greeting = lines.readLine()
                check(greeting == "OK") { greeting?.removePrefix("ERROR ") ?: "$mode reader failed to load" }
                socket.soTimeout = 0
                return ReaderProcess(child, socket, lines)
            } catch (e: Throwable) {
                runCatching { socket.close() }
                runCatching { child.outputStream.close() }
                reap(child)
                throw e
            }
        }
    }
}
