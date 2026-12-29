package app.pokertrainer

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** The version.json file that the release workflow publishes next to each APK. */
data class Release(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val notes: String,
) {
    companion object {
        fun parse(json: String) = JSONObject(json).run {
            Release(
                versionCode = getInt("versionCode"),
                versionName = getString("versionName"),
                apkUrl = getString("apkUrl"),
                sha256 = getString("sha256"),
                notes = optString("notes"),
            )
        }
    }
}

/** A problem whose message can be shown as it is. */
class UpdateException(message: String) : IOException(message)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class Ready(val release: Release, val isNewer: Boolean) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/** Finds the latest GitHub release, downloads its APK and opens the system installer. */
class Updater(
    private val context: Context,
    private val releasesUrl: String = "https://github.com/${BuildConfig.REPO}/releases",
    private val installedVersion: Int = BuildConfig.VERSION_CODE,
) {
    var state by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set

    private val busy get() = state is UpdateState.Checking || state is UpdateState.Downloading

    suspend fun check() {
        if (busy) return
        state = UpdateState.Checking
        state = attempt {
            val release = withContext(Dispatchers.IO) {
                open("$releasesUrl/latest/download/version.json").use { connection ->
                    Release.parse(connection.inputStream.bufferedReader().readText())
                }
            }
            if (!release.apkUrl.startsWith("$releasesUrl/download/")) {
                throw UpdateException("The update points to an unexpected address.")
            }
            UpdateState.Ready(release, isNewer = release.versionCode > installedVersion)
        }
    }

    suspend fun downloadAndInstall(release: Release) {
        if (busy) return
        state = UpdateState.Downloading(release, 0f)
        state = attempt {
            install(download(release))
            UpdateState.Ready(release, isNewer = release.versionCode > installedVersion)
        }
    }

    /** Returns the verified APK. One that is already downloaded is used again. */
    suspend fun download(release: Release): File = withContext(Dispatchers.IO) {
        val folder = File(context.cacheDir, "updates").apply { mkdirs() }
        val apk = File(folder, "PokerTrainer-${release.versionCode}.apk")
        if (apk.exists() && sha256(apk) == release.sha256) return@withContext apk

        folder.listFiles()?.forEach { it.delete() }
        open(release.apkUrl).use { connection ->
            val total = connection.contentLengthLong
            var done = 0L
            var shownPercent = 0L
            apk.outputStream().use { output ->
                connection.inputStream.use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        done += count
                        val percent = if (total > 0) done * 100 / total else 0
                        if (percent != shownPercent) {
                            shownPercent = percent
                            withContext(Dispatchers.Main) {
                                state = UpdateState.Downloading(release, percent / 100f)
                            }
                        }
                    }
                }
            }
        }
        if (sha256(apk) != release.sha256) {
            apk.delete()
            throw UpdateException("The download is damaged. Try again.")
        }
        apk
    }

    private fun install(apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private suspend fun attempt(action: suspend () -> UpdateState): UpdateState = try {
        action()
    } catch (e: CancellationException) {
        state = UpdateState.Idle
        throw e
    } catch (e: FileNotFoundException) {
        UpdateState.Failed("No published build was found.")
    } catch (e: UpdateException) {
        UpdateState.Failed(e.message!!)
    } catch (e: JSONException) {
        UpdateState.Failed("The update information could not be read.")
    } catch (e: IOException) {
        UpdateState.Failed("The update failed. Check your connection and try again.\n${e.javaClass.simpleName}: ${e.message}")
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        useCaches = false
    }

    private inline fun <T> HttpURLConnection.use(block: (HttpURLConnection) -> T): T =
        try { block(this) } finally { disconnect() }
}

fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
