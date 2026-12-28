package app.multishell.browser

import android.content.Context
import android.net.Uri
import android.view.View
import java.lang.reflect.Proxy
import java.util.WeakHashMap

// Use the SDK loaded by the selected pack, including packs published before tabs
// were added to the host. No new pack download or ABI change is required.
internal object ChromiumWindows {
    private val owners = WeakHashMap<Any, TabEvents>()

    private fun listener(browser: Any, setter: String, callback: (String, Array<out Any?>) -> Any?) {
        val method = browser.javaClass.methods.single { it.name == setter && it.parameterCount == 1 }
        val type = method.parameterTypes[0]
        method.invoke(browser, Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { proxy, called, args ->
            when (called.name) {
                "toString" -> "MultiShell $setter"
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args?.get(0)
                else -> callback(called.name, args ?: emptyArray())
                    ?: if (called.returnType == Boolean::class.javaPrimitiveType) false else null
            }
        })
    }

    fun install(browser: Any, context: Context, profile: Profile, english: Boolean, events: TabEvents) {
        owners[browser] = events
        listener(browser, "setOnTitleChangedListener") { _, args -> events.title(args[0] as? String ?: ""); null }
        listener(browser, "setPopupHandler") { name, args ->
            when (name) {
                "onOpenPopup" -> {
                    // Older SDKs expose the destination only, without an adoptable window.
                    val url = args[0] as String
                    if (args[1] == true && Address.isSite(url)) events.newTab(url)
                    true
                }
                "onCreateWindow" -> {
                    val child = requireNotNull(args[0])
                    val url = args[1] as String
                    if (args[2] != true || url.isNotEmpty() && url != "about:blank" && !Address.isSite(url)) false
                    else runCatching {
                        events.adoptTab(url) { childEvents -> Popup(child, context, profile, english, childEvents) } != null
                    }.onFailure { android.util.Log.e("MultiShell", "Popup startup", it) }.getOrDefault(false)
                }
                "onCloseWindow" -> { owners[args[0]]?.closeTab?.invoke(); null }
                else -> null
            }
        }
    }

    private class Popup(
        val browser: Any, val context: Context, val profile: Profile, val english: Boolean, val events: TabEvents
    ) : EngineTab {
        @Volatile private var local: LocalCheck? = null
        @Volatile private var topLevel = ""
        private var closed = false
        private fun call(name: String, vararg args: Any?): Any? = browser.javaClass.methods.single {
            it.name == name && it.parameterCount == args.size
        }.invoke(browser, *args)

        init {
            call("setJavaScriptEnabled", profile.javaScript)
            if (profile.mode == AgentMode.CUSTOM || profile.desktop || profile.env.platform != Platform.DEVICE)
                call("setUserAgentOverride", profile.userAgent("Chrome/" + profile.env.channel.version))
            if (profile.javaScript && profile.env.requiresScript) {
                val script = context.assets.open("environment.js").bufferedReader().use { it.readText() }
                call("addDocumentStartJavaScript", script + "(" + profile.env.scriptSettings() + ");", setOf("*"))
            }
            listener(browser, "setOnUrlChangedListener") { _, args ->
                topLevel = args[0] as String
                if (!closed) events.address(if (topLevel == local?.url) Address.CHECK else topLevel)
                null
            }
            listener(browser, "setOnLoadingStateChangedListener") { _, args ->
                if (!closed) {
                    events.error(false)
                    events.history(args[1] as Boolean, args[2] as Boolean)
                    events.progress(if (args[0] == true) 1 else 100)
                }
                null
            }
            listener(browser, "setResourceInterceptor") { name, args ->
                when (name) {
                    "shouldBlockRequest" -> {
                        val request = requireNotNull(args[0])
                        val url = request.javaClass.getField("url").get(request) as String
                        val main = request.javaClass.getField("isMainFrame").getBoolean(request)
                        if (main) topLevel = url
                        main && url != local?.url && !Address.isSite(url)
                    }
                    "onCanSendCookie", "onCanSaveCookie" -> {
                        val host = Uri.parse(args[0] as String).host
                        // Chromium 156 lacks the top-level URL argument.
                        val site = Uri.parse(if (args.size == 4) args[1] as String else topLevel).host
                        profile.thirdParty || host != null && !site.isNullOrEmpty() && (host == site || host.endsWith(".$site"))
                    }
                    else -> null
                }
            }
            install(browser, context, profile, english, events)
        }

        override val view get() = call("getSurfaceContainer") as View
        override fun load(url: String) {
            if (url == Address.CHECK) {
                val check = local ?: LocalCheck(context, english, profile.env.channel.title).also { local = it }
                call("loadUrl", check.url)
            } else if (Address.isSite(url)) {
                if (profile.env.language.isBlank()) call("loadUrl", url)
                else call("loadUrl", url, mapOf("Accept-Language" to profile.env.language))
            }
        }
        override fun back() { call("goBack") }
        override fun forward() { call("goForward") }
        override fun reload() { call("reload") }
        override fun active(visible: Boolean) { if (!closed) call(if (visible) "onResume" else "onPause") }
        override fun close() {
            if (closed) return
            closed = true
            owners.remove(browser)
            local?.close()
            call("flushCookies")
            call("close")
        }
    }
}
