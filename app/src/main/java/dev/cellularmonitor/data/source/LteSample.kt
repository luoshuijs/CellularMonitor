package dev.cellularmonitor.data.source

import dev.cellularmonitor.R
import org.json.JSONObject

internal fun readLteSample(json: JSONObject): List<ReportedCell> {
    val serving = json.getInt("serving")
    val channel = json.getInt("channel").takeUnless { it == 65535 }
    val eci = json.getLong("eci").takeIf { it in 0..0x0fffffff }
    val at = json.getLong("ms")
    val snr = json.optInt("snr", Int.MIN_VALUE).takeIf { it in -200..300 }?.div(10.0)
    fun row(pci: Int, power: Double?, quality: Double?) = ReportedCell(
        "LTE",
        if (pci == serving) R.string.serving else R.string.neighbor,
        pci,
        channel,
        power,
        quality,
        snr.takeIf { pci == serving },
        at,
        if (pci == serving) "SNR" else "",
        eci.takeIf { pci == serving },
        json.optString("plmn").takeIf { pci == serving && it.isNotEmpty() },
        tac = json.optInt("tac", -1).takeIf { pci == serving && it in 0..65534 },
        bandwidthKhz = json.optInt("widthKhz").takeIf { pci == serving && it > 0 })

    val cells = json.getJSONArray("cells")
    return buildList {
        for (i in 0 until cells.length()) {
            val sample = cells.getJSONArray(i)
            add(
                row(
                    sample.getInt(0), (sample.getInt(1) / 10.0).takeIf { it in -140.0..-44.0 },
                    (sample.getInt(2) / 10.0).takeIf { it in -34.0..3.0 })
            )
        }
        if (none { it.pci == serving }) add(row(serving, null, null))
    }.sortedBy { it.role == R.string.neighbor }
}
