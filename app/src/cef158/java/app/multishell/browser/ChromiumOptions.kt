package app.multishell.browser

import android.net.Uri
import com.cefrium.*

internal fun configureLanguage(data: CefriumProfile, language: String) {
    data.setAcceptLanguages(language)
}

internal fun configureCookies(browser: CefriumBrowser, topLevel: () -> String) {
    browser.setResourceInterceptor(object : CefriumResourceInterceptor {
        private fun firstParty(url: String, top: String): Boolean {
            val host = Uri.parse(url).host ?: return false
            val site = Uri.parse(top).host ?: return false
            return site.isNotEmpty() && (host == site || host.endsWith(".$site"))
        }
        override fun onCanSendCookie(url: String, top: String, name: String, value: String) = firstParty(url, top)
        override fun onCanSaveCookie(url: String, top: String, name: String, value: String) = firstParty(url, top)
    })
}
