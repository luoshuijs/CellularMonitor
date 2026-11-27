package dev.cellularmonitor.data.model

import org.json.JSONObject

data class Measurement(
    val elapsedMs: Long,
    val plmn: String,
    val pci: Int,
    val nci: Long,
    val tac: Int,
    val arfcn: Int,
    val rsrp: Int?,
    val rsrq: Int?,
    val snr: Int?,
    val band: Int?,
    val bandwidth: Int?,
) {
    val frequencyKhz: Long
        get() = when (arfcn) {
            in 0..599999 -> arfcn * 5L
            in 600000..2016666 -> 3000000L + (arfcn - 600000) * 15L
            else -> 24250080L + (arfcn - 2016667) * 60L
        }

    companion object {
        fun from(json: JSONObject) = Measurement(
            json.getLong("ms"), json.getString("plmn"), json.getInt("pci"),
            json.getLong("nci"), json.getInt("tac"), json.getInt("arfcn"),
            json.getInt("rsrp").takeIf { it in -1560..-310 },
            json.getInt("rsrq").takeIf { it in -430..200 },
            json.getInt("snr").takeIf { it in -230..400 },
            json.getInt("band").takeIf { it > 0 },
            json.getInt("bandwidth").takeIf { it > 0 },
        )
    }
}

