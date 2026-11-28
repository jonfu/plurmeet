package com.jonfu.plurmeet.util

/**
 * Formats last-known location age for map pins and member lists.
 * Locations older than 1 minute (or otherwise not live) MUST show staleness —
 * never hide it. Copy matches iOS `StaleAgeFormatter`.
 */
object StaleAgeFormatter {
    /** Threshold: fixes newer than this are treated as live. */
    const val LIVE_THRESHOLD_MS: Long = 60_000L

    fun isLive(recordedAtEpochMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean =
        nowMs - recordedAtEpochMs < LIVE_THRESHOLD_MS

    /**
     * Short label for annotations / rows.
     * - Live: `"Live"`
     * - Stale: `"(1 minute ago)"` / `"(12 minutes ago)"` / hours / days
     */
    fun label(recordedAtEpochMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        val ageMs = maxOf(0L, nowMs - recordedAtEpochMs)
        if (ageMs < LIVE_THRESHOLD_MS) return "Live"
        return "(${relativePhrase(ageMs)} ago)"
    }

    /** Map callout / accessibility title suffix, e.g. `"Alex (3 minutes ago)"`. */
    fun annotatedName(
        name: String,
        lastKnownAtEpochMs: Long?,
        nowMs: Long = System.currentTimeMillis(),
    ): String {
        if (lastKnownAtEpochMs == null) return "$name (unknown)"
        if (isLive(lastKnownAtEpochMs, nowMs)) return "$name (Live)"
        return "$name ${label(lastKnownAtEpochMs, nowMs)}"
    }

    /** Member-list secondary line focused on location age. */
    fun memberListAgeLine(
        lastKnownAtEpochMs: Long?,
        nowMs: Long = System.currentTimeMillis(),
    ): String {
        if (lastKnownAtEpochMs == null) return "Location unknown"
        if (isLive(lastKnownAtEpochMs, nowMs)) return "Location live"
        return "Last known ${label(lastKnownAtEpochMs, nowMs)}"
    }

    private fun relativePhrase(ageMs: Long): String {
        val minutes = (ageMs / 60_000L).toInt()
        if (minutes < 60) {
            val m = maxOf(1, minutes)
            return if (m == 1) "1 minute" else "$m minutes"
        }
        val hours = minutes / 60
        if (hours < 48) {
            return if (hours == 1) "1 hour" else "$hours hours"
        }
        val days = hours / 24
        return if (days == 1) "1 day" else "$days days"
    }
}
