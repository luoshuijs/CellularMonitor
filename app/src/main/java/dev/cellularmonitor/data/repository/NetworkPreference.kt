package dev.cellularmonitor.data.repository

import android.content.Context
import android.telephony.SubscriptionManager
import dev.cellularmonitor.core.root.requireRootShell

internal data class NetworkSnapshot(
    val subscription: Int,
    val slot: Int,
    val mask: Long,
    val saved: Long?
)

internal enum class NetworkChoice { NR_LTE, LTE, RESTORE }

internal class NetworkPreference(context: Context) {
    private val preferences =
        context.getSharedPreferences("network_baselines", Context.MODE_PRIVATE)

    private fun shell(command: String): String {
        val shell = requireRootShell()
        val output = mutableListOf<String>()
        val result = shell.newJob().add("/system/bin/timeout -s KILL 8 $command").to(output).exec()
        check(result.isSuccess) { "Network command exited with code ${result.code}" }
        return output.joinToString("\n")
    }

    fun read(): NetworkSnapshot {
        val sub = SubscriptionManager.getDefaultDataSubscriptionId()
        check(SubscriptionManager.isValidSubscriptionId(sub))
        val result =
            shell("content query --uri content://telephony/siminfo --projection _id:sim_id:allowed_network_types_for_reasons --where _id=$sub")
        val slot = Regex("""sim_id=(\d+)""").find(result)?.groupValues?.get(1)?.toInt()
            ?: error("No active SIM")
        val mask = Regex("""(?:reasons=|,)user=(\d+)(?:,|\s|$)""").find(result)?.groupValues?.get(1)
            ?.toLong() ?: error("No user mask")
        val saved = preferences.getLong(sub.toString(), -1).takeIf { it >= 0 }
        return NetworkSnapshot(sub, slot, mask, saved)
    }

    fun apply(expected: NetworkSnapshot, choice: NetworkChoice): NetworkSnapshot =
        synchronized(lock) {
            val current = read()
            check(current == expected)
            val key = current.subscription.toString()
            val mask = when (choice) {
                NetworkChoice.NR_LTE -> (1L shl 19) or (1L shl 12)
                NetworkChoice.LTE -> 1L shl 12
                NetworkChoice.RESTORE -> requireNotNull(current.saved)
            }
            if (current.mask != mask) {
                if (current.saved == null) check(
                    preferences.edit().putLong(key, current.mask).commit()
                )
                shell(
                    "cmd phone set-allowed-network-types-for-users -s ${current.slot} ${
                        mask.toString(
                            2
                        )
                    }"
                )
            }
            var updated = read()
            val deadline = android.os.SystemClock.elapsedRealtime() + 2500
            while (updated.subscription == current.subscription && updated.mask != mask &&
                android.os.SystemClock.elapsedRealtime() < deadline
            ) {
                Thread.sleep(100)
                updated = read()
            }
            check(updated.subscription == current.subscription && updated.mask == mask)
            if (choice == NetworkChoice.RESTORE) {
                check(preferences.edit().remove(key).commit())
                updated.copy(saved = null)
            } else updated
        }

    private companion object {
        val lock = Any()
    }
}



