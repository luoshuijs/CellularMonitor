package dev.cellularmonitor.data.source

import android.util.Log
import dev.cellularmonitor.R
import dev.cellularmonitor.core.root.ReaderConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

data class NrBeam(val index: Int, val power: Double?, val quality: Double?)

internal class DciCellSource(private val context: android.content.Context) : CellSource {
    override val title = R.string.source_dci
    override val requiresLocation = true

    override fun reports() = callbackFlow {
        val proc = ReaderConnection.open(context, true)
        launch(Dispatchers.IO) {
            try {
                proc.inputStream.bufferedReader().useLines { lines ->
                    for (line in lines) {
                        when {
                            line.startsWith("DCI_FRAME ") -> {
                                val parts = line.split(' ', limit = 3)
                                val at = parts.getOrNull(1)?.toLongOrNull() ?: continue
                                val hex = parts.getOrNull(2) ?: continue
                                if (hex.length !in 32..131070 || hex.length % 2 != 0) continue
                                val frame = ByteArray(hex.length / 2) { i ->
                                    ((hex[2 * i].digitToInt(16) shl 4) or hex[2 * i + 1].digitToInt(
                                        16
                                    )).toByte()
                                }
                                trySend(
                                    B97fDecoder.decode(frame, at)
                                        ?: CellReport(message = context.getString(R.string.format_unknown))
                                )
                            }

                            line.startsWith("DCI_SECURE ") -> {
                                val count = line.substringAfter(' ').toIntOrNull() ?: continue
                                if (count <= 0) continue
                                Log.i("DciCellSource", "Secure NR frames in interval: $count")
                                trySend(CellReport(secureNrFrames = count))
                            }

                            line.startsWith("DCI_STATE ") -> {
                                Log.i("DciCellSource", line)
                                trySend(
                                    CellReport(
                                        message = if (line.endsWith("no_frames"))
                                            context.getString(R.string.no_frames) else context.getString(
                                            R.string.wait_frames
                                        ),
                                        awaitingFirstFrame = !line.endsWith("no_frames")
                                    )
                                )
                            }
                        }
                    }
                }
                val code = proc.exitCode()
                check(code == 0) { "DCI reader exited with code $code" }
                trySend(CellReport(message = context.getString(R.string.dci_end)))
                close()
            } catch (e: Exception) {
                close(e)
            }
        }
        awaitClose {
            proc.close()
        }
    }.conflate().flowOn(Dispatchers.IO)
}

internal object B97fDecoder {
    fun decode(frame: ByteArray, elapsedMs: Long): CellReport? {
        fun u8(p: Int) = frame[p].toInt() and 255
        fun u16(p: Int) = u8(p) or (u8(p + 1) shl 8)
        fun i32(p: Int) = u16(p) or (u16(p + 2) shl 16)
        fun signal(p: Int, range: ClosedFloatingPointRange<Double>): Double? =
            (i32(p) / 128.0).takeIf { it in range && it != 0.0 }

        if (frame.size < 64 || u16(0) != frame.size || u16(2) != 0xb97f ||
            u16(12) != 10 || u16(14) != 2 || u8(20) != 1
        ) return null
        val channel = i32(32)
        if (channel !in 0..3279165) return null
        val servingPci = u16(38)
        val cells = mutableListOf<ReportedCell>()
        var offset = 64
        repeat(u8(37)) {
            if (offset + 16 > frame.size) return null
            val pci = u16(offset)
            val count = u8(offset + 4)
            if (pci > 1007 || count > 64) return null
            val power = signal(offset + 8, -156.0..-31.0)
            val quality = signal(offset + 12, -43.0..20.0)
            offset += 16
            if (offset + count * 84 > frame.size) return null
            val beams = List(count) {
                val index = u16(offset)
                if (index > 63) return null
                val beam = NrBeam(
                    index,
                    signal(offset + 68, -156.0..-31.0),
                    signal(offset + 72, -43.0..20.0)
                )
                offset += 84
                beam
            }
            cells += ReportedCell(
                "NR", if (pci == servingPci) R.string.serving else R.string.neighbor, pci,
                channel, power, quality, null, elapsedMs, "", null, null, beams
            )
        }
        if (offset != frame.size) return null
        return CellReport(cells.sortedWith(compareBy<ReportedCell> { it.role == R.string.neighbor }.thenByDescending { it.power }))
    }
}



