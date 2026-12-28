package app.multishell.browser

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.view.View
import android.widget.Toast
import com.cefrium.Cefrium
import com.cefrium.CefriumBrowser

// These SDKs have a single persistent store. Bind the whole component to the
// first profile before constructing a browser, and never silently reassign it.
object OptionalEngine {
    private const val OWNER = "owner"
    private fun binding(context: Context) = context.getSharedPreferences("legacy-store", Context.MODE_PRIVATE)

    @Synchronized
    fun clear(context: Context, id: String) {
        if (binding(context).getString(OWNER, null) == id) {
            // Only this component's private data is removed. Clearing also ends its native process.
            context.getSystemService(ActivityManager::class.java).clearApplicationUserData()
        }
    }

    @Synchronized
    fun create(context: Context, profile: Profile, english: Boolean, events: TabEvents): EngineTab {
        require(profile.env.channel.legacyChromium)
        val prefs = binding(context)
        val id = profile.storageName
        val owner = prefs.getString(OWNER, null)
        if (owner != null && owner != id) {
            Toast.makeText(context, if (english) "Version in use by another profile. Choose a different version."
                else "该版本已被另一个环境占用，请选择其他版本。", Toast.LENGTH_LONG).show()
            error("The legacy store belongs to a different profile")
        }
        if (owner == null) check(prefs.edit().putString(OWNER, id).commit())
        return LegacyTab(context as Activity, profile, english, events)
    }
}

private class LegacyTab(
    private val activity: Activity,
    private val profile: Profile,
    private val english: Boolean,
    private val events: TabEvents
) : EngineTab {
    private val config = profile.env
    private val browser: CefriumBrowser
    @Volatile private var local: LocalCheck? = null
    private var closed = false
    override val view: View get() = browser.surfaceContainer

    init {
        check(Cefrium.getChromiumVersion() == config.channel.version)
        browser = CefriumBrowser.createWithSurface(activity)
        ChromiumWindows.install(browser, activity, profile, english, events)
        browser.setJavaScriptEnabled(profile.javaScript)
        if (profile.mode == AgentMode.CUSTOM || profile.desktop || config.platform != Platform.DEVICE) {
            browser.setUserAgentOverride(profile.userAgent("Chrome/" + config.channel.version))
        }
        val settings = if (profile.javaScript && config.requiresScript) {
            val script = activity.assets.open("environment.js").bufferedReader().use { it.readText() }
            "if (!window.__msApplied) {window.__msApplied=true;" + script + "(" + config.scriptSettings() +
                ");document.dispatchEvent(new Event('multishell-applied'));}"
        } else null
        browser.setRequestInterceptor { url, _, main ->
            main && url != local?.url && !Address.isSite(url)
        }
        browser.setOnUrlChangedListener { url ->
            if (!closed && url == local?.url) events.address(Address.CHECK)
            else if (!closed && Address.isSite(url)) events.address(url)
        }
        browser.setOnLoadingStateChangedListener { loading, back, next ->
            if (!closed) {
                events.history(back, next)
                events.progress(if (loading) 1 else 100)
                if (!loading && settings != null) browser.evaluateJavaScript(settings)
            }
        }
    }

    override fun load(url: String) {
        if (url == Address.CHECK) {
            val origin = local ?: LocalCheck(activity, english, "Chromium " + Cefrium.getChromiumVersion())
                .also { local = it }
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
