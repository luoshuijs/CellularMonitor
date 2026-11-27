package dev.cellularmonitor.data.repository

import android.util.Log
import dev.cellularmonitor.R
import dev.cellularmonitor.core.root.ReaderConnection
import dev.cellularmonitor.core.root.RootUnavailableException
import dev.cellularmonitor.data.model.Measurement
import dev.cellularmonitor.data.source.ReportedCell
import dev.cellularmonitor.data.source.readLteSample
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import kotlin.concurrent.thread

data class MonitorState(
    val status: String,
    val measurement: Measurement? = null,
    val lte: List<ReportedCell> = emptyList(),
    val history: List<ReportedCell> = emptyList(),
    val errorDetail: String? = null,
)

internal val MonitorState.serving: ReportedCell?
    get() = measurement?.let { m ->
        ReportedCell(
            "NR",
            R.string.serving,
            m.pci,
            m.arfcn,
            m.rsrp?.div(10.0),
            m.rsrq?.div(10.0),
            m.snr?.div(10.0),
            m.elapsedMs,
            "SNR",
            m.nci,
            m.plmn,
            tac = m.tac,
            band = m.band,
            bandwidthKhz = m.bandwidth?.times(1000),
            frequencyKhz = m.frequencyKhz
        )
    } ?: lte.firstOrNull { it.role == R.string.serving }

internal fun appendHistory(
    previous: List<ReportedCell>,
    cell: ReportedCell?,
    maxGap: Long
): List<ReportedCell> {
    if (cell == null) return emptyList()
    val last = previous.lastOrNull() ?: return listOf(cell)
    if (last.radio != cell.radio || last.identity != cell.identity || last.channel != cell.channel ||
        last.pci != cell.pci || last.plmn != cell.plmn || cell.timestamp - last.timestamp !in 0..maxGap
    )
        return listOf(cell)
    return previous.filter { cell.timestamp - it.timestamp in 1 until 60000 } + cell
}

class MeasurementRepository(
    private val context: android.content.Context,
    private val helper: File
) : Closeable {
    private val latest = MutableStateFlow(MonitorState(context.getString(R.string.stopped)))
    val state = latest.asStateFlow()
    private var generation = 0L
    private var worker: Thread? = null
    private var running: ReaderConnection? = null

    @Synchronized
    fun start() {
        close()
        val session = generation
        latest.value = MonitorState(context.getString(R.string.connecting))
        worker = thread(name = "nr-session") { collect(session) }
    }

    private fun collect(session: Long) {
        var child: ReaderConnection? = null
        try {
            require(helper.isFile) { context.getString(R.string.helper_missing) }
            val proc = ReaderConnection.open(context, false)
            child = proc
            synchronized(this) {
                if (session != generation) return
                running = proc
            }
            proc.inputStream.bufferedReader().useLines { lines ->
                for (line in lines) {
                    val json = JSONObject(line)
                    val next = when (json.getString("status")) {
                        "sample" -> MonitorState("", Measurement.from(json))
                        "lte" -> MonitorState("", lte = readLteSample(json))
                        "no_cell" -> MonitorState(context.getString(R.string.no_cell))
                        "query_error" -> MonitorState(
                            context.getString(R.string.retrying),
                            errorDetail = context.getString(R.string.query_error)
                        )

                        else -> error(context.getString(R.string.unknown_msg))
                    }
                    publish(session, next)
                }
            }
            val reason = when (val code = proc.exitCode()) {
                2 -> context.getString(R.string.nas_lib)
                3 -> context.getString(R.string.nas_connect)
                else -> context.getString(R.string.reader_exit, code)
            }
            publish(
                session,
                MonitorState(context.getString(R.string.stopped), errorDetail = reason)
            )
        } catch (e: RootUnavailableException) {
            Log.w("NrReader", "Root access unavailable", e)
            publish(
                session, MonitorState(
                    context.getString(R.string.root_missing),
                    errorDetail = context.getString(R.string.root_help)
                )
            )
        } catch (e: Exception) {
            Log.e("NrReader", "Session failed", e)
            publish(
                session,
                MonitorState(
                    context.getString(R.string.stopped),
                    errorDetail = context.getString(
                        R.string.cannot_collect,
                        e.localizedMessage.orEmpty().take(100)
                    )
                )
            )
        } finally {
            child?.close()
            synchronized(this) { if (generation == session) running = null }
        }
    }

    @Synchronized
    private fun publish(session: Long, next: MonitorState) {
        if (session != generation) return
        latest.value = next.copy(history = appendHistory(latest.value.history, next.serving, 5000))
    }

    @Synchronized
    override fun close() {
        generation++
        worker?.interrupt()
        worker = null
        running?.close()
        running = null
        latest.value = MonitorState(context.getString(R.string.stopped))
    }
}






