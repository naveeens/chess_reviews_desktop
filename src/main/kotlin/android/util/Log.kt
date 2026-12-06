package android.util

object Log {
    private fun out(level: String, tag: String, msg: String, t: Throwable?) {
        System.err.println("$level/$tag: $msg")
        t?.printStackTrace()
    }
    @JvmStatic fun d(tag: String, msg: String, t: Throwable? = null): Int { if (System.getenv("CHESS_DEBUG") != null) out("D", tag, msg, t); return 0 }
    @JvmStatic fun i(tag: String, msg: String, t: Throwable? = null): Int { out("I", tag, msg, t); return 0 }
    @JvmStatic fun w(tag: String, msg: String, t: Throwable? = null): Int { out("W", tag, msg, t); return 0 }
    @JvmStatic fun e(tag: String, msg: String, t: Throwable? = null): Int { out("E", tag, msg, t); return 0 }
}
