package app.multishell.browser

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class EnvironmentTest {
    @Test fun migrationPreservesExistingState() {
        val old = Profile(name = "A", bookmarks = listOf("https://example.org"))
        val json = old.toJson().also { it.remove("environment") }
        assertEquals(old, Profile.fromJson(json))
        assertEquals(Environment(), Environment.read(JSONObject()))
    }

    @Test fun environmentPersistsWithIndependentLanguages() {
        val env = Environment(channel = Channel.GECKO, platform = Platform.IOS,
            rtc = Rtc.RELAY, graphics = Graphics.WEBGL1, zone = "America/New_York",
            language = "de-DE", ui = UiLanguage.EN, size = ScreenSize(390, 844), location = Location(0.0, -120.5))
        assertNull(env.validate())
        val profile = Profile(name = "A", env = env)
        val library = Library(listOf(profile))
        assertEquals(library, Library.decode(library.encode()))
        assertFalse(env.scriptSettings().contains("GECKO"))
        assertTrue(profile.userAgent("Chrome/133.0.0.0").contains("CriOS/133.0.0.0"))
    }

    @Test fun validatesInputRanges() {
        assertNotNull(Environment(location = Location(91.0, 0.0)).validate())
        assertNotNull(Environment(location = Location(Double.NaN, 0.0)).validate())
        assertNotNull(Environment(zone = "Invalid/Zone").validate())
        assertNotNull(Environment(language = "en\r\nX-Test: 1").validate())
        assertNotNull(Environment(size = ScreenSize(1920, 0)).validate())
        assertNotNull(Environment(graphics = Graphics.CUSTOM).validate())
        assertNull(Environment(size = ScreenSize(1920, 1080), language = "zh-Hant-TW").validate())
    }

    @Test fun platformControlsLayoutAndUserAgent() {
        listOf(Platform.WINDOWS, Platform.MAC, Platform.LINUX, Platform.ANDROID, Platform.IOS).forEach {
            val profile = Profile(name = "test", env = Environment(platform = it))
            assertEquals(!it.mobile, profile.desktop)
            assertTrue(it.token in profile.userAgent("Chrome/132.0"))
            assertEquals("testUA", profile.copy(mode = AgentMode.CUSTOM, customAgent = "testUA").userAgent(""))
        }
    }
}
