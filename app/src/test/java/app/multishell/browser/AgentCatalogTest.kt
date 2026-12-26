package app.multishell.browser

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AgentCatalogTest {
    @Test fun catalogContainsDistinctModelsAndKeepsOldIdentifiers() {
        val phones = AgentMode.phones
        assertTrue(phones.size >= 100)
        assertEquals(phones.size, phones.map { it.modelCode }.distinct().size)
        assertEquals(phones.size, phones.map { it.label.substringBefore(" · ") }.distinct().size)
        assertEquals(PhoneBrand.entries.toSet(), phones.map { it.brand }.toSet())
        assertEquals("Linux; Android 15; Pixel 9", AgentMode.PIXEL.device)
        assertEquals("Linux; Android 14; SM-S921B", AgentMode.GALAXY.device)
        assertEquals(AgentMode.choices("").size, AgentMode.choices("").distinct().size)
        assertTrue(AgentMode.choices("").containsAll(phones))
    }

    @Test fun allModelsRoundTripAndUseTheSelectedEngine() {
        val saved = Profile(name = "Catalog", customAgent = "Saved/1")
        for (mode in AgentMode.phones) {
            val profile = saved.withAgent(mode)
            val device = "Linux; Android ${mode.android}; ${mode.modelCode}"
            assertEquals(device, profile.device)
            assertEquals(device, JSONObject(profile.checkOptions()).getString("agentPart"))
            assertEquals(Platform.ANDROID, profile.env.platform)
            assertEquals(profile, Profile.fromJson(profile.toJson()))
            assertTrue(profile.userAgent("Chrome/140.0").contains("($device) AppleWebKit/537.36"))
            for (channel in listOf(Channel.C158, Channel.C152, Channel.GECKO, Channel.GECKO152)) {
                val source = profile.copy(env = profile.env.copy(channel = channel))
                if (channel.family == Family.FIREFOX) {
                    val ua = source.firefoxAgent(channel.version)
                    assertTrue(AgentMode.validLegacy(ua))
                    assertTrue(ua.contains("Firefox/${channel.version}"))
                    assertTrue(ua.contains(device))
                    continue
                }
                val sent = Profile.fromJson(JSONObject(SessionResources.forChromium(source)))
                assertEquals(AgentMode.CUSTOM, sent.mode)
                assertTrue(AgentMode.validLegacy(sent.customAgent))
                assertTrue(sent.customAgent.contains("Chrome/${channel.version}"))
                assertTrue(sent.customAgent.contains(device))
                assertEquals(mode, source.mode)
                assertEquals("Saved/1", source.customAgent)
                assertEquals(profile.storageName, sent.storageName)
            }
        }
    }
}
