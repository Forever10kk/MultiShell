package app.multishell.browser

import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import app.multishell.host.EngineSession
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID

class EngineStorageTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun fixture(test: (ContextWrapper, File) -> Unit) {
        val temp = File(context.cacheDir, "test-${UUID.randomUUID()}").apply { check(mkdir()) }
        val wrapper = object : ContextWrapper(context) {
            override fun getNoBackupFilesDir() = temp
            override fun getCacheDir() = temp
        }
        try {
            test(wrapper, File(temp, "engines").apply { check(mkdir()) })
        } finally {
            temp.deleteRecursively()
        }
    }

    @Test
    fun catalogCoversEveryVersionAndAbi() {
        val lines = context.assets.open("engine-sha256.txt").bufferedReader().use { it.readLines() }
        val expected = Channel.entries.filter { it != Channel.SYSTEM }.flatMap { channel ->
            listOf("arm64-v8a", "x86_64").map { "${channel.fileId}-$it.zip" }
        }
        assertEquals(expected.sorted(), lines.map { it.substringAfter("  ") }.sorted())
        assertTrue(lines.all { it.substringBefore("  ").matches(Regex("[a-f0-9]{64}")) })
        assertEquals(lines.size, lines.map { it.take(64) }.toSet().size)
    }

    @Test
    fun rejectsInvalidLaunchAndIncompleteDownload() = fixture { ctx, root ->
        val active = File(root, "active")
        val storage = "shell_${UUID.randomUUID()}"
        assertTrue(EngineSession.validProfile(storage))
        assertFalse(EngineSession.validProfile("$storage/.."))
        val key = Channel.GECKO.key
        val dir = File(root, key).apply { mkdir() }
        active.writeText("$key\n$storage")
        assertNull(EngineSession.active(root))
        File(dir, "ready").writeText("0".repeat(64))
        for (invalid in listOf("../$key\n$storage", "$key\n..", "$key\n$storage\nextra")) {
            active.writeText(invalid)
            assertNull(EngineSession.active(root))
        }
        File(dir, "engine.apk").apply { writeText("invalid"); setReadOnly() }
        File(dir, "lib").mkdir()
        File(dir, "lib/libxul.so").apply { writeText("invalid"); setReadOnly() }
        assertFalse(EngineStorage(ctx, Channel.GECKO).ready())
    }

    @Test
    fun startupPreservesSavedProfilesAndOnlyRemovesRetiredStorage() = fixture { ctx, root ->
        val old = "shell_${UUID.randomUUID()}"
        val current = "shell_${UUID.randomUUID()}"
        val other = "shell_${UUID.randomUUID()}"
        val archive = File(root, "c15498/engine.apk")
        archive.parentFile!!.mkdirs()
        archive.writeText("signed fixture")
        val pointer = File(root, "active").apply { writeText("c15498\n$current") }
        fun mark(storage: String) = File(root, "data/$storage/c15498/files").apply { mkdirs() }
            .resolve("Cookies").apply { writeText("session") }
        val ended = mark(old)
        val running = mark(current)
        val saved = mark(other)
        val skipped = mark("unknown")
        assertEquals(listOf(old), EngineStorage.orphaned(ctx, setOf(current, other)))
        EngineStorage.orphaned(ctx, setOf(current, other)).forEach { EngineStorage.clear(ctx, it) }
        EngineStorage.cleanUp(ctx)
        assertFalse(ended.exists())
        assertTrue(running.isFile && saved.isFile && pointer.isFile)
        assertTrue(EngineStorage.orphaned(ctx, setOf(current, other)).isEmpty())
        EngineStorage.clear(ctx, current)
        EngineStorage.cleanUp(ctx)
        assertFalse(running.exists() || pointer.exists())
        assertTrue(saved.isFile && skipped.isFile && archive.isFile)
    }

    @Test
    fun reopeningRearmsRuntimeWithoutRemovingProfileData() = fixture { ctx, root ->
        val channel = Channel.C154
        val profile = Profile(name = "Persistent", env = Environment(channel = channel))
        val dir = File(root, channel.key).apply { mkdir() }
        val pin = context.assets.open("engine-sha256.txt").bufferedReader().useLines { lines ->
            lines.first { it.endsWith("  " + EnginePackage(channel).resource) }.take(64)
        }
        File(dir, "ready").writeText(pin)
        File(dir, "engine.apk").apply { writeText("fixture"); setReadOnly() }
        File(dir, "lib/${channel.nativeLibrary}").apply {
            parentFile!!.mkdirs()
            writeText("fixture")
            setReadOnly()
        }
        val storage = EngineStorage(ctx, channel)
        val first = storage.intent(ctx, profile)
        val data = File(root, "data/${profile.storageName}")
        val cookies = File(data, "${channel.key}/files/Cookies").apply {
            parentFile!!.mkdirs()
            writeText("saved login")
        }
        val opened = File(data, "opened").apply { writeText("") }
        val next = storage.intent(ctx, profile)
        assertEquals(profile.storageName, first.getStringExtra("storage"))
        assertEquals(first.getStringExtra("storage"), next.getStringExtra("storage"))
        assertEquals(dir, EngineSession.active(root))
        assertFalse(opened.exists())
        assertEquals("saved login", cookies.readText())
        assertTrue(File(data, "${channel.key}/profile.zip").isFile)
    }

    @Test
    fun removingVersionPreservesProfilesAndResetOnlyClearsItsOwner() = fixture { ctx, root ->
        val a = "shell_${UUID.randomUUID()}"
        val b = "shell_${UUID.randomUUID()}"
        val version = Channel.C152
        File(root, version.key).apply { mkdir() }.resolve("engine.apk").writeText("fixture")
        val owners = File(root, "owners").apply { mkdir() }
        owners.resolve(version.key).writeText(a)
        owners.resolve(Channel.C154.key).writeText(b)
        fun mark(id: String) = root.resolve("data/$id/${version.key}").apply { mkdirs() }
            .resolve("marker").apply { writeText(id) }
        val first = mark(a)
        val second = mark(b)
        assertTrue(EngineStorage(ctx, version).remove())
        assertFalse(File(root, version.key).exists())
        assertEquals(a, first.readText())
        assertEquals(a, owners.resolve(version.key).readText())
        EngineStorage.clear(ctx, a)
        EngineStorage.cleanUp(ctx)
        assertFalse(first.exists())
        assertFalse(owners.resolve(version.key).exists())
        assertEquals(b, second.readText())
        assertEquals(b, owners.resolve(Channel.C154.key).readText())
        assertFalse(root.listFiles()!!.any { it.name.startsWith(".remove-") })
    }
}
