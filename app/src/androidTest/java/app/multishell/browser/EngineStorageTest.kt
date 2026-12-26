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
    fun abandonedVisitsAreRemovedWithoutTouchingCurrentVisitOrEngine() = fixture { ctx, root ->
        val old = "shell_${UUID.randomUUID()}"
        val active = UUID.randomUUID().toString()
        val current = "shell_$active"
        val archive = File(root, "c15498/engine.apk")
        archive.parentFile!!.mkdirs()
        archive.writeText("signed fixture")
        val pointer = File(root, "active").apply { writeText("c15498\n$current") }
        fun mark(storage: String) = File(root, "data/$storage/c15498/files").apply { mkdirs() }
            .resolve("Cookies").apply { writeText("session") }
        val ended = mark(old)
        val running = mark(current)
        val skipped = mark("unknown")
        assertEquals(listOf(old), EngineStorage.abandoned(ctx, active))
        EngineStorage.clear(ctx, old)
        EngineStorage.cleanUp(ctx)
        assertFalse(ended.exists())
        assertTrue(running.isFile && pointer.isFile)
        assertEquals(listOf(current), EngineStorage.abandoned(ctx, null))
        EngineStorage.clear(ctx, current)
        EngineStorage.cleanUp(ctx)
        assertFalse(running.exists() || pointer.exists())
        assertTrue(skipped.isFile && archive.isFile)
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
