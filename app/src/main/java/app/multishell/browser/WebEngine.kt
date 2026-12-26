package app.multishell.browser

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.ProfileStore as WebProfiles
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebStorageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.util.UUID

object WebEngine {
    private val suffix = "multishell_" + UUID.randomUUID()

    fun beginProcess() = WebView.setDataDirectorySuffix(suffix)

    // WebView can recycle internal profile directory numbers after a crash.
    // Never mount a previous process's data root, even while it is being removed.
    internal fun removePreviousRoots(context: Context) {
        for ((parent, prefix) in listOf(context.dataDir to "app_webview", context.cacheDir to "WebView")) {
            val old = Regex("${prefix}_multishell_[0-9a-f-]{36}")
            parent.listFiles()?.filter {
                it.name != "${prefix}_$suffix" && (it.name == prefix || old.matches(it.name))
            }?.forEach { directory ->
                runCatching {
                    java.nio.file.Files.walk(directory.toPath()).use { paths ->
                        paths.sorted(Comparator.reverseOrder()).forEach { java.nio.file.Files.deleteIfExists(it) }
                    }
                }
            }
        }
    }

    fun supported(): Boolean = runCatching {
        WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
    }.getOrDefault(false)

    fun provider() = runCatching { WebView.getCurrentWebViewPackage() }.getOrNull()

    fun canScript() = runCatching {
        WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
    }.getOrDefault(false)

    fun load(web: WebView, url: String, profile: Profile) {
        val language = profile.env.language
        if (language.isBlank()) web.loadUrl(url)
        else web.loadUrl(url, mapOf("Accept-Language" to language))
    }

    // Use an immutable UUID. A renamed or re-created environment must never inherit another jar.
    @SuppressLint("SetJavaScriptEnabled")
    fun create(context: Context, profile: Profile): WebView {
        val config = profile.env
        check(config.channel == Channel.SYSTEM)
        check(config.validate() == null)
        val web = WebView(context)
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                WebViewCompat.setProfile(web, profile.storageName)
                val current = WebViewCompat.getProfile(web)
                check(current.name == profile.storageName)
                current.cookieManager.setAcceptThirdPartyCookies(web, profile.thirdParty)
            } else {
                error("This WebView cannot isolate profiles")
            }
            with(web.settings) {
                javaScriptEnabled = profile.javaScript
                domStorageEnabled = true
                allowContentAccess = false
                allowFileAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                javaScriptCanOpenWindowsAutomatically = false
                setGeolocationEnabled(false)
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                useWideViewPort = config.size == null
                loadWithOverviewMode = profile.desktop && config.size == null
                userAgentString = profile.userAgent(userAgentString)
            }
            val platform = config.platform
            if (platform != Platform.DEVICE &&
                WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
                val metadata = UserAgentMetadata.Builder(WebSettingsCompat.getUserAgentMetadata(web.settings))
                    .setPlatform(platform.title)
                    .setPlatformVersion(profile.mode.android?.let { "$it.0.0" } ?: platform.version)
                    .setMobile(platform.mobile).setBitness(64)
                    .setArchitecture(if (platform.mobile) "arm" else "x86")
                    .setModel(profile.mode.modelCode ?: when {
                        profile.mode == AgentMode.IPAD -> "iPad"
                        platform == Platform.IOS -> "iPhone"
                        else -> ""
                    })
                WebSettingsCompat.setUserAgentMetadata(web.settings, metadata.build())
            }
            if (profile.javaScript && config.requiresScript) {
                if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                    val script = context.assets.open("environment.js").bufferedReader().use { it.readText() }
                    val options = profile.scriptOptions().toString()
                    WebViewCompat.addDocumentStartJavaScript(web, script + "(" + options + ");", setOf("*"))
                } else {
                    error("Document start scripts are unavailable")
                }
            }
            web.importantForAutofill = WebView.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            return web
        } catch (error: RuntimeException) {
            web.destroy()
            throw error
        }
    }

    fun flush(web: WebView) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            WebViewCompat.getProfile(web).cookieManager.flush()
        }
    }

    // Erase site data now. Keep this profile name reserved until process exit
    // so an asynchronous deletion can never overlap another visit's directory.
    fun discard(storageName: String) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) return
        val profile = WebProfiles.getInstance().getProfile(storageName) ?: return
        val cookies = profile.cookieManager
        profile.geolocationPermissions.clearAll()
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
            WebStorageCompat.deleteBrowsingData(profile.webStorage) { cookies.flush() }
        } else {
            cookies.removeAllCookies { cookies.flush() }
            profile.webStorage.deleteAllData()
        }
    }

    fun remove(storageName: String): Boolean {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) return false
        return try {
            val profiles = WebProfiles.getInstance()
            storageName !in profiles.allProfileNames || profiles.deleteProfile(storageName)
        } catch (_: IllegalStateException) {
            false
        }
    }

    // This reserved origin is served in-process. Never send the check identifiers to a server.
    fun checkResponse(context: Context, request: WebResourceRequest, english: Boolean = false,
                      profile: Profile? = null): WebResourceResponse? {
        if (request.url.host != Address.CHECK_HOST) return null
        val provider = provider()
        val version = org.json.JSONObject.quote(
            (provider?.packageName ?: "WebView") + " · " + (provider?.versionName ?: "?"))
        val app = Words(english)
        val words = profile?.let { app.localized(it.env) } ?: app
        val page = BrowserText.page(context.assets.open("check.html").bufferedReader().use { it.readText() }, words.tag)
            .replace("/*WEBVIEW*/null", version)
            .replace("/*ENGLISH*/false", words.english.toString())
            .replace("/*EXPECTED*/{}", profile?.checkOptions() ?: "{}")
        return WebResourceResponse(
            "text/html", "UTF-8", 200, "OK", mapOf(
                "Cache-Control" to "no-store",
                "Content-Security-Policy" to "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; frame-ancestors 'none'",
                "Referrer-Policy" to "no-referrer"
            ), page.byteInputStream()
        )
    }
}
