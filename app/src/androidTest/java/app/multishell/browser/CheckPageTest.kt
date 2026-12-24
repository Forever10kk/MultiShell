package app.multishell.browser

import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

class CheckPageTest {
    private val device = InstrumentationRegistry.getInstrumentation()

    private fun readMarkers(profile: Profile): List<String> {
        val result = CompletableFuture<String>()
        lateinit var web: WebView
        device.runOnMainSync {
            web = WebEngine.create(device.targetContext, profile)
            web.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(v: WebView, req: WebResourceRequest) =
                    WebEngine.checkResponse(device.targetContext, req)

                override fun onPageFinished(v: WebView, url: String) {
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        v.evaluateJavascript(
                            "['cookie','storage','agent','platform','language','timezone','geo','size','rtc','gl']" +
                                ".map(id => document.getElementById(id).textContent)"
                        ) { result.complete(it) }
                    }, 120)
                }
            }
            web.loadUrl(Address.CHECK)
        }
        try {
            val data = JSONArray(result.get(20, TimeUnit.SECONDS))
            return List(data.length()) { data.getString(it) }
        } finally {
            device.runOnMainSync {
                WebEngine.flush(web)
                web.destroy()
            }
        }
    }

    @Test
    fun pageReadsActualProfileOptions() {
        val profile = Profile(name = "Emulation", env = Environment(platform = Platform.WINDOWS,
            language = "fr-FR", zone = "Asia/Tokyo", location = Location(35.6, 139.7),
            size = ScreenSize(1366, 768), rtc = Rtc.OFF, graphics = Graphics.OFF))
        try {
            val readings = readMarkers(profile)
            assertTrue(readings[2].contains("Windows NT"))
            assertEquals(listOf("Win32", "fr-FR", "Asia/Tokyo", "35.6, 139.7",
                "1366 × 768 CSS px", "禁用或不可用", "禁用或不可用"), readings.drop(3))
            val changed = readMarkers(profile.copy(env = Environment(platform = Platform.IOS, rtc = Rtc.RELAY)))
            assertEquals("iPhone", changed[3])
            assertEquals("仅中继", changed[8])
            assertEquals(readings.take(2), changed.take(2))
        } finally {
            device.runOnMainSync { WebEngine.remove(profile.storageName) }
        }
    }

    @Test
    fun localStorageAndCookiesAreIndependentAndStable() {
        val a = Profile(name = "A")
        val b = Profile(name = "B", mode = AgentMode.CUSTOM, customAgent = "MultiShell-Test/1")
        try {
            val first = readMarkers(a)
            val second = readMarkers(b)
            for (index in 0..1) {
                assertTrue(first[index].matches(Regex("[0-9A-F]{8}-[0-9A-F]{4}")))
                assertTrue(second[index].matches(Regex("[0-9A-F]{8}-[0-9A-F]{4}")))
                assertNotEquals(first[index], second[index])
            }
            assertEquals("MultiShell-Test/1", second[2])
            assertEquals(first, readMarkers(a))
            assertEquals(second, readMarkers(b))
        } finally {
            device.runOnMainSync {
                WebEngine.remove(a.storageName)
                WebEngine.remove(b.storageName)
            }
        }
    }
}
