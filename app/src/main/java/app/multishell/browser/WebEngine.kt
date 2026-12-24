package app.multishell.browser

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.ProfileStore as WebProfiles
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

object WebEngine {
    fun supported(): Boolean = runCatching {
        WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
    }.getOrDefault(false)

    // Use an immutable UUID. A renamed or re-created environment must never inherit another jar.
    @SuppressLint("SetJavaScriptEnabled")
    fun create(context: Context, profile: Profile): WebView {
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
                useWideViewPort = true
                loadWithOverviewMode = profile.mode == AgentMode.DESKTOP
                userAgentString = profile.userAgent(userAgentString)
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

    // Some WebView versions keep a profile loaded after destroy(). Reap it on a cold start.
    fun remove(storageName: String): Boolean {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) return false
        return try {
            WebProfiles.getInstance().deleteProfile(storageName)
            true
        } catch (_: IllegalStateException) {
            false
        }
    }

    fun cleanup(profiles: List<Profile>) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) return
        val keep = profiles.map { it.storageName }.toSet()
        WebProfiles.getInstance().allProfileNames
            .filter { it.matches(Regex("shell_[0-9a-f-]{36}")) && it !in keep }
            .forEach { remove(it) }
    }

    // This reserved origin is served in-process. Never send the check identifiers to a server.
    fun checkResponse(context: Context, request: WebResourceRequest): WebResourceResponse? {
        if (request.url.host != Address.CHECK_HOST) return null
        return WebResourceResponse(
            "text/html", "UTF-8", 200, "OK", mapOf(
                "Cache-Control" to "no-store",
                "Content-Security-Policy" to "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; frame-ancestors 'none'",
                "Referrer-Policy" to "no-referrer"
            ), context.assets.open("check.html")
        )
    }
}
