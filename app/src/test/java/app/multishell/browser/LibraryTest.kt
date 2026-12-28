package app.multishell.browser

import org.junit.Assert.*
import org.junit.Test

class LibraryTest {
    @Test fun reopeningKeepsStorageAndOnlyOwnBookmarksCanReturn() {
        val saved = Profile(name = "A", env = Environment(channel = Channel.C154))
        val other = Profile(name = "B", env = saved.env)
        val library = Library(listOf(saved, other))
        val session = Session(saved.id, true)
        val active = session.open(saved)
        val again = Session(saved.id, false)
        val reopened = again.open(saved)
        val second = Session(other.id, true).open(other)
        assertEquals(saved.storageName, active.storageName)
        assertEquals(active.storageName, reopened.storageName)
        assertEquals(other.storageName, second.storageName)
        assertNotEquals(active.storageName, second.storageName)
        assertNotEquals(session.visit, again.visit)
        assertEquals(library, session.merge(library, second.toggleBookmark(Address.CHECK)))
        assertThrows(IllegalArgumentException::class.java) { session.open(other) }
        val updated = session.merge(library, active.copy(name = "Ignored").toggleBookmark(Address.CHECK))
        assertEquals(listOf(saved.toggleBookmark(Address.CHECK), other), updated.profiles)
        val reset = saved.copy(id = java.util.UUID.randomUUID().toString())
        assertNotEquals(saved.storageName, reset.storageName)
        assertEquals(Library(listOf(reset, other)), session.merge(Library(listOf(reset, other)), active))
    }

    @Test fun newProfilesUseDifferentModelsAndDoNotChangeAnExplicitCopy() {
        val first = Library.initial().newProfile(2).copy(name = "A")
        val saved = Library.initial().save(first)
        val second = saved.newProfile(3).copy(name = "B")
        assertNotNull(first.mode.modelCode)
        assertNotEquals(first.mode.modelCode, second.mode.modelCode)
        assertNotEquals(first.userAgent("Chrome/154"), second.userAgent("Chrome/154"))
        assertNull(saved.sameDeviceAs(first))
        assertNull(saved.sameDeviceAs(second))
        val copy = first.copy(id = second.id, name = "C")
        assertEquals(first, saved.sameDeviceAs(copy))
        assertNotEquals(first.storageName, copy.storageName)
    }

    @Test fun rejectsAmbiguousAddresses() {
        listOf("http://example.com", "file:///etc", "content://test", "javascript:alert(1)",
            "intent://host", "data:text/html,test", "https://name:pw@example.com",
            "https://example.com:70000", "https://bad_host", "https://[::1]evil",
            "https://x.org:abc", "https://example.org\\fake", "//example.org").forEach {
            assertNull(it, Address.resolve(it))
        }
    }

    @Test fun opensHttpsAndEncodesQueries() {
        assertEquals("https://example.org/a?b=1#c", Address.resolve("example.org/a?b=1#c"))
        assertEquals("https://[::1]:8181/a", Address.resolve("[::1]:8181/a"))
        assertEquals("https://xn--fsqu00a.xn--0zwm56d", Address.resolve("例子.测试"))
        assertEquals("https://www.bing.com/search?q=a+%26+b", Address.resolve("a & b"))
        assertNull(Address.resolve(""))
    }

    @Test fun savesProfilesWithoutSharingBookmarks() {
        val alice = Profile(name = "Alice", home = "https://example.org", javaScript = false,
            mode = AgentMode.CUSTOM, customAgent = "Test/2.0", thirdParty = true)
            .toggleBookmark(Address.CHECK)
        val bob = Profile(name = "Bob")
        val library = Library(listOf(alice, bob), alice.id)
        val restored = Library.decode(library.encode())
        assertEquals(library, restored)
        assertEquals(alice, restored.featured)
        assertTrue(bob.bookmarks.isEmpty())
        assertTrue(alice.toggleBookmark(Address.CHECK).bookmarks.isEmpty())
        assertEquals("Test/2.0", alice.userAgent("Sample"))
        assertNotEquals(alice.storageName, bob.storageName)
    }

    @Test fun validatesBeforeSaving() {
        val a = Profile(name = "Alice")
        val lib = Library(listOf(a))
        assertNull(lib.validate(a))
        assertNotNull(lib.validate(Profile(name = " alice ")))
        assertNotNull(lib.validate(a.copy(name = " ")))
        assertNotNull(lib.validate(a.copy(mode = AgentMode.CUSTOM, customAgent = "x\r\ny")))
        assertNotNull(lib.validate(a.copy(home = "file:///tmp")))
    }

    @Test fun deletionAndRecreationDoNotReuseTheStorageId() {
        val original = Profile(name = "First")
        val before = Library(listOf(original), original.id)
        val renamed = before.save(original.copy(name = "Later"))
        assertEquals(original.storageName, renamed.featured!!.storageName)
        val empty = Library.decode(renamed.remove(original.id).encode())
        assertNull(empty.featured)
        val recreated = empty.save(Profile(name = "First"))
        assertNotEquals(original.storageName, recreated.featured!!.storageName)
    }

    @Test fun desktopUsesInstalledChromiumVersion() {
        val original = "Android Chrome/130.0.0.0 Mobile"
        val p = Profile(name = "Test")
        assertEquals(original, p.userAgent(original))
        val desktop = p.copy(mode = AgentMode.DESKTOP).userAgent(original)
        assertTrue("Chrome/130.0.0.0" in desktop)
        assertFalse("Mobile" in desktop)
    }
}
