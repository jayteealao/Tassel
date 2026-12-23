package xyz.graphitenerd.tassel

import org.junit.Assert.assertEquals
import org.junit.Test
import xyz.graphitenerd.tassel.screens.create.LinkCheck
import xyz.graphitenerd.tassel.screens.create.checkLink

/** What the Link field accepts as a web link. */
class LinkCheckTest {

    @Test
    fun blankTextIsEmpty() {
        assertEquals(LinkCheck.Empty, checkLink(""))
        assertEquals(LinkCheck.Empty, checkLink("   "))
    }

    @Test
    fun aWebLinkIsValidAsTyped() {
        assertEquals(LinkCheck.Valid("https://ardia.dev/"), checkLink("https://ardia.dev/"))
        assertEquals(LinkCheck.Valid("http://example.com/a?b=c"), checkLink(" http://example.com/a?b=c "))
    }

    @Test
    fun aLinkWithoutASchemeGetsHttps() {
        assertEquals(LinkCheck.Valid("https://ardia.dev"), checkLink("ardia.dev"))
    }

    @Test
    fun textThatIsNotAWebLinkIsInvalid() {
        listOf("ardia dev", "ftp://x.y", "https://", "localhost", "http://.com").forEach {
            assertEquals(it, LinkCheck.Invalid, checkLink(it))
        }
    }
}
