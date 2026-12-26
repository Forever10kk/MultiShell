package app.multishell.browser

import androidx.compose.runtime.staticCompositionLocalOf

class Words(val tag: String) {
    constructor(english: Boolean) : this(if (english) "en-US" else "zh-CN")
    private val code = BrowserText.code(tag)
    val english = code != "zh"
    val needsHost = code != "zh" && code != "en"
    operator fun invoke(zh: String, en: String): String =
        if (!english) zh else BrowserText.dictionary(code)[en] ?: en
    fun mode(profile: Profile): String {
        val os = profile.env.platform
        if (os != Platform.DEVICE) return os.title
        return when (profile.mode) {
            AgentMode.MOBILE -> invoke("手机模式", "Mobile")
            AgentMode.DESKTOP -> invoke("桌面模式", "Desktop")
            AgentMode.CUSTOM -> invoke("已保存的 UA", "Saved UA")
            AgentMode.AUTO -> invoke("设备默认", "Device default")
            else -> profile.mode.label
        }
    }

    fun localized(env: Environment) = Words(env.ui.resolve(env.language, tag))
}

val LocalWords = staticCompositionLocalOf { Words(false) }
