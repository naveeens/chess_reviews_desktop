package androidx.activity.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/**
 * Android's system back, on the desktop: Escape, Alt+Left or the mouse's back button call the most recently added
 * handler that is enabled, as Android calls the innermost one.
 */
object BackDispatcher {
    class Entry(var enabled: Boolean, var onBack: () -> Unit)
    private val entries = mutableListOf<Entry>()

    internal fun add(e: Entry) = synchronized(entries) { entries += e }
    internal fun remove(e: Entry) = synchronized(entries) { entries -= e }

    /** True when a handler took it. */
    fun back(): Boolean {
        val e = synchronized(entries) { entries.lastOrNull { it.enabled } } ?: return false
        e.onBack()
        return true
    }
}

@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val current = rememberUpdatedState(onBack)
    val entry = remember { BackDispatcher.Entry(enabled) { current.value() } }
    SideEffect { entry.enabled = enabled }
    DisposableEffect(entry) {
        BackDispatcher.add(entry)
        onDispose { BackDispatcher.remove(entry) }
    }
}
