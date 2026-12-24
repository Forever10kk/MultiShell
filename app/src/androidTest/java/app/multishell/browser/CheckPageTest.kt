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
                    v.evaluateJavascript(
                        "['cookie', 'storage', 'agent'].map(id => document.getElementById(id).textContent)"
                    ) { result.complete(it) }
                }
            }
            web.loadUrl(Address.CHECK)
        }
        try {
            val data = JSONArray(result.get(20, TimeUnit.SECONDS))
            return List(3) { data.getString(it) }
        } finally {
            device.runOnMainSync {
                WebEngine.flush(web)
                web.destroy()
            }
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
