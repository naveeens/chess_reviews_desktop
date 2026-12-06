package android.net

import java.io.File

/** On the desktop a Uri is a file. */
class Uri(val file: File) {
    override fun toString() = file.toURI().toString()
    companion object { fun fromFile(f: File) = Uri(f) }
}
