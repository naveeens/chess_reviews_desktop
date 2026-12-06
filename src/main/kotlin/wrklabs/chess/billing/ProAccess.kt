package wrklabs.chess.billing

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** On the desktop there is no store: everything is unlocked. */
class ProAccess(@Suppress("UNUSED_PARAMETER") context: Context) {
    private val _owned = MutableStateFlow(true)
    val owned: StateFlow<Boolean> = _owned.asStateFlow()
    fun set(owned: Boolean) {}
}
/** Free accounts review a number of games a day; reviews already made, and a game reviewed again, cost nothing. */
object ReviewQuota {
    const val FREE_PER_DAY = 20
    const val DAY_MS = 24L * 60 * 60 * 1000

    /** [times] are when the last day's reviews were made. */
    fun allowed(pro: Boolean, times: List<Long>): Boolean = pro || times.size < FREE_PER_DAY

    /** When the oldest review of the day drops out and a free one comes back; null while one is free. */
    fun nextFreeAt(times: List<Long>): Long? =
        if (times.size < FREE_PER_DAY) null else times.sorted()[times.size - FREE_PER_DAY] + DAY_MS
}
