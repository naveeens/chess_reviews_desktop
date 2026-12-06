package android.content

import android.content.res.AssetManager
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Properties

/**
 * Desktop stand-in for Android's Context: the app's data folder (XDG_DATA_HOME/chess-reviews), its bundled assets
 * on the classpath, preference files, and the clipboard.
 */
open class Context {
    open val applicationContext: Context get() = this
    val packageName = "wrklabs.chess"
    val assets = AssetManager()

    val filesDir: File by lazy {
        val base = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() } ?: (System.getProperty("user.home") + "/.local/share")
        File(base, "chess-reviews").apply { mkdirs() }
    }
    val cacheDir: File by lazy {
        val base = System.getenv("XDG_CACHE_HOME")?.takeIf { it.isNotBlank() } ?: (System.getProperty("user.home") + "/.cache")
        File(base, "chess-reviews").apply { mkdirs() }
    }

    fun getDatabasePath(name: String): File = File(filesDir, name)

    fun getSharedPreferences(name: String, mode: Int): SharedPreferences = synchronized(prefs) {
        prefs.getOrPut(name) { SharedPreferences(File(File(filesDir, "prefs").apply { mkdirs() }, "$name.properties")) }
    }

    fun getSystemService(name: String): Any? = if (name == CLIPBOARD_SERVICE) ClipboardManager else null

    companion object {
        const val MODE_PRIVATE = 0
        const val CLIPBOARD_SERVICE = "clipboard"
        private val prefs = mutableMapOf<String, SharedPreferences>()
    }
}

open class ContextWrapper(val baseContext: Context) : Context()

/** Android's SharedPreferences, kept as a .properties file and written on every apply. */
class SharedPreferences(private val file: File) {
    private val props = Properties().apply { if (file.exists()) FileInputStream(file).use { load(it) } }

    fun getString(key: String, def: String?): String? = synchronized(props) { props.getProperty(key) ?: def }
    fun getBoolean(key: String, def: Boolean): Boolean = getString(key, null)?.toBooleanStrictOrNull() ?: def
    fun getInt(key: String, def: Int): Int = getString(key, null)?.toIntOrNull() ?: def
    fun getLong(key: String, def: Long): Long = getString(key, null)?.toLongOrNull() ?: def
    fun getFloat(key: String, def: Float): Float = getString(key, null)?.toFloatOrNull() ?: def
    fun contains(key: String): Boolean = synchronized(props) { props.containsKey(key) }
    fun edit() = Editor()

    inner class Editor {
        private val puts = mutableMapOf<String, String?>()
        private var clear = false
        fun putString(k: String, v: String?) = apply { puts[k] = v }
        fun putBoolean(k: String, v: Boolean) = apply { puts[k] = v.toString() }
        fun putInt(k: String, v: Int) = apply { puts[k] = v.toString() }
        fun putLong(k: String, v: Long) = apply { puts[k] = v.toString() }
        fun putFloat(k: String, v: Float) = apply { puts[k] = v.toString() }
        fun remove(k: String) = apply { puts[k] = null }
        fun clear() = apply { clear = true }
        fun commit(): Boolean {
            synchronized(props) {
                if (clear) props.clear()
                for ((k, v) in puts) if (v == null) props.remove(k) else props.setProperty(k, v)
                val tmp = File(file.path + ".tmp")
                FileOutputStream(tmp).use { props.store(it, null) }
                tmp.renameTo(file)
            }
            return true
        }
        fun apply() { commit() }
    }
}

class ClipData private constructor(val text: CharSequence?) {
    class Item(val text: CharSequence?)
    fun getItemAt(i: Int) = Item(text)
    val itemCount get() = 1
    companion object {
        fun newPlainText(label: CharSequence?, text: CharSequence?) = ClipData(text)
    }
}

/** The system clipboard through AWT. */
object ClipboardManager {
    private val clip get() = java.awt.Toolkit.getDefaultToolkit().systemClipboard
    fun setPrimaryClip(data: ClipData) {
        clip.setContents(java.awt.datatransfer.StringSelection(data.text?.toString().orEmpty()), null)
    }
    val primaryClip: ClipData?
        get() = runCatching { clip.getData(java.awt.datatransfer.DataFlavor.stringFlavor) as String }.getOrNull()?.let { ClipData.newPlainText("", it) }
}
