package app.multishell.browser

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class DeviceSettingsTest {
    @Test fun defaultsAndInvalidValuesDoNotActivateDeviceOverrides() {
        val legacy = Environment.read(JSONObject().put("platform","DEVICE"))
        assertFalse(legacy.requiresScript)
        val bad = JSONObject("""{"threads":0,"memory":-1,"touch":15,"ratio":8}""")
        assertEquals(DeviceSettings(), DeviceSettings.read(bad))
        assertNotNull(Environment(device = DeviceSettings(threads = -1)).validate())
        assertTrue(Environment(device = DeviceSettings(touch = 0)).requiresScript)
    }

    @Test fun presetsOnlyChangeDeviceFields() {
        val original = Profile(name = "A", home = "https://example.org", bookmarks = listOf("https://example.org"),
            env = Environment(channel = Channel.GECKO, language = "ja-JP", rtc = Rtc.OFF,
                device = DeviceSettings(blockLocal = true, doNotTrack = true, hideMedia = true)))
        for (preset in DevicePreset.entries) {
            val p = preset.applyTo(original)
            assertEquals(original.id, p.id)
            assertEquals(original.home, p.home)
            assertEquals(original.bookmarks, p.bookmarks)
            assertEquals(original.env.channel, p.env.channel)
            assertEquals("ja-JP", p.env.language)
            assertTrue(p.env.device.blockLocal && p.env.device.hideMedia && p.env.device.doNotTrack)
            assertEquals(Rtc.OFF, p.env.rtc)
            assertTrue(preset.matches(p))
            assertNull(p.env.validate())
            assertEquals(p, Profile.fromJson(p.toJson()))
            assertEquals(preset.agent.platform, p.env.platform)
        }
        assertEquals("iPad", DevicePreset.IPAD.applyTo(original).scriptOptions().getString("navigator"))
    }

    @Test fun expectedValuesCannotCloseThePageScriptOrExposeLocalMetadata() {
        val label = "</script><script>alert(42)</script>"
        val p = Profile(name = "never-render-name", home = "https://example.org/secret",
            env = Environment(zone = "America/New_York", graphics = Graphics.CUSTOM, vendor = label,
                renderer = "ANGLE (X/Y)", device = DeviceSettings(touch = 0)))
        val encoded = p.checkOptions()
        assertFalse(encoded.contains("<"))
        assertFalse(encoded.contains(p.name) || encoded.contains(p.id) || encoded.contains(p.home))
        val values = JSONObject(encoded)
        assertEquals(label, values.getString("vendor"))
        assertEquals("America/New_York", values.getString("zone"))
        assertEquals(0, values.getJSONObject("device").getInt("touch"))
    }
}
