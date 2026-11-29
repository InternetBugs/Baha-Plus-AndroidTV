package app.bahaplus.tv.data

import android.app.Application
import android.net.Uri
import android.webkit.WebResourceRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.security.cert.Certificate
import javax.net.ssl.HttpsURLConnection

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class OfficialScriptCompatibilityTest {
    @Test fun closingDuringDownloadDoesNotReportFailure() {
        assertDownloadResult(expectedFailures = 0) { it.close() }
    }

    @Test fun interruptingDuringDownloadDoesNotReportFailure() {
        assertDownloadResult(expectedFailures = 0) { Thread.currentThread().interrupt() }
    }

    @Test fun aReadErrorDuringAnActiveDownloadStillReportsFailure() {
        assertDownloadResult(expectedFailures = 1) { throw IOException("Connection lost") }
    }

    private fun assertDownloadResult(expectedFailures: Int, onRead: (OfficialScriptCompatibility) -> Unit) {
        lateinit var compatibility: OfficialScriptCompatibility
        var failures = 0
        val response = ScriptResponse { onRead(compatibility) }
        compatibility = OfficialScriptCompatibility(
            context = RuntimeEnvironment.getApplication(),
            major = 83,
            openConnection = { response },
            onFailure = { failures++ }
        )
        try {
            assertNull(compatibility.intercept(ScriptRequest))
            assertEquals(expectedFailures, failures)
            assertEquals(1, response.reads)
            assertTrue(response.streamClosed)
            assertTrue(response.disconnected)
        } finally {
            Thread.interrupted()
            compatibility.close()
        }
    }

    private object ScriptRequest : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(SCRIPT_URL)
        override fun isForMainFrame() = false
        override fun isRedirect() = false
        override fun hasGesture() = false
        override fun getMethod() = "GET"
        override fun getRequestHeaders() = emptyMap<String, String>()
    }

    private class ScriptResponse(private val onRead: () -> Unit) : HttpsURLConnection(URL(SCRIPT_URL)) {
        var reads = 0
            private set
        var streamClosed = false
            private set
        var disconnected = false
            private set

        override fun getInputStream(): InputStream = object : InputStream() {
            override fun read(): Int {
                reads++
                check(reads == 1)
                onRead()
                return 'A'.code
            }

            override fun read(buffer: ByteArray): Int {
                buffer[0] = read().toByte()
                return 1
            }

            override fun close() { streamClosed = true }
        }
        override fun getResponseCode() = HTTP_OK
        override fun getContentType() = "application/javascript"
        override fun connect() = Unit
        override fun disconnect() { disconnected = true }
        override fun usingProxy() = false
        override fun getCipherSuite() = ""
        override fun getLocalCertificates(): Array<Certificate>? = null
        override fun getServerCertificates() = emptyArray<Certificate>()
    }

    private companion object {
        const val SCRIPT_URL = "https://i2.bahamut.com.tw/js/compat-test.js"
    }
}
