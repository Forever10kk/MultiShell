package app.multishell.browser

import java.net.IDN
import java.net.URI
import java.net.URLEncoder

object Address {
    const val CHECK_HOST = "check.multishell.invalid"
    const val CHECK = "https://$CHECK_HOST/"

    fun isSite(url: String): Boolean = url.startsWith("https://", true) && site(url) != null

    fun site(input: String): String? {
        val value = input.trim().removePrefixIgnoreCase("https://")
        if (value.isBlank() || value.any { it.isWhitespace() || it.isISOControl() || it == '\\' }) return null
        val authority = value.takeWhile { it !in "/?#" }
        if (authority.isEmpty() || '@' in authority || '%' in authority || authority.endsWith(':')) return null
        return runCatching {
            val rawHost = if (authority.startsWith('[')) {
                if (']' !in authority) return null
                authority.substringBefore(']') + "]"
            } else authority.substringBefore(':')
            val host = if (rawHost.startsWith('[')) rawHost
                else IDN.toASCII(rawHost, IDN.USE_STD3_ASCII_RULES)
            if (!host.contains('.') && host != "localhost" && !host.startsWith('[')) return null
            val suffix = authority.drop(rawHost.length)
            if (suffix.isNotEmpty() && !suffix.matches(Regex(":[0-9]{1,5}"))) return null
            val uri = URI("https://" + host + suffix + value.drop(authority.length))
            if (uri.host == null || uri.port !in -1..65535 || uri.port == 0 || uri.userInfo != null) return null
            uri.toASCIIString()
        }.getOrNull()
    }

    fun resolve(input: String): String? {
        val value = input.trim()
        if (value.isBlank() || value.any(Char::isISOControl)) return null
        site(value)?.let { return it }
        if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(value) ||
            value.startsWith("//") || value.contains('\\') || '@' in value) return null
        return "https://www.bing.com/search?q=" + URLEncoder.encode(value, Charsets.UTF_8)
    }

    private fun String.removePrefixIgnoreCase(prefix: String) =
        if (startsWith(prefix, ignoreCase = true)) drop(prefix.length) else this
}
