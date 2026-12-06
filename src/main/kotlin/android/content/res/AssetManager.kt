package android.content.res

import java.io.FileNotFoundException
import java.io.InputStream

/** The app's assets, packed into the jar under /assets. [list] reads the index the build writes beside them. */
class AssetManager {
    fun open(path: String): InputStream =
        AssetManager::class.java.getResourceAsStream("/assets/$path") ?: throw FileNotFoundException("asset $path")

    fun list(dir: String): Array<String>? {
        val index = AssetManager::class.java.getResourceAsStream("/assets/index.txt")?.bufferedReader()?.use { it.readLines() } ?: return emptyArray()
        val prefix = if (dir.isEmpty()) "" else dir.trimEnd('/') + "/"
        return index.filter { it.startsWith(prefix) }.map { it.removePrefix(prefix).substringBefore('/') }.distinct().toTypedArray()
    }
}
