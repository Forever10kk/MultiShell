package app.multishell.browser

import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

class CheckPageTest {
    private val device = InstrumentationRegistry.getInstrumentation()

    private fun readMarkers(profile: Profile, extra: Boolean = false, target: Profile = profile): List<String> {
        val result = CompletableFuture<String>()
        lateinit var web: WebView
        device.runOnMainSync {
            web = WebEngine.create(device.targetContext, profile)
            web.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(v: WebView, req: WebResourceRequest) =
                    WebEngine.checkResponse(device.targetContext, req, profile = target)

                override fun onPageFinished(v: WebView, url: String) {
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        v.evaluateJavascript(
                            (if (extra) "['threads','memory','touch','ratio','dnt','canvas','audio','storage','database','diff','platform']"
                                else "['cookie','storage','agent','platform','language','timezone','geo','size','rtc','gl']") +
                                ".map(id => document.getElementById(id).textContent)"
                        ) { result.complete(it) }
                    }, if (extra) 800 else 260)
                }
            }
            web.loadUrl(Address.CHECK)
        }
        try {
            val data = JSONArray(result.get(20, TimeUnit.SECONDS))
            return List(data.length()) { data.getString(it) }
        } finally {
            device.runOnMainSync {
                WebEngine.flush(web)
                web.destroy()
            }
        }
    }

    @Test
    fun pageReadsActualProfileOptions() {
        val profile = Profile(name = "Emulation", env = Environment(platform = Platform.WINDOWS,
            language = "fr-FR", ui = UiLanguage.ZH, zone = "Asia/Tokyo", location = Location(35.6, 139.7),
            size = ScreenSize(1366, 768), rtc = Rtc.OFF, graphics = Graphics.OFF))
        try {
            val readings = readMarkers(profile)
            assertTrue(readings[2].contains("Windows NT"))
            assertEquals(listOf("Win32", "fr-FR", "Asia/Tokyo", "35.6, 139.7",
                "1366 × 768 CSS px", "禁用或不可用", "禁用或不可用"), readings.drop(3))
            val changed = readMarkers(profile.copy(env = Environment(platform = Platform.IOS, rtc = Rtc.RELAY)))
            assertEquals("iPhone", changed[3])
            assertEquals("仅中继", changed[8])
            assertEquals(readings.take(2), changed.take(2))
        } finally {
            device.runOnMainSync { WebEngine.remove(profile.storageName) }
        }
    }

    @Test
    fun phoneModelIsVisibleToTheWebPage() {
        val p = Profile(name = "UA").withAgent(AgentMode.XIAOMI_15_ULTRA)
        try {
            val values = readMarkers(p)
            assertTrue(values[2].contains("Linux; Android 15; 25010PN30C"))
            assertEquals("Linux armv8l", values[3])
            val galaxy = readMarkers(p.withAgent(AgentMode.GALAXY_S25_ULTRA))
            assertTrue(galaxy[2].contains("Linux; Android 15; SM-S938B"))
            assertEquals(values.take(2), galaxy.take(2))
        } finally {
            device.runOnMainSync { WebEngine.remove(p.storageName) }
        }
    }

    @Test
    fun interfaceLanguageAndWebLanguageAreIndependent() {
        val p = Profile(name = "Locale", env = Environment(language = "fr-FR",
            ui = UiLanguage.read("ja-JP"), rtc = Rtc.OFF, graphics = Graphics.OFF))
        try {
            val values = readMarkers(p)
            assertEquals("fr-FR", values[4])
            assertEquals(listOf("無効または利用不可", "無効または利用不可"), values.takeLast(2))
        } finally {
            device.runOnMainSync { WebEngine.remove(p.storageName) }
        }
    }

    @Test
    fun measuresHardwareAndRestrictionsAndRestoresValues() {
        val p = DevicePreset.WINDOWS.applyTo(Profile(name = "Hardware"))
        val restricted = p.env.device.copy(doNotTrack = true, blockCanvasRead = true, blockOfflineAudio = true,
            blockLocal = true, blockDatabase = true)
        try {
            val first = readMarkers(p)
            val readings = readMarkers(p.copy(env = p.env.copy(device = restricted)), extra = true)
            assertEquals(listOf("8", "8 GB", "0", "1", "1", "已限制", "禁用或不可用",
                "已限制", "禁用或不可用", "0", "Win32"), readings)
            val restored = readMarkers(DevicePreset.IPAD.applyTo(p), extra = true)
            assertEquals("iPad", restored.last())
            assertEquals("可用", restored[5])
            assertTrue(restored[8].matches(Regex("[0-9A-F]{8}-[0-9A-F]{4}")))
            assertEquals(first[1], restored[7])
        } finally {
            device.runOnMainSync { WebEngine.remove(p.storageName) }
        }
    }

    @Test
    fun reopeningPreservesAllThreeStoresUntilExplicitReset() {
        val profile = DevicePreset.PIXEL.applyTo(Profile(name = "Pixel"))
        val first = Session(profile.id, true).open(profile)
        val next = Session(profile.id, true).open(profile)
        val other = profile.copy(id = java.util.UUID.randomUUID().toString(), name = "Other")
        val reset = profile.copy(id = java.util.UUID.randomUUID().toString())
        try {
            fun markers(p: Profile): List<String> {
                val row = readMarkers(p, extra = true)
                assertEquals("0", row[9])
                return listOf(readMarkers(p)[0], row[7], row[8])
            }
            val original = markers(first)
            assertEquals(original, markers(first))
            val separate = markers(other)
            assertEquals(original, markers(next))
            device.runOnMainSync { WebEngine.discard(profile.storageName) }
            val reopened = markers(reset)
            for (i in original.indices) {
                assertTrue(reopened[i].matches(Regex("[0-9A-F]{8}-[0-9A-F]{4}")))
                assertNotEquals(original[i], reopened[i])
                assertNotEquals(original[i], separate[i])
            }
            assertEquals(separate, markers(other))
            assertEquals(first.env, next.env)
            assertEquals(first.mode, next.mode)
        } finally {
            device.runOnMainSync {
                listOf(profile, other, reset).forEach { WebEngine.remove(it.storageName) }
            }
        }
    }

    @Test
    fun storageProbeDetectsReusedStorageWithoutOverwritingIt() {
        val a = Profile(name = "A")
        val b = Profile(name = "B")
        try {
            val original = readMarkers(a, extra = true)
            assertEquals("0", original[9])
            // Simulate a routing error by opening A's real WebView store for B's check.
            val mismatch = readMarkers(a, extra = true, target = b)
            assertEquals("3", mismatch[9])
            assertEquals("读到了其他环境的标记", mismatch[7])
            assertEquals(mismatch[7], mismatch[8])
            assertEquals(original, readMarkers(a, extra = true))
        } finally {
            device.runOnMainSync { WebEngine.remove(a.storageName) }
        }
    }

    @Test
    fun wrongTargetShowsDifferencesWithoutOverwritingReadings() {
        val actual = DevicePreset.PIXEL.applyTo(Profile(name = "Measured"))
        val target = actual.copy(env = actual.env.copy(device = actual.env.device.copy(threads = 12, touch = 0)))
        try {
            val values = readMarkers(actual, extra = true, target = target)
            assertEquals("8", values[0])
            assertEquals("5", values[2])
            assertEquals("2", values[9])
        } finally {
            device.runOnMainSync { WebEngine.remove(actual.storageName) }
        }
    }

    @Test
    fun localStorageAndCookiesAreIndependentAndStable() {
        val a = Profile(name = "A")
        val b = Profile(name = "B", mode = AgentMode.CUSTOM, customAgent = "MultiShell-Test/1")
        try {
            val first = readMarkers(a)
            val second = readMarkers(b)
            for (index in 0..1) {
                assertTrue(first[index].matches(Regex("[0-9A-F]{8}-[0-9A-F]{4}")))
                assertTrue(second[index].matches(Regex("[0-9A-F]{8}-[0-9A-F]{4}")))
                assertNotEquals(first[index], second[index])
            }
            assertEquals("MultiShell-Test/1", second[2])
            assertEquals(first, readMarkers(a))
            assertEquals(second, readMarkers(b))
        } finally {
            device.runOnMainSync {
                WebEngine.remove(a.storageName)
                WebEngine.remove(b.storageName)
            }
        }
    }
}
