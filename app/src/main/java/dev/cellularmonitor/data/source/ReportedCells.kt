package dev.cellularmonitor.data.source

import android.annotation.SuppressLint
import android.content.Context
import android.telephony.CellIdentityNr
import android.telephony.CellInfo
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellSignalStrengthNr
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import dev.cellularmonitor.R
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class ReportedCell(
    val radio: String,
    val role: Int,
    val pci: Int?,
    val channel: Int?,
    val power: Double?,
    val quality: Double?,
    val ratio: Double?,
    val timestamp: Long,
    val signalType: String,
    val identity: Long?,
    val plmn: String?,
    val beams: List<NrBeam> = emptyList(),
    val tac: Int? = null,
    val band: Int? = null,
    val bandwidthKhz: Int? = null,
    val frequencyKhz: Long? = null,
)

internal data class CellReport(
    val cells: List<ReportedCell> = emptyList(), val message: String = "",
    val secureNrFrames: Int = 0, val awaitingFirstFrame: Boolean = false
)

private fun Int.valid() = takeUnless { it == CellInfo.UNAVAILABLE }

private fun CellInfo.row(): ReportedCell? {
    val role = when (cellConnectionStatus) {
        CellInfo.CONNECTION_PRIMARY_SERVING -> R.string.primary
        CellInfo.CONNECTION_SECONDARY_SERVING -> R.string.secondary
        else -> if (isRegistered) R.string.registered else R.string.neighbor
    }
    return when (this) {
        is CellInfoNr -> {
            val id = cellIdentity as CellIdentityNr
            val ss = cellSignalStrength as CellSignalStrengthNr
            ReportedCell(
                "NR",
                role,
                id.pci.valid(),
                id.nrarfcn.valid(),
                ss.ssRsrp.valid()?.toDouble(),
                ss.ssRsrq.valid()?.toDouble(),
                ss.ssSinr.valid()?.toDouble(),
                timestampMillis,
                "SS-SINR",
                id.nci.takeUnless { it == CellInfo.UNAVAILABLE_LONG },
                id.mccString?.let { mcc -> id.mncString?.let { "$mcc-$it" } })
        }

        is CellInfoLte -> {
            val id = cellIdentity
            val ss = cellSignalStrength
            ReportedCell(
                "LTE",
                role,
                id.pci.valid(),
                id.earfcn.valid(),
                ss.rsrp.valid()?.toDouble(),
                ss.rsrq.valid()?.toDouble(),
                ss.rssnr.valid()?.toDouble(),
                timestampMillis,
                "RSSNR",
                id.ci.valid()?.toLong(),
                id.mccString?.let { mcc -> id.mncString?.let { "$mcc-$it" } },
                tac = id.tac.valid(),
                band = id.bands.singleOrNull(),
                bandwidthKhz = id.bandwidth.valid()?.takeIf { it > 0 })
        }

        else -> null
    }
}

@SuppressLint("MissingPermission")
internal suspend fun readReportedCells(context: Context): CellReport =
    suspendCancellableCoroutine { cont ->
        fun finish(report: CellReport) {
            if (cont.isActive) cont.resume(report)
        }
        try {
            val service = context.getSystemService(TelephonyManager::class.java)
            val sub = SubscriptionManager.getDefaultDataSubscriptionId()
            if (service == null || !SubscriptionManager.isValidSubscriptionId(sub)) {
                finish(CellReport(message = context.getString(R.string.sim_missing)))
                return@suspendCancellableCoroutine
            }
            service.createForSubscriptionId(sub).requestCellInfoUpdate(
                context.mainExecutor,
                object : TelephonyManager.CellInfoCallback() {
                    override fun onCellInfo(cellInfo: List<CellInfo>) {
                        val cells = cellInfo.mapNotNull { it.row() }.sortedWith(
                            compareBy<ReportedCell> { it.role == R.string.neighbor }.thenByDescending { it.power })
                        val neighbors = cells.count { it.role == R.string.neighbor }
                        val summary = when {
                            cells.isEmpty() -> context.getString(R.string.no_rat)
                            neighbors == 0 -> context.getString(R.string.no_neighbors)
                            else -> context.getString(R.string.neighbors, neighbors)
                        }
                        finish(CellReport(cells, summary))
                    }

                    override fun onError(errorCode: Int, detail: Throwable?) {
                        finish(
                            CellReport(
                                message = context.getString(
                                    R.string.sys_error,
                                    errorCode
                                )
                            )
                        )
                    }
                })
        } catch (e: SecurityException) {
            finish(CellReport(message = context.getString(R.string.check_location)))
        } catch (e: RuntimeException) {
            finish(CellReport(message = context.getString(R.string.cell_unavailable)))
        }
    }
