package app.multishell.browser

import androidx.compose.runtime.staticCompositionLocalOf

class Words(val english: Boolean) {
    operator fun invoke(zh: String, en: String): String = if (english) en else zh
    fun mode(profile: Profile): String {
        val os = profile.env.platform
        if (os != Platform.DEVICE) return os.title
        return when (profile.mode) {
            AgentMode.MOBILE -> invoke("手机模式", "Mobile")
            AgentMode.DESKTOP -> invoke("桌面模式", "Desktop")
            AgentMode.CUSTOM -> invoke("自定义 UA", "Custom UA")
        }
    }

    fun localized(language: UiLanguage) = when (language) {
        UiLanguage.APP -> this
        UiLanguage.ZH -> Words(false)
        UiLanguage.EN -> Words(true)
    }
}

val LocalWords = staticCompositionLocalOf { Words(false) }
