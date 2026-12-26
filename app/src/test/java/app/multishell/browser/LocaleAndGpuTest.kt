package app.multishell.browser

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class LocaleAndGpuTest {
    @Test fun interfaceCanFollowWebOrOverrideItWithoutChangingWebSettings() {
        val app = Words(false)
        val profile = Environment(language = "ja-JP")
        assertEquals("ja-JP", app.localized(profile).tag)
        assertEquals("zh-CN", app.localized(Environment()).tag)
        val override = profile.copy(ui = UiLanguage.read("fr-ca"))
        assertEquals("fr-CA", app.localized(override).tag)
        assertEquals(profile.scriptSettings(), override.scriptSettings())
        assertEquals(override, Environment.read(override.toJson()))
        val custom = Environment(language = "de-AT-1901", ui = UiLanguage.read("sl-IT-rozaj"))
        val tags = LanguageList.tags(custom)
        assertTrue(tags.containsAll(listOf("ja-JP", "zh-TW", "de-AT-1901", "sl-IT-rozaj")))
        assertEquals(tags.distinct(), tags)
    }

    @Test fun preservesLegacyLanguages() {
        mapOf("EN" to UiLanguage.EN, "ZH" to UiLanguage.ZH, "APP" to UiLanguage.APP).forEach { (tag, setting) ->
            val env = Environment.read(JSONObject().put("ui", tag).put("language", "it-IT"))
            assertEquals(setting, env.ui)
            assertEquals(env, Environment.read(env.toJson()))
        }
        assertEquals(UiLanguage.APP, UiLanguage.read("en\ninvalid"))
    }

    @Test fun translationsCoverTheSameBrowserAndCheckLabels() {
        val keys = BrowserText.dictionary("ja").keys
        assertTrue("Menu" in keys && "Profile check" in keys && "Renderer" in keys)
        listOf("zh-Hant", "ko", "fr", "de", "es", "ru", "pt", "it", "ar", "tr", "vi", "id", "th").forEach {
            assertTrue(BrowserText.supports(it))
            assertEquals(keys, BrowserText.dictionary(it).keys)
            assertTrue(BrowserText.dictionary(it).values.none(String::isBlank))
        }
        assertEquals("zh-Hant", BrowserText.code("zh-HK"))
        assertEquals("zh", BrowserText.code("zh-Hans-HK"))
        assertFalse(BrowserText.supports("zxx"))
        assertEquals("Menu", Words("zxx")("菜单", "Menu"))
    }

    @Test fun gpuChoicesArePairedAndPersist() {
        assertEquals(8, GpuCatalog.models.size)
        assertEquals(85, GpuCatalog.models.values.flatten().distinct().size)
        val nvidia = GpuCatalog.select(Environment(), "NVIDIA Corporation", "NVIDIA GeForce RTX 4070")
        assertEquals(nvidia, GpuCatalog.select(nvidia, nvidia.vendor))
        GpuCatalog.models.forEach { (vendor, renderers) ->
            val selected = GpuCatalog.select(nvidia, vendor)
            if (vendor != nvidia.vendor) assertEquals(renderers.first(), selected.renderer)
            renderers.forEach { renderer ->
                val env = GpuCatalog.select(selected, vendor, renderer)
                assertNull(env.validate())
                assertEquals(env, Environment.read(env.toJson()))
                assertEquals(renderer, JSONObject(env.scriptSettings()).getString("renderer"))
            }
        }
        assertThrows(IllegalArgumentException::class.java) { GpuCatalog.select(nvidia, "ARM", nvidia.renderer) }
        assertFalse(JSONObject(nvidia.copy(graphics = Graphics.OFF).scriptSettings()).has("vendor"))
    }

    @Test fun customModeHonorsSavedValuesAndUsesPlatformForNewOnes() {
        val legacy = Environment(graphics = Graphics.CUSTOM, vendor = "Saved GPU", renderer = "Legacy")
        assertEquals(legacy, GpuCatalog.enable(Environment.read(legacy.toJson())))
        assertEquals("Apple Inc.", GpuCatalog.enable(Environment(platform = Platform.MAC)).vendor)
        assertEquals("Intel", GpuCatalog.enable(Environment(platform = Platform.WINDOWS)).vendor)
        assertEquals("Qualcomm", GpuCatalog.enable(Environment(platform = Platform.ANDROID)).vendor)
    }
}
