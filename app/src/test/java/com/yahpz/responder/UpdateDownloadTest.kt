package com.yahpz.responder

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val APK_BYTES = 400_000

/** The server here acts like the website: it gives the file's size only when asked for an uncompressed answer. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "iw-rIL-w411dp-h891dp-xhdpi")
class UpdateDownloadTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val folder = TemporaryFolder()

    private val apk = ByteArray(APK_BYTES) { (it % 251).toByte() }
    private val sendSecondHalf = CountDownLatch(1)
    private val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
    private var hidesSize = false

    private val apkUrl get() = "http://127.0.0.1:${server.localPort}/app.apk"

    @Before
    fun startServer() {
        thread(isDaemon = true) { sendApk() }
    }

    @After
    fun stopServer() {
        sendSecondHalf.countDown()
        server.close()
    }

    private fun sendApk() {
        server.accept().use { connection ->
            val request = connection.getInputStream().bufferedReader().lineSequence().takeWhile { it.isNotEmpty() }.toList()
            val givesSize = !hidesSize && request.any { it.equals("Accept-Encoding: identity", ignoreCase = true) }
            val sizeLine = if (givesSize) "Content-Length: $APK_BYTES\r\n" else ""
            val body = connection.getOutputStream()
            body.write("HTTP/1.1 200 OK\r\n${sizeLine}Connection: close\r\n\r\n".toByteArray())
            body.write(apk, 0, APK_BYTES / 2)
            body.flush()
            sendSecondHalf.await()
            body.write(apk, APK_BYTES / 2, APK_BYTES / 2)
        }
    }

    private fun download(likelySize: Long): List<Float> {
        sendSecondHalf.countDown()
        val shares = mutableListOf<Float>()
        val dest = File(folder.root, "app.apk")
        SideloadApkInstaller.downloadApk(apkUrl, dest, likelySize) { shares += it }
        assertArrayEquals(apk, dest.readBytes())
        assertEquals(shares.sorted(), shares)
        assertEquals(1f, shares.last(), 0f)
        return shares
    }

    @Test
    fun `the bar follows the real size of the file`() {
        // A likely size this large would leave the bar near zero, so these values can only come from the real size.
        val shares = download(likelySize = APK_BYTES * 1000L)
        assertTrue(shares.any { it in 0.4f..0.6f })
    }

    @Test
    fun `the bar still moves when the server hides the size`() {
        hidesSize = true
        val shares = download(likelySize = APK_BYTES.toLong())
        assertTrue(shares.any { it in 0.4f..0.6f })
        assertTrue(shares.dropLast(1).all { it <= 0.95f })
    }

    @Test
    fun `the forced update screen shows half when half of the file has arrived`() {
        shadowOf(RuntimeEnvironment.getApplication().packageManager).setCanRequestPackageInstalls(true)
        compose.setContent {
            YahpazTheme(night = false) { ForceUpdateScreen(ForceUpdateRequired(DEFAULT_FORCE_UPDATE_MESSAGE, apkUrl), false) {} }
        }
        compose.onNodeWithText("הורדה והתקנה").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("50%").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("50%").assertIsDisplayed()
        captureScreenRoboImage("build/outputs/roborazzi/update-download-half.png")
    }
}
