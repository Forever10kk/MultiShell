package app.multishell.browser

import org.json.JSONObject

/** Null leaves that browser API untouched. Zero is a valid touch point count. */
data class DeviceSettings(
    val threads: Int? = null,
    val memory: Int? = null,
    val touch: Int? = null,
    val ratio: Double? = null,
    val doNotTrack: Boolean = false,
    val blockCanvasRead: Boolean = false,
    val blockOfflineAudio: Boolean = false,
    val hideMedia: Boolean = false,
    val blockLocal: Boolean = false,
    val blockDatabase: Boolean = false
) {
    fun valid() = (threads == null || threads in cpuChoices) && (memory == null || memory in ramChoices) &&
        (touch == null || touch in touchChoices) && (ratio == null || ratio in ratioChoices)

    fun toJson() = JSONObject().put("threads", threads).put("memory", memory).put("touch", touch)
        .put("ratio", ratio).put("doNotTrack", doNotTrack).put("blockCanvasRead", blockCanvasRead)
        .put("blockOfflineAudio", blockOfflineAudio).put("hideMedia", hideMedia)
        .put("blockLocal", blockLocal).put("blockDatabase", blockDatabase)

    companion object {
        val cpuChoices = listOf(1, 2, 4, 6, 8, 10, 12, 16, 24, 32)
        val ramChoices = listOf(1, 2, 4, 8)
        val touchChoices = listOf(0, 1, 2, 5, 10)
        val ratioChoices = listOf(1.0, 1.25, 1.5, 2.0, 2.5, 2.625, 2.75, 3.0, 3.5, 4.0)
        fun read(json: JSONObject?): DeviceSettings = if (json == null) DeviceSettings() else with(json) {
            DeviceSettings(
                threads = optInt("threads", -1).takeIf { it in cpuChoices },
                memory = optInt("memory", -1).takeIf { it in ramChoices },
                touch = optInt("touch", -1).takeIf { it in touchChoices },
                ratio = optDouble("ratio").takeIf { it in ratioChoices },
                doNotTrack = optBoolean("doNotTrack"), blockCanvasRead = optBoolean("blockCanvasRead"),
                blockOfflineAudio = optBoolean("blockOfflineAudio"), hideMedia = optBoolean("hideMedia"),
                blockLocal = optBoolean("blockLocal"), blockDatabase = optBoolean("blockDatabase")
            )
        }
    }
}

enum class DevicePreset(
    val agent: AgentMode, val size: ScreenSize, val threads: Int,
    val ram: Int?, val points: Int, val ratio: Double
) {
    PIXEL(AgentMode.PIXEL, ScreenSize(412, 915), 8, 8, 5, 2.625),
    GALAXY(AgentMode.GALAXY, ScreenSize(360, 780), 8, 8, 5, 3.0),
    IPHONE(AgentMode.IPHONE, ScreenSize(393, 852), 6, null, 5, 3.0),
    IPAD(AgentMode.IPAD, ScreenSize(820, 1180), 8, null, 5, 2.0),
    WINDOWS(AgentMode.WIN, ScreenSize(1920, 1080), 8, 8, 0, 1.0),
    MAC(AgentMode.MAC, ScreenSize(1440, 900), 8, 8, 0, 2.0),
    LINUX(AgentMode.LINUX, ScreenSize(1366, 768), 4, 4, 0, 1.0);

    fun applyTo(profile: Profile): Profile {
        val next = profile.withAgent(agent)
        return next.copy(env = next.env.copy(size = size, device = next.env.device.copy(
            threads = threads, memory = ram, touch = points, ratio = ratio)))
    }

    fun matches(profile: Profile) = applyTo(profile) == profile
}

// Only settings that this page can measure belong here. Keep names, bookmarks and IDs private.
fun Profile.scriptOptions(): JSONObject = JSONObject(env.scriptSettings()).apply {
    if (mode == AgentMode.IPAD && env.platform == Platform.IOS) put("navigator", "iPad")
}

fun Profile.checkOptions(): String = scriptOptions().apply {
    // Only the local check receives this tag. The displayed markers are generated
    // independently by each storage API, never computed from the profile ID.
    val scope = "multishell-check-v1/$id/${env.channel.key}"
    put("storageScope", java.security.MessageDigest.getInstance("SHA-256")
        .digest(scope.toByteArray()).take(16).joinToString("") { "%02x".format(it) })
    if (mode == AgentMode.CUSTOM) put("agentExact", customAgent)
    else if (env.platform != Platform.DEVICE) put("agentPart", device)
}.toString().replace("<", "\\u003c").replace(">", "\\u003e").replace("*", "\\u002a")
