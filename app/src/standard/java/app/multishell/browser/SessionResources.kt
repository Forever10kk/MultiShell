package app.multishell.browser

import android.content.Context
import android.system.Os
import java.io.File
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.json.JSONObject

/**
 * 0.3 and 0.4 packs have their own older UI and scripts. Supply only resources to
 * the profile process. The executable DEX and native code stay in the pinned pack.
 */
internal object SessionResources {
    fun prepare(context: Context, profile: Profile, module: File, target: File) {
        val env = profile.env
        check(env.validate() == null)
        val deferred = profile.javaScript && env.requiresScript &&
            (env.channel.family == Family.FIREFOX || env.channel.legacyChromium)
        val app = Words(context.getSharedPreferences("interface", Context.MODE_PRIVATE).getBoolean("en", false))
        val check = BrowserText.page(context.assets.open("check.html").bufferedReader().use { it.readText() },
            app.localized(env).tag)
            .replace("/*DEFER*/false", deferred.toString())
            .replace("/*EXPECTED*/{}", profile.checkOptions())
        val source = context.assets.open("environment.js").bufferedReader().use { it.readText() }
        val options = profile.scriptOptions()
        val apply = source + "(" + options + ");"
        val parent = requireNotNull(target.parentFile)
        check(parent.isDirectory || parent.mkdirs())
        val temp = File.createTempFile("resources-", ".tmp", parent)
        try {
            ZipOutputStream(temp.outputStream().buffered(128 * 1024)).use { out ->
                check(temp.setReadOnly())
                fun asset(name: String, value: String) {
                    out.putNextEntry(ZipEntry("assets/$name"))
                    out.write(value.toByteArray())
                    out.closeEntry()
                }
                asset("check.html", check)
                asset("environment.js", "(() => {\n$apply\n})")
                if (env.channel.family == Family.FIREFOX && profile.javaScript && env.requiresScript) {
                    // Gecko resolves resource://android against the archive passed as -greomni.
                    // Copy its own resource package without recompressing it. Do not include code libraries.
                    ZipFile(module).use { original ->
                        val omni = requireNotNull(original.getEntry("assets/omni.ja"))
                        require(omni.size in 1..80_000_000L)
                        out.putNextEntry(ZipEntry(omni.name).apply {
                            method = ZipEntry.STORED
                            size = omni.size
                            compressedSize = size
                            crc = omni.crc
                        })
                        original.getInputStream(omni).use { it.copyTo(out, 128 * 1024) }
                        out.closeEntry()
                        fun read(name: String) = original.getInputStream(original.getEntry("assets/compat/$name"))
                            .bufferedReader().use { it.readText() }
                        val manifest = JSONObject(read("manifest.json")).put("version", "0.6.0")
                        asset("compat/manifest.json", manifest.toString())
                        asset("compat/request.js", read("request.js"))
                        // Keep the signed extension's sender check. Only add numeric/boolean
                        // device options here. Location/language still come from its native session.
                        val patch = JSONObject().put("device", env.device.toJson())
                        if (profile.mode == AgentMode.IPAD) patch.put("navigator", "iPad")
                        if (needsTrigger(env)) patch.put("zone", "")
                        asset("compat/settings.js", """
                            document.addEventListener("multishell-compat", e => {
                                $source(Object.assign(JSON.parse(e.detail), $patch));
                                document.dispatchEvent(new Event("multishell-applied"));
                            }, {once:true});
                        """.trimIndent())
                    }
                }
            }
            Os.rename(temp.path, target.path)
        } finally {
            temp.delete()
        }
    }

    // Older adapters only start their document hook for settings they recognize.
    // A device-only profile supplies the current time zone in transit. The host
    // script removes that hint before applying the actual unmodified options.
    private fun needsTrigger(env: Environment) = env.requiresScript &&
        !env.copy(device = DeviceSettings()).requiresScript

    fun forChromium(profile: Profile): String {
        val env = profile.env
        require(env.channel.family == Family.CHROMIUM)
        val data = profile.toJson()
        if (needsTrigger(env)) {
            val zone = ZoneId.systemDefault().id.takeIf { it in Environment.zones } ?: "UTC"
            data.getJSONObject("environment").put("zone", zone)
        }
        // Installed 0.3/0.4 modules predate the phone catalog. They understand a
        // custom UA. Only the copy sent to the engine uses that transport format.
        if (profile.mode.brand != null) {
            val ua = profile.userAgent("Chrome/${env.channel.version}")
            check(AgentMode.validLegacy(ua))
            data.put("mode", AgentMode.CUSTOM.name).put("ua", ua)
        }
        return data.toString()
    }
}
