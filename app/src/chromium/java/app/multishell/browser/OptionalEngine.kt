package app.multishell.browser

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.view.View
import com.cefrium.*
import java.util.Locale

object OptionalEngine {
    val available = true
    fun clear(context: Context, id: String) {
        CefriumProfile.delete(id)
    }
    fun create(context: Context, profile: Profile, english: Boolean, events: TabEvents): EngineTab =
        ChromiumTab(context as Activity, profile, english, events)
}

private class ChromiumTab(
    private val activity: Activity,
    private val profile: Profile,
    private val english: Boolean,
    private val events: TabEvents
) : EngineTab {
    private val config = profile.env
    private val browser: CefriumBrowser
    private var local: LocalCheck? = null
    private var closed = false
    override val view: View get() = browser.surfaceContainer

    init {
        check(Cefrium.getChromiumVersion() == config.channel.version)
        val data = CefriumProfile.get(profile.storageName)
        data.setAcceptLanguages(config.language.ifBlank { Locale.getDefault().toLanguageTag() })
        browser = CefriumBrowser.createWithSurface(activity, data)
        browser.setJavaScriptEnabled(profile.javaScript)
        if (profile.mode == AgentMode.CUSTOM || profile.desktop || config.platform != Platform.DEVICE) {
            browser.setUserAgentOverride(profile.userAgent("Chrome/" + config.channel.version))
        }
        if (profile.javaScript && config.requiresScript) {
            val script = activity.assets.open("environment.js").bufferedReader().use { it.readText() }
            browser.addDocumentStartJavaScript(script + "(" + config.scriptSettings() + ");", setOf("*"))
        }
        if (!profile.thirdParty) browser.setResourceInterceptor(object : CefriumResourceInterceptor {
            private fun firstParty(url: String, top: String): Boolean {
                val host = Uri.parse(url).host ?: return false
                val site = Uri.parse(top).host ?: return false
                return site.isNotEmpty() && (host == site || host.endsWith(".$site"))
            }
            override fun onCanSendCookie(url: String, top: String, name: String, value: String) = firstParty(url, top)
            override fun onCanSaveCookie(url: String, top: String, name: String, value: String) = firstParty(url, top)
        })
        browser.setNavigationClient(object : CefriumNavigationClient {
            override fun onBeforeNavigate(b: CefriumBrowser, request: CefriumNavigationRequest): Boolean =
                request.isForMainFrame && request.url != local?.url && !Address.isSite(request.url)
            override fun onUrlChanged(b: CefriumBrowser, url: String) {
                if (!closed && url == local?.url) events.address(Address.CHECK)
                else if (!closed && Address.isSite(url)) events.address(url)
            }
            override fun onLoadStart(b: CefriumBrowser, url: String) {
                if (!closed) { events.error(false); events.progress(1) }
            }
            override fun onLoadingStateChanged(b: CefriumBrowser, loading: Boolean, back: Boolean, next: Boolean) {
                if (closed) return
                events.history(back, next)
                if (!loading) events.progress(100)
            }
            override fun onProgressChanged(b: CefriumBrowser, progress: Int) {
                if (!closed) events.progress(progress.coerceIn(0, 100))
            }
            override fun onLoadError(b: CefriumBrowser, error: CefriumLoadError) {
                if (!closed && error.errorCode != -3) events.error(true)
            }
        })
    }

    override fun load(url: String) {
        if (url == Address.CHECK) {
            val origin = local ?: LocalCheck(activity, english, "Chromium " + Cefrium.getChromiumVersion()).also { local = it }
            browser.loadUrl(origin.url)
        } else if (Address.isSite(url)) browser.loadUrl(url)
    }
    override fun back() = browser.goBack()
    override fun forward() = browser.goForward()
    override fun reload() = browser.reload()
    override fun active(visible: Boolean) {
        if (!closed) { if (visible) browser.onResume() else browser.onPause() }
    }
    override fun close() {
        closed = true
        local?.close()
        browser.flushCookies()
        browser.close()
    }
}
