package app.multishell.browser

import android.content.Context
import android.content.Intent
import android.util.AtomicFile
import app.multishell.host.EngineSession
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipFile

internal class EngineStorage(context: Context, val channel: Channel) {
    private val root = File(context.noBackupFilesDir, "engines")
    private val dir = File(root, channel.key)
    private val marker = File(dir, "ready")
    private val apk = File(dir, "engine.apk")

    private val library = File(dir, "lib/${channel.nativeLibrary}")
    private val expected = if (channel == Channel.SYSTEM) null else pins(context)[EnginePackage(channel).resource]

    fun ready(): Boolean = expected != null && apk.isFile && !apk.canWrite() &&
        library.isFile && !library.canWrite() && marker.length() == 64L &&
        runCatching { marker.readText() == expected }.getOrDefault(false)

    // Keep the complete, signed archive. Only the platform's native libraries need extraction.
    suspend fun stage(pack: EnginePackage, archive: File) {
        require(pack.channel == channel)
        val abi = requireNotNull(pack.abi)
        val digest = MessageDigest.getInstance("SHA-256")
        archive.inputStream().buffered().use { input ->
            val bytes = ByteArray(256 * 1024)
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = input.read(bytes)
                if (n < 0) break
                digest.update(bytes, 0, n)
            }
        }
        val hex = digest.digest().joinToString("") { "%02x".format(it) }
        check(hex == expected)
        val temp = File(root, ".stage-${UUID.randomUUID()}")
        try {
            check(temp.mkdirs())
            check(archive.renameTo(File(temp, "engine.apk")))
            val libs = File(temp, "lib")
            check(libs.mkdir())
            ZipFile(File(temp, "engine.apk")).use { zip ->
                var total = 0L
                val prefix = "lib/$abi/"
                for (entry in zip.entries().asSequence().filter { it.name.startsWith(prefix) && it.name.endsWith(".so") }) {
                    currentCoroutineContext().ensureActive()
                    val name = entry.name.removePrefix(prefix)
                    require(name.matches(Regex("lib[a-zA-Z0-9._+-]+[.]so")))
                    require(entry.size in 1..400_000_000L)
                    total += entry.size
                    require(total < 600_000_000L)
                    val target = File(libs, name)
                    check(target.createNewFile())
                    target.outputStream().use { out ->
                        check(target.setReadOnly())
                        zip.getInputStream(entry).use { check(it.copyTo(out, 256 * 1024) == entry.size) }
                    }
                }
            }
            check(File(libs, channel.nativeLibrary).isFile)
            currentCoroutineContext().ensureActive()
            File(temp, "ready").writeText(hex)
            if (dir.exists()) {
                if (ready()) return
                check(remove())
            }
            check(temp.renameTo(dir))
        } finally { temp.deleteRecursively() }
    }

    fun remove(): Boolean {
        if (!dir.exists()) return true
        val trash = File(root, ".remove-${UUID.randomUUID()}")
        if (!dir.renameTo(trash)) return false
        File(root, "data").listFiles()?.filter { EngineSession.validProfile(it.name) }?.forEach {
            File(it, "${channel.key}/profile.zip").delete()
        }
        return trash.deleteRecursively()
    }

    fun intent(context: Context, profile: Profile): Intent {
        check(ready())
        val storage = profile.storageName
        require(EngineSession.validProfile(storage) && profile.env.channel == channel)
        SessionResources.prepare(context, profile, apk, File(root, "data/$storage/${channel.key}/profile.zip"))
        synchronized(EngineStorage::class.java) {
            // Permit one new runtime for an explicit launch, including after a crash.
            // Keep all browser data; the factory still rejects unsolicited activity restoration.
            val opened = File(root, "data/$storage/opened")
            check(!opened.exists() || opened.delete())
            val marker = AtomicFile(File(root, "active"))
            val out = marker.startWrite()
            try {
                out.write((channel.key + "\n" + storage).toByteArray())
                marker.finishWrite(out)
            } catch (e: Exception) {
                marker.failWrite(out)
                throw e
            }
        }
        return Intent().setClassName(context.packageName, EngineSession.ACTIVITY)
            .putExtra("engineKey", channel.key)
            .putExtra("storage", storage)
    }

    companion object {
        @Volatile private var catalog: Map<String, String>? = null

        private fun pins(context: Context): Map<String, String> = catalog ?: synchronized(this) {
            catalog ?: context.assets.open("engine-sha256.txt").bufferedReader().useLines { lines ->
                lines.associate { it.substringAfter("  ") to it.substringBefore("  ") }
            }.also { catalog = it }
        }

        fun orphaned(context: Context, keep: Set<String>): List<String> =
            File(context.noBackupFilesDir, "engines/data").list().orEmpty().filter {
                EngineSession.validProfile(it) && it !in keep
            }

        // Site data is separate from engine packages. Clearing a profile never
        // delegates to a legacy APK's whole-application reset.
        fun clear(context: Context, storage: String) {
            require(EngineSession.validProfile(storage))
            val root = File(context.noBackupFilesDir, "engines")
            synchronized(EngineStorage::class.java) {
                val marker = File(root, "active")
                if (marker.isFile && marker.readLines().getOrNull(1) == storage) AtomicFile(marker).delete()
            }
            val directory = File(root, "data/$storage")
            if (directory.exists()) {
                val trash = File(root, ".remove-${UUID.randomUUID()}")
                check(directory.renameTo(trash))
            }
            for (channel in Channel.entries.filter { it.legacyChromium }) {
                context.deleteSharedPreferences("legacy-store_${channel.key}_$storage")
            }
            // Remove stale 0.5–0.8 bindings only for the environment being cleared.
            File(root, "owners").listFiles()?.filter { it.isFile && it.readText() == storage }?.forEach {
                check(it.delete())
            }
        }
        fun cleanUp(context: Context) {
            val root = File(context.noBackupFilesDir, "engines")
            val stale = System.currentTimeMillis() - 86_400_000L
            context.cacheDir.listFiles()?.filter {
                it.name.startsWith("engine-") && it.name.endsWith(".part.apk") && it.lastModified() < stale
            }?.forEach { it.delete() }
            root.listFiles()?.filter {
                it.name.startsWith(".remove-") || (it.name.startsWith(".stage-") && it.lastModified() < stale)
            }?.forEach { trash ->
                // Never follow symlinks created by an engine.
                runCatching {
                    java.nio.file.Files.walk(trash.toPath()).use { paths ->
                        paths.sorted(Comparator.reverseOrder()).forEach { java.nio.file.Files.deleteIfExists(it) }
                    }
                }
            }
        }
    }
}
