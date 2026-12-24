package app.multishell.browser

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class AgentMode(val label: String, val platform: Platform? = null, val device: String? = null) {
    MOBILE("手机模式"), DESKTOP("桌面模式"), CUSTOM("已保存的 UA"),
    AUTO("自动"),
    WIN("Windows 10 / 11 · x64", Platform.WINDOWS),
    MAC("macOS · Intel", Platform.MAC),
    LINUX("Linux · x86_64", Platform.LINUX),
    PIXEL("Pixel 9 · Android 15", Platform.ANDROID, "Linux; Android 15; Pixel 9"),
    GALAXY("Galaxy S24 · Android 14", Platform.ANDROID, "Linux; Android 14; SM-S921B"),
    IPHONE("iPhone · iOS 18", Platform.IOS),
    IPAD("iPad · iPadOS 18", Platform.IOS, "iPad; CPU OS 18_0 like Mac OS X");

    companion object {
        fun choices(saved: String) = listOf(AUTO, MOBILE, DESKTOP, WIN, MAC, LINUX, PIXEL, GALAXY, IPHONE, IPAD) +
            if (validLegacy(saved)) listOf(CUSTOM) else emptyList()
        fun validLegacy(value: String) = value.isNotBlank() && value.length <= 512 && value.all { it in ' '..'~' }
    }
}

data class Profile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val color: Int = 0,
    val mode: AgentMode = AgentMode.AUTO,
    val customAgent: String = "",
    val home: String = "",
    val javaScript: Boolean = true,
    val thirdParty: Boolean = false,
    val bookmarks: List<String> = emptyList(),
    val env: Environment = Environment()
) {
    val storageName get() = "shell_$id"

    val desktop get() = if (env.platform == Platform.DEVICE) mode == AgentMode.DESKTOP else !env.platform.mobile

    fun withAgent(next: AgentMode): Profile {
        val os = next.platform ?: when (next) {
            AgentMode.MOBILE -> Platform.ANDROID
            AgentMode.DESKTOP -> Platform.LINUX
            else -> env.platform
        }
        return copy(mode = next, env = env.copy(platform = os))
    }

    val device get() = mode.device ?: env.platform.token
    fun userAgent(default: String): String = when {
        mode == AgentMode.CUSTOM && AgentMode.validLegacy(customAgent) -> customAgent
        env.platform != Platform.DEVICE -> env.platform.userAgent(default, device)
        mode == AgentMode.DESKTOP -> Platform.LINUX.userAgent(default)
        else -> default
    }

    fun toggleBookmark(url: String): Profile {
        if (!Address.isSite(url)) return this
        return copy(bookmarks = if (url in bookmarks) bookmarks - url else listOf(url) + bookmarks)
    }

    fun toJson() = JSONObject()
        .put("id", id).put("name", name).put("color", color)
        .put("mode", mode.name).put("ua", customAgent).put("home", home)
        .put("js", javaScript).put("thirdParty", thirdParty)
        .put("bookmarks", JSONArray(bookmarks))
        .put("environment", env.toJson())

    companion object {
        fun fromJson(obj: JSONObject): Profile {
            val bookmarks = obj.optJSONArray("bookmarks") ?: JSONArray()
            return Profile(
                env = Environment.read(obj.optJSONObject("environment")),
                id = UUID.fromString(obj.getString("id")).toString(),
                name = obj.getString("name"),
                color = obj.optInt("color").coerceIn(0, 5),
                mode = AgentMode.entries.find { it.name == obj.optString("mode") }
                    ?.takeUnless { it == AgentMode.CUSTOM && !AgentMode.validLegacy(obj.optString("ua")) } ?: AgentMode.AUTO,
                customAgent = obj.optString("ua"),
                home = obj.optString("home"),
                javaScript = obj.optBoolean("js", true),
                thirdParty = obj.optBoolean("thirdParty", false),
                bookmarks = List(bookmarks.length()) { bookmarks.getString(it) }.filter(Address::isSite)
            )
        }
    }
}

data class Library(val profiles: List<Profile>, val recent: String? = null) {
    val featured get() = profiles.find { it.id == recent } ?: profiles.firstOrNull()

    fun save(profile: Profile): Library {
        val index = profiles.indexOfFirst { it.id == profile.id }
        val updated = profiles.toMutableList()
        if (index < 0) updated.add(profile) else updated[index] = profile
        return copy(profiles = updated)
    }

    fun remove(id: String) = copy(
        profiles = profiles.filterNot { it.id == id },
        recent = recent?.takeUnless { it == id }
    )

    fun validate(profile: Profile): String? = when {
        profile.name.isBlank() -> "请输入环境名称"
        profile.name.length > 24 -> "名称不能超过 24 个字符"
        profiles.any { it.id != profile.id && it.name.equals(profile.name.trim(), true) } ->
            "已有同名环境，请换一个名称"
        profile.mode == AgentMode.CUSTOM && !AgentMode.validLegacy(profile.customAgent) ->
            "旧版 UA 无效，请从列表重新选择"
        profile.home.isNotBlank() && Address.site(profile.home) == null ->
            "主页需使用有效的 HTTPS 网址"
        else -> profile.env.validate()
    }

    fun encode(): String = JSONObject()
        .put("profiles", JSONArray(profiles.map(Profile::toJson)))
        .put("recent", recent)
        .toString()

    companion object {
        fun initial() = Library(listOf(
            Profile(name = "个人空间"),
            Profile(name = "工作空间", color = 1, mode = AgentMode.DESKTOP)
        ))

        fun decode(raw: String): Library {
            val obj = JSONObject(raw)
            val list = obj.getJSONArray("profiles")
            val profiles = List(list.length()) { Profile.fromJson(list.getJSONObject(it)) }
            require(profiles.distinctBy { it.id }.size == profiles.size)
            return Library(profiles, obj.optString("recent").takeIf { id -> profiles.any { it.id == id } })
        }
    }
}

class ProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences("environments", Context.MODE_PRIVATE)

    fun read(): Library = prefs.getString("library", null)?.let(Library::decode)
        ?: Library.initial().also { write(it) }

    fun write(library: Library) {
        prefs.edit { putString("library", library.encode()) }
    }
}
