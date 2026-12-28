package app.multishell.browser

import android.content.Context
import android.view.View
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

/** Exercise the host against the public callback shapes of old and new SDKs. */
class ChromiumWindowsTest {
    fun interface TitleListener { fun onTitleChanged(title: String) }
    fun interface LegacyHandler { fun onOpenPopup(url: String, gesture: Boolean): Boolean }
    interface ModernHandler {
        fun onOpenPopup(url: String, gesture: Boolean): Boolean
        fun onCreateWindow(popup: ModernBrowser, url: String, gesture: Boolean): Boolean
        fun onCloseWindow(popup: ModernBrowser)
    }
    class Request(@JvmField val url: String, @JvmField val isMainFrame: Boolean)
    interface ResourceInterceptor {
        fun shouldBlockRequest(request: Request): Boolean
        fun onCanSendCookie(url: String, top: String, name: String, value: String): Boolean
        fun onCanSaveCookie(url: String, name: String, value: String): Boolean
        fun onBeforeSendRequest(request: Request): Any?
    }
    fun interface UrlListener { fun onUrlChanged(url: String) }
    fun interface LoadingListener { fun onLoadingStateChanged(loading: Boolean, back: Boolean, forward: Boolean) }
    class LegacyBrowser {
        lateinit var popup: LegacyHandler
        fun setPopupHandler(handler: LegacyHandler) { popup = handler }
        fun setOnTitleChangedListener(listener: TitleListener) = Unit
    }
    class ModernBrowser(context: Context) {
        lateinit var popup: ModernHandler
        lateinit var resource: ResourceInterceptor
        lateinit var title: TitleListener
        lateinit var address: UrlListener
        lateinit var loading: LoadingListener
        val surfaceContainer = View(context)
        var closed = false
        var flushed = false
        var js = false
        fun setPopupHandler(handler: ModernHandler) { popup = handler }
        fun setOnTitleChangedListener(listener: TitleListener) { title = listener }
        fun setOnUrlChangedListener(listener: UrlListener) { address = listener }
        fun setOnLoadingStateChangedListener(listener: LoadingListener) { loading = listener }
        fun setResourceInterceptor(interceptor: ResourceInterceptor) { resource = interceptor }
        fun setJavaScriptEnabled(enabled: Boolean) { js = enabled }
        fun flushCookies() { flushed = true }
        fun close() { closed = true }
    }

    private fun events() = TabEvents({}, {}, { _, _ -> }, {})

    @Test fun oldPacksOpenOnlyUserInitiatedHttpsDestinations() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val browser = LegacyBrowser()
        val events = events()
        val opened = mutableListOf<String>()
        events.newTab = { opened.add(it) }
        ChromiumWindows.install(browser, context, Profile(name = "Legacy"), false, events)
        assertTrue(browser.popup.onOpenPopup("https://example.com/", true))
        assertTrue(browser.popup.onOpenPopup("https://example.com/unsolicited", false))
        assertTrue(browser.popup.onOpenPopup("http://example.com/", true))
        assertEquals(listOf("https://example.com/"), opened)
    }

    @Test fun modernPacksAdoptTheProvidedWindowAndKeepNavigationAndCookiePolicies() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val context = instrumentation.targetContext
            val parent = ModernBrowser(context)
            val child = ModernBrowser(context)
            val events = events()
            val childEvents = events()
            var closed = false
            var adopted: EngineTab? = null
            childEvents.closeTab = { closed = true }
            events.adoptTab = { _, factory -> factory(childEvents).also { adopted = it } }
            ChromiumWindows.install(parent, context, Profile(name = "Modern", thirdParty = false), false, events)
            assertFalse(parent.popup.onCreateWindow(child, "https://example.com/", false))
            assertFalse(parent.popup.onCreateWindow(child, "http://example.com/", true))
            assertTrue(parent.popup.onCreateWindow(child, "https://example.com/", true))
            assertSame(child.surfaceContainer, adopted!!.view)
            assertTrue(child.js)
            assertFalse(child.resource.shouldBlockRequest(Request("https://example.com/path", true)))
            assertTrue(child.resource.onCanSaveCookie("https://example.com/", "a", "b"))
            assertTrue(child.resource.onCanSendCookie("https://example.com/", "https://example.com/", "a", "b"))
            assertFalse(child.resource.onCanSendCookie("https://other.com/", "https://example.com/", "a", "b"))
            assertTrue(child.resource.shouldBlockRequest(Request("file:///data/private", true)))
            assertNull(child.resource.onBeforeSendRequest(Request("https://example.com/", false)))
            parent.popup.onCloseWindow(child)
            assertTrue(closed)
            adopted!!.close()
            assertTrue(child.closed)
            assertTrue(child.flushed)
        }
    }
}
