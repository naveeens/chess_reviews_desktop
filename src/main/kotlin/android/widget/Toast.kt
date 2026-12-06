package android.widget

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow

/** A short message at the foot of the window; the window shows [Toast.current]. */
class Toast private constructor(private val text: CharSequence, private val long: Boolean) {
    fun show() {
        val shown = Shown(text.toString(), System.nanoTime())
        current.value = shown
        Thread {
            Thread.sleep(if (long) 3500 else 2000)
            current.compareAndSet(shown, null)
        }.apply { isDaemon = true }.start()
    }

    data class Shown(val text: String, val id: Long)

    companion object {
        const val LENGTH_SHORT = 0
        const val LENGTH_LONG = 1
        val current = MutableStateFlow<Shown?>(null)
        fun makeText(context: Context, text: CharSequence, duration: Int) = Toast(text, duration == LENGTH_LONG)
    }
}
