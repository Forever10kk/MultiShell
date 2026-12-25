package app.multishell.browser

import android.net.Uri
import com.cefrium.*

internal fun configureLanguage(data: CefriumProfile, language: String) {
    // This SDK supports per-navigation language headers only.
}

internal fun configureCookies(browser: CefriumBrowser, topLevel: () -> String) {
    browser.setResourceInterceptor(object : CefriumResourceInterceptor {
        private fun firstParty(url: String, top: String): Boolean {
            val host = Uri.parse(url).host ?: return false
            val site = Uri.parse(top).host ?: return false
            return site.isNotEmpty() && (host == site || host.endsWith(".$site"))
        }
        override fun onCanSendCookie(url: String, name: String, value: String) = firstParty(url, topLevel())
        override fun onCanSaveCookie(url: String, name: String, value: String) = firstParty(url, topLevel())
    })
}
