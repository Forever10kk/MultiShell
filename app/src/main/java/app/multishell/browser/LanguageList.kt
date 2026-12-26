package app.multishell.browser

import java.util.Locale

object LanguageList {
    private val base by lazy {
        val popular = listOf("zh-CN", "zh-TW", "zh-HK", "en-US", "en-GB", "ja-JP", "ko-KR",
            "fr-FR", "de-DE", "es-ES", "ru-RU", "pt-BR", "it-IT", "ar-SA", "th-TH", "vi-VN", "id-ID", "tr-TR")
        val others = Locale.getAvailableLocales().filter { it.country.length == 2 && it.language.length in 2..3 }
            .map { it.toLanguageTag() }.filter(Environment::validLanguage).sorted()
        (popular + others).distinct()
    }
    fun tags(env: Environment) = (base + listOfNotNull(env.language.takeIf { it.isNotEmpty() },
        env.ui.name.takeUnless { it == "WEB" || it == "APP" })).distinct()
}
