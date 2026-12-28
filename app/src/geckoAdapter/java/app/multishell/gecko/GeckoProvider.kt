package app.multishell.gecko

import app.multishell.browser.*

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import org.mozilla.geckoview.*

class GeckoProvider : EngineProvider {
    private lateinit var runtime: GeckoRuntime

    private fun getRuntimeFor(context: Context): GeckoRuntime {
        if (!::runtime.isInitialized) {
            runtime = GeckoRuntime.create(context.applicationContext, GeckoRuntimeSettings.Builder()
                .remoteDebuggingEnabled(false).build())
        }
        return runtime
    }

    fun clear(context: Context, id: String) {
        getRuntimeFor(context).storageController.clearDataForSessionContext(id)
    }

    override fun create(context: Context, profile: Profile, english: Boolean, events: TabEvents): EngineTab {
        val engine = getRuntimeFor(context)
        (context as? EngineActivity)?.shutdown = {
            val stopped = kotlinx.coroutines.CompletableDeferred<Unit>()
            engine.setDelegate { stopped.complete(Unit) }
            engine.shutdown()
            kotlinx.coroutines.withTimeoutOrNull(2500) { stopped.await() }
            Unit
        }
        return GeckoTab(context, engine, profile, english, events)
    }
}

private class GeckoTab(
    val context: Context, val runtime: GeckoRuntime, val profile: Profile,
    val english: Boolean, val events: TabEvents, private val popup: Boolean = false
) : EngineTab {
    private val host = GeckoView(context)
    override val view: View get() = host
    private val config = profile.env
    private val session: GeckoSession
    private var previous = false
    private var next = false
    private var closed = false
    private var ready = false
    private var pending: String? = null
    private var selfCheck = false
    private var local: LocalCheck? = null
    private val options get() = config.scriptSettings()

    init {
        runtime.settings.setLocales(config.language.takeIf(String::isNotEmpty)?.let { arrayOf(it) })
        runtime.settings.contentBlocking.setCookieBehavior(if (profile.thirdParty)
            ContentBlocking.CookieBehavior.ACCEPT_ALL else ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY)
        val settings = GeckoSessionSettings.Builder().contextId(profile.storageName)
            .allowJavascript(profile.javaScript)
            .viewportMode(if (profile.desktop && config.size == null) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                else GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
            .userAgentMode(if (profile.desktop) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                else GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
        if (profile.mode == AgentMode.CUSTOM) settings.userAgentOverride(profile.customAgent)
        else if (config.platform != Platform.DEVICE) {
            val version = GeckoSession.getDefaultUserAgent().substringAfter("Firefox/", config.channel.version)
            settings.userAgentOverride(profile.firefoxAgent(version))
        }
        session = GeckoSession(settings.build())
        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onNewSession(s: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                if (closed || uri != "about:blank" && !Address.isSite(uri)) return null
                val child = events.adoptTab(uri) { childEvents ->
                    GeckoTab(context, runtime, profile, english, childEvents, popup = true)
                } as? GeckoTab ?: return null
                return GeckoResult.fromValue(child.session)
            }
            override fun onLoadRequest(s: GeckoSession, request: GeckoSession.NavigationDelegate.LoadRequest):
                GeckoResult<AllowOrDeny> = GeckoResult.fromValue(if (request.uri.startsWith("https://") || request.uri == local?.url)
                    AllowOrDeny.ALLOW else AllowOrDeny.DENY)
            override fun onLocationChange(s: GeckoSession, url: String?,
                perms: List<GeckoSession.PermissionDelegate.ContentPermission>, hasUserGesture: Boolean) {
                if (closed || url == null || url == "about:blank") return
                selfCheck = url == local?.url
                if (selfCheck) events.address(Address.CHECK)
                else if (url.startsWith("https://")) events.address(url)
            }
            override fun onCanGoBack(s: GeckoSession, canGoBack: Boolean) {
                previous = canGoBack
                if (!closed) events.history(previous, next)
            }
            override fun onCanGoForward(s: GeckoSession, canGoForward: Boolean) {
                next = canGoForward
                if (!closed) events.history(previous, next)
            }
            override fun onLoadError(s: GeckoSession, uri: String?, error: WebRequestError): GeckoResult<String>? {
                if (!closed) events.error(true)
                return null
            }
        }
        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(s: GeckoSession, url: String) {
                if (!closed) { events.error(false); events.progress(1) }
            }
            override fun onProgressChange(s: GeckoSession, progress: Int) {
                if (!closed) events.progress(progress)
            }
            override fun onPageStop(s: GeckoSession, success: Boolean) {
                if (!closed && success) events.progress(100)
            }
        }
        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onCloseRequest(s: GeckoSession) { if (!closed) events.closeTab() }
            override fun onTitleChange(s: GeckoSession, title: String?) {
                if (!closed && title != null) events.title(title)
            }
            override fun onCrash(s: GeckoSession) { if (!closed) events.error(true) }
            override fun onKill(s: GeckoSession) { if (!closed) events.error(true) }
        }
        if (!popup) session.open(runtime)
        host.setSession(session)
        if (profile.javaScript && config.requiresScript) {
            val main = Handler(Looper.getMainLooper())
            runtime.webExtensionController.ensureBuiltIn("resource://android/assets/compat/", "compat@multishell.app")
                .accept({ extension ->
                    main.post {
                        if (!closed) {
                            if (extension == null) events.error(true)
                            else attachSettings(extension)
                        }
                    }
                }, { main.post { if (!closed) events.error(true) } })
        } else ready = true
    }

    @androidx.annotation.UiThread
    private fun attachSettings(extension: WebExtension) {
        session.webExtensionController.setMessageDelegate(extension, object : WebExtension.MessageDelegate {
            override fun onMessage(nativeApp: String, message: Any, sender: WebExtension.MessageSender): GeckoResult<Any>? {
                if (closed || message != "settings" || sender.session !== session) return null
                if (!sender.url.startsWith("https://") && sender.url != local?.url) return null
                return GeckoResult.fromValue(options)
            }
        }, "multishell")
        ready = true
        pending?.let(::load)
    }

    override fun load(url: String) {
        if (!ready) { pending = url; return }
        pending = null
        selfCheck = url == Address.CHECK
        if (!selfCheck) {
            session.loadUri(url)
            return
        }
        runCatching {
            val check = local ?: LocalCheck(context, english, config.channel.title).also { local = it }
            session.loadUri(check.url)
        }.onFailure { events.error(true) }
    }

    override fun back() = session.goBack()
    override fun forward() = session.goForward()
    override fun reload() { if (selfCheck) load(Address.CHECK) else session.reload() }
    override fun active(visible: Boolean) { if (!closed) session.setActive(visible) }
    override fun close() {
        closed = true
        local?.close()
        host.releaseSession()
        session.close()
    }
}
