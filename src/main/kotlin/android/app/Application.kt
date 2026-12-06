package android.app

import android.content.Context

open class Application : Context()
open class Activity : Context()

/** The one Application of the desktop app. */
object App : Application()
