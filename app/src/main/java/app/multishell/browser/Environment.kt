package app.multishell.browser

import org.json.JSONObject
import java.time.ZoneId
import java.util.Locale

enum class Family(val title: String) {
    WEBVIEW("Chromium · WebView"), CHROMIUM("Chromium"), FIREFOX("Firefox · Gecko")
}

// Keys map to independently signed companion packages. Never infer a version from the UA.
enum class Channel(val family: Family, val key: String, val version: String) {
    SYSTEM(Family.WEBVIEW, "base", ""),
    C158(Family.CHROMIUM, "c158108", "158.0.8127.108"),
    C158_PREVIOUS(Family.CHROMIUM, "c15818", "158.0.8127.18"),
    C156(Family.CHROMIUM, "c15696", "156.0.8078.96"),
    C154(Family.CHROMIUM, "c15498", "154.0.8037.98"),
    C152(Family.CHROMIUM, "c15282", "152.0.7977.82"),
    GECKO(Family.FIREFOX, "g162", "162.0"),
    GECKO161(Family.FIREFOX, "g161", "161.0"),
    GECKO160(Family.FIREFOX, "g160", "160.0"),
    GECKO159(Family.FIREFOX, "g159", "159.0"),
    GECKO158(Family.FIREFOX, "g158", "158.0"),
    GECKO157(Family.FIREFOX, "g157", "157.0"),
    GECKO156(Family.FIREFOX, "g156", "156.0"),
    GECKO155(Family.FIREFOX, "g155", "155.0"),
    GECKO154(Family.FIREFOX, "g154", "154.0"),
    GECKO153(Family.FIREFOX, "g153", "153.0"),
    GECKO152(Family.FIREFOX, "g152", "152.0");

    val title get() = (family.title + " " + version).trim()
    val packageName get() = "app.multishell.browser.engine.$key"
    val nativeLibrary get() = if (family == Family.FIREFOX) "libxul.so" else "libcef.so"
    val previous get() = this != SYSTEM && this != C158 && this != GECKO
    // Component revisions are independent of the launcher version.
    val revision get() = when (this) {
        C158, C158_PREVIOUS, GECKO, GECKO161 -> 3
        else -> 4
    }
    val revisionName get() = "0.$revision.0"
    val singleProfile get() = this == C154 || this == C152
    val fileId get() = (if (family == Family.FIREFOX) "Gecko" else "Chromium") + "-" + version
}

enum class Platform(
    val title: String, val navigator: String, val token: String, val version: String, val mobile: Boolean
) {
    DEVICE("", "", "", "", true),
    WINDOWS("Windows", "Win32", "Windows NT 10.0; Win64; x64", "10.0.0", false),
    MAC("macOS", "MacIntel", "Macintosh; Intel Mac OS X 10_15_7", "10.15.7", false),
    LINUX("Linux", "Linux x86_64", "X11; Linux x86_64", "6.0.0", false),
    ANDROID("Android", "Linux armv8l", "Linux; Android 15; K", "15.0.0", true),
    IOS("iOS", "iPhone", "iPhone; CPU iPhone OS 18_0 like Mac OS X", "18.0.0", true);

    fun userAgent(default: String, device: String = token): String {
        if (this == DEVICE) return default
        val chrome = Regex("""Chrome/[\d.]+""").find(default)?.value.orEmpty()
        val prefix = "Mozilla/5.0 ($device)"
        if (this == IOS) {
            return "$prefix AppleWebKit/605.1.15 (KHTML, like Gecko) " +
                chrome.replace("Chrome/", "CriOS/") + " Mobile/15E148 Safari/604.1"
        }
        val form = if (mobile) " Mobile" else ""
        return "$prefix AppleWebKit/537.36 (KHTML, like Gecko) $chrome$form Safari/537.36"
    }
}

enum class Rtc { DEFAULT, RELAY, OFF }
enum class Graphics { DEFAULT, WEBGL1, OFF, CUSTOM }
data class UiLanguage private constructor(val name: String) {
    companion object {
        val APP = UiLanguage("APP")
        val WEB = UiLanguage("WEB")
        val ZH = UiLanguage("zh-CN")
        val EN = UiLanguage("en-US")
        fun read(tag: String) = when (tag) {
            "ZH" -> ZH
            "EN" -> EN
            "WEB" -> WEB
            "APP", "" -> APP
            else -> if (Environment.validLanguage(tag)) UiLanguage(Locale.forLanguageTag(tag).toLanguageTag()) else APP
        }
    }

    fun resolve(web: String, app: String) = when (this) {
        APP -> app
        WEB -> web.ifBlank { app }
        else -> name
    }
}

data class ScreenSize(val width: Int, val height: Int) {
    val label get() = "$width × $height"
    fun valid() = width in 280..2560 && height in 280..2560 && width * height <= 4_096_000
}

data class Location(val latitude: Double, val longitude: Double) {
    fun valid() = latitude in -90.0..90.0 && longitude in -180.0..180.0
}

private inline fun <reified T : Enum<T>> JSONObject.setting(key: String, default: T): T =
    enumValues<T>().find { it.name == optString(key) } ?: default

data class Environment(
    val channel: Channel = Channel.SYSTEM,
    val platform: Platform = Platform.DEVICE,
    val rtc: Rtc = Rtc.DEFAULT,
    val graphics: Graphics = Graphics.DEFAULT,
    val vendor: String = "",
    val renderer: String = "",
    val zone: String = "",
    val language: String = "",
    val ui: UiLanguage = UiLanguage.WEB,
    val size: ScreenSize? = null,
    val location: Location? = null,
    val device: DeviceSettings = DeviceSettings()
) {
    val requiresScript get() = platform != Platform.DEVICE || rtc != Rtc.DEFAULT ||
        graphics != Graphics.DEFAULT || zone.isNotEmpty() || language.isNotEmpty() ||
        size != null || location != null || device != DeviceSettings()

    fun validate(): String? = when {
        !device.valid() -> "请选择有效的硬件参数"
        size?.valid() == false -> "分辨率宽高需在 280 到 2560 之间，总像素不超过 4096000"
        location?.valid() == false -> "纬度范围为 −90 到 90，经度范围为 −180 到 180"
        zone.isNotEmpty() && zone !in zones -> "请选择有效时区"
        language.isNotEmpty() && !validLanguage(language) -> "请输入有效的语言标签，如 en-US"
        graphics == Graphics.CUSTOM && listOf(vendor, renderer).any { value ->
            value.isBlank() || value.length > 180 || value.any { it.isISOControl() }
        } -> "请填写 WebGL 厂商和渲染器，每项最多 180 个字符"
        else -> null
    }

    fun scriptSettings(): String {
        val options = toJson().put("navigator", platform.navigator)
        options.remove("ui")
        options.remove("channel")
        if (graphics != Graphics.CUSTOM) {
            options.remove("vendor")
            options.remove("renderer")
        }
        return options.toString()
    }

    fun toJson(): JSONObject = JSONObject()
        .put("channel", channel.name).put("platform", platform.name)
        .put("rtc", rtc.name).put("graphics", graphics.name)
        .put("vendor", vendor).put("renderer", renderer)
        .put("zone", zone).put("language", language).put("ui", ui.name)
        .put("width", size?.width).put("height", size?.height)
        .put("device", device.toJson())
        .put("lat", location?.latitude).put("lon", location?.longitude)

    companion object {
        val zones by lazy { ZoneId.getAvailableZoneIds().plus("UTC").sorted() }
        fun validLanguage(tag: String) =
            tag.matches(Regex("[a-zA-Z]{2,3}(-[a-zA-Z0-9]{2,8}){0,3}")) &&
                runCatching { Locale.Builder().setLanguageTag(tag).build().language.isNotBlank() }.getOrDefault(false)

        fun read(json: JSONObject?): Environment {
            if (json == null) return Environment()
            return with(json) {
                Environment(
                    device = DeviceSettings.read(optJSONObject("device")),
                    channel = setting("channel", Channel.SYSTEM),
                    platform = setting("platform", Platform.DEVICE),
                    rtc = setting("rtc", Rtc.DEFAULT),
                    graphics = setting("graphics", Graphics.DEFAULT),
                    vendor = optString("vendor"), renderer = optString("renderer"),
                    zone = optString("zone"), language = optString("language"),
                    ui = UiLanguage.read(optString("ui", "WEB")),
                    size = if (has("width")) ScreenSize(getInt("width"), getInt("height")) else null,
                    location = if (has("lat")) Location(getDouble("lat"), getDouble("lon")) else null
                )
            }
        }
    }
}
