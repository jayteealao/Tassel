package xyz.graphitenerd.tassel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import xyz.graphitenerd.tassel.screens.share.findSharedLink

/** The link in what another app shared: the first web link, and nothing from plain prose. */
class SharedLinkTest {

    @Test
    fun a_link_alone_is_itself() {
        assertEquals("https://ardia.dev/", findSharedLink("https://ardia.dev/"))
    }

    @Test
    fun the_first_of_two_links_in_prose_wins() {
        assertEquals("https://a.dev/x", findSharedLink("Look: https://a.dev/x, and https://b.dev"))
    }

    @Test
    fun wrapping_punctuation_is_trimmed() {
        assertEquals("https://a.dev/x", findSharedLink("(https://a.dev/x)."))
    }

    @Test
    fun an_upper_case_scheme_is_a_link() {
        assertEquals("HTTPS://A.dev", findSharedLink("HTTPS://A.dev"))
    }

    @Test
    fun a_bare_domain_alone_gets_https() {
        assertEquals("https://ardia.dev", findSharedLink("ardia.dev"))
    }

    @Test
    fun prose_without_a_link_has_none() {
        assertNull(findSharedLink("check this out later"))
        assertNull(findSharedLink("e.g. later"))
        assertNull(findSharedLink(""))
        assertNull(findSharedLink(null))
    }

    @Test
    fun an_opened_link_wins_over_the_text() {
        assertEquals("https://v.dev/p", findSharedLink("see https://other.dev", "https://v.dev/p"))
    }

    @Test
    fun a_link_that_is_not_web_is_none() {
        assertNull(findSharedLink("ftp://x.y"))
    }
}
