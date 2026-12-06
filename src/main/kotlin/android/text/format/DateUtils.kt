package android.text.format

object DateUtils {
    const val MINUTE_IN_MILLIS = 60_000L
    const val HOUR_IN_MILLIS = 60 * MINUTE_IN_MILLIS
    const val DAY_IN_MILLIS = 24 * HOUR_IN_MILLIS
    const val WEEK_IN_MILLIS = 7 * DAY_IN_MILLIS
    const val FORMAT_ABBREV_RELATIVE = 0x40000

    /** "5 min. ago", "3 hr. ago", "Yesterday", "4 days ago", or the date, roughly as Android writes them. */
    fun getRelativeTimeSpanString(time: Long, now: Long, minResolution: Long, flags: Int): CharSequence {
        val d = now - time
        if (d < 0) return "in the future"
        return when {
            d < MINUTE_IN_MILLIS -> "0 min. ago"
            d < HOUR_IN_MILLIS -> "${d / MINUTE_IN_MILLIS} min. ago"
            d < DAY_IN_MILLIS -> "${d / HOUR_IN_MILLIS} hr. ago"
            d < 2 * DAY_IN_MILLIS -> "Yesterday"
            d < WEEK_IN_MILLIS -> "${d / DAY_IN_MILLIS} days ago"
            else -> java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy").format(java.time.Instant.ofEpochMilli(time).atZone(java.time.ZoneId.systemDefault()))
        }
    }
}
