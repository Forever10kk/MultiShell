package app.multishell.browser

import android.webkit.WebView
import androidx.test.platform.app.InstrumentationRegistry
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.junit.Assert.*
import org.junit.Test

class ProfileIsolationTest {
    private val device = InstrumentationRegistry.getInstrumentation()

    @Test
    fun cookiesSurviveReopeningWithoutCrossingProfiles() {
        val alice = Profile(name = "Alice", mode = AgentMode.CUSTOM, customAgent = "TestClient/1")
        val bob = Profile(name = "Bob", mode = AgentMode.DESKTOP)
        val origin = "https://example.org/"
        device.runOnMainSync {
            assertTrue(WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE))
            fun withBrowser(profile: Profile, action: (WebView) -> Unit) {
                val view = WebEngine.create(device.targetContext, profile)
                try {
                    assertEquals(profile.storageName, WebViewCompat.getProfile(view).name)
                    action(view)
                    WebEngine.flush(view)
                } finally {
                    view.destroy()
                }
            }
            try {
                withBrowser(alice) {
                    assertEquals("TestClient/1", it.settings.userAgentString)
                    WebViewCompat.getProfile(it).cookieManager.setCookie(origin, "owner=alice; Max-Age=600; Secure")
                }
                withBrowser(bob) {
                    assertTrue("X11" in it.settings.userAgentString)
                    val cookies = WebViewCompat.getProfile(it).cookieManager
                    assertNull(cookies.getCookie(origin))
                    cookies.setCookie(origin, "owner=bob; Max-Age=600; Secure")
                }
                withBrowser(alice.copy(name = "Renamed")) {
                    assertEquals("owner=alice", WebViewCompat.getProfile(it).cookieManager.getCookie(origin))
                }
                withBrowser(bob) {
                    assertEquals("owner=bob", WebViewCompat.getProfile(it).cookieManager.getCookie(origin))
                }
            } finally {
                WebEngine.remove(alice.storageName)
                WebEngine.remove(bob.storageName)
            }
        }
    }
}
