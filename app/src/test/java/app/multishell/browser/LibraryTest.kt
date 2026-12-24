package app.multishell.browser

import org.junit.Assert.*
import org.junit.Test

class LibraryTest {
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
