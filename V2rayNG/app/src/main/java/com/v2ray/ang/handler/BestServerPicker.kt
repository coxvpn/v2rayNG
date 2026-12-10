package com.v2ray.ang.handler

/** Chooses the steadiest server out of several delay samples (used by the "double-check" option). */
object BestServerPicker {
    const val VERIFY_TOP = 3
    const val VERIFY_ROUNDS = 2

    /**
     * [samples]: server GUID -> delay of every round, where a value <= 0 means that round failed.
     * Fewest failed rounds wins, then the lowest average of the successful rounds.
     */
    fun pick(samples: Map<String, List<Long>>): String? =
        samples.entries
            .filter { entry -> entry.value.any { it > 0L } }
            .minWithOrNull(
                compareBy<Map.Entry<String, List<Long>>>(
                    { entry -> entry.value.count { it <= 0L } },
                    { entry -> entry.value.filter { it > 0L }.average() }
                )
            )?.key

    /**
     * The extra rounds overwrite the stored delays. Store the average of the good samples again, so a
     * server that failed once is not wiped later as "invalid" and the sort order stays meaningful.
     */
    fun restoreDelays(samples: Map<String, List<Long>>) {
        samples.forEach { (guid, list) ->
            val good = list.filter { it > 0L }
            val delay = if (good.isNotEmpty()) good.average().toLong() else list.first()
            MmkvManager.encodeServerTestDelayMillis(guid, delay)
        }
    }
}
