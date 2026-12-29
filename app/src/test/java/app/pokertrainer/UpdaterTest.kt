package app.pokertrainer

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class UpdaterTest {
    private val apk = ByteArray(300_000) { it.toByte() }
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val url = "http://127.0.0.1:${server.address.port}/releases"
    private val hash = File.createTempFile("apk", null).run { writeBytes(apk); sha256(this).also { delete() } }

    @Before fun start() = server.start()
    @After fun stop() = server.stop(0)

    private fun serve(path: String, body: ByteArray) = server.createContext(path) {
        it.sendResponseHeaders(200, body.size.toLong())
        it.responseBody.use { out -> out.write(body) }
    }

    private fun publish(version: Int, apkUrl: String = "$url/download/build-$version/app.apk") = serve(
        "/releases/latest/download/version.json",
        """{"versionCode":$version,"versionName":"0.1.$version","apkUrl":"$apkUrl","sha256":"$hash","notes":""}""".toByteArray(),
    )

    private fun updater() = Updater(RuntimeEnvironment.getApplication(), url, installedVersion = 5)

    private fun check() = updater().also { runBlocking { it.check() } }.state

    @Test fun `offers a newer build`() {
        publish(6)
        assertEquals(true, (check() as UpdateState.Ready).isNewer)
    }

    @Test fun `does not offer the installed build as an update`() {
        publish(5)
        assertEquals(false, (check() as UpdateState.Ready).isNewer)
    }

    @Test fun `refuses an APK hosted elsewhere`() {
        publish(6, "http://example.com/app.apk")
        assertEquals(UpdateState.Failed("The update points to an unexpected address."), check())
    }

    @Test fun `reports when nothing is published`() =
        assertEquals(UpdateState.Failed("No published build was found."), check())

    @Test fun `downloads the APK and rejects a damaged one`() {
        serve("/releases/download/app.apk", apk)
        val release = Release(6, "0.1.6", "$url/download/app.apk", hash, "")
        // Progress is posted to the main thread, which a blocked test thread would never run.
        fun download(release: Release): File {
            val job = java.util.concurrent.CompletableFuture.supplyAsync { runBlocking { updater().download(release) } }
            while (!job.isDone) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(5) }
            return try { job.get() } catch (e: java.util.concurrent.ExecutionException) { throw e.cause!! }
        }
        assertArrayEquals(apk, download(release).readBytes())
        assertThrows(java.io.IOException::class.java) { download(release.copy(versionCode = 7, sha256 = "0")) }
    }
}
