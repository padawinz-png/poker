package app.pokertrainer

import android.app.Application
import java.io.File
import java.util.Date
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PokerApplication : Application() {
    /** Outlives the activity, so rotating the phone does not stop a download. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val settings by lazy { DebugSettings(this) }
    val progress by lazy { Progress(this) }
    val training by lazy { Training(progress) }
    val updater by lazy { Updater(this) }
    val crashFile by lazy { File(filesDir, "last_crash.txt") }

    override fun onCreate() {
        super.onCreate()
        saveCrashes()
        if (settings.current.checkOnStart) scope.launch { updater.check() }
    }

    /** Keeps the last crash so the debug menu can show it after a restart. */
    private fun saveCrashes() {
        val systemHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                crashFile.writeText("${Date()}\nVersion ${BuildConfig.VERSION_NAME}\n${error.stackTraceToString()}")
            }
            systemHandler?.uncaughtException(thread, error)
        }
    }
}
