package dev.cellularmonitor.data.source

import android.content.Context
import dev.cellularmonitor.R
import dev.cellularmonitor.data.repository.MeasurementRepository
import dev.cellularmonitor.data.repository.serving
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

internal interface CellSource {
    val title: Int
    val requiresLocation: Boolean get() = false
    fun reports(): Flow<CellReport>
}

internal class AndroidCellSource(private val context: Context) : CellSource {
    override val title = R.string.source_android
    override val requiresLocation = true
    override fun reports() = flow {
        while (currentCoroutineContext().isActive) {
            emit(withTimeoutOrNull(8000.milliseconds) { readReportedCells(context) }
                ?: CellReport(message = context.getString(R.string.timeout)))
            delay(15000.milliseconds)
        }
    }
}

internal class NasCellSource(private val repository: MeasurementRepository) : CellSource {
    override val title = R.string.source_qmi
    override fun reports() = repository.state.map { state ->
        if (state.lte.isNotEmpty()) CellReport(state.lte)
        else state.serving?.let { CellReport(listOf(it)) } ?: CellReport(message = state.status)
    }
}

internal fun cellSources(context: Context, repository: MeasurementRepository): List<CellSource> =
    listOf(
        NasCellSource(repository), AndroidCellSource(context),
        DciCellSource(context)
    )

