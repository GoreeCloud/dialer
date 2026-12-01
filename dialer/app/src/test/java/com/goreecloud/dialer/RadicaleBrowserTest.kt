package com.goreecloud.dialer

import org.junit.Assert.*
import org.junit.Test

class RadicaleBrowserTest {
    private val card = requireNotNull(RadicaleCards.parse(
        "BEGIN:VCARD\nFN:Example Person\nNICKNAME:Sam\nADR:;;123 Example St;Example City;AL;00000;US\nBDAY:2000-01-02\nURL:https://example.invalid/\nTEL:+12025550100\nTEL:+12025550101\nEND:VCARD"
    )).copy(bookId = "/synthetic/family/", bookName = "Family")

    @Test fun expandedFieldsAndSearch() {
        assertEquals("Sam", card.nickname)
        assertTrue(card.addresses.single().contains("123 Example St"))
        assertEquals("2000-01-02", card.birthday)
        assertEquals(listOf("https://example.invalid/"), card.websites)
        assertEquals(2, card.phones.size)
        assertTrue(RadicaleBrowser.matches(card, "sam"))
        assertTrue(RadicaleBrowser.matches(card, "family"))
        assertFalse(RadicaleBrowser.matches(card, "unmatched"))
    }
    @Test fun exactDuplicateOnly() {
        val x = card.copy(photo = EmbeddedContactPhoto("image/png", byteArrayOf(1, 2, 3)))
        val same = x.copy(photo = EmbeddedContactPhoto("image/png", byteArrayOf(1, 2, 3)))
        assertEquals(1, RadicaleBrowser.unique(listOf(x, same)).size)
        assertEquals(3, RadicaleBrowser.unique(listOf(x, x.copy(bookId = "/synthetic/work/"), x.copy(title = "Other"))).size)
        assertEquals(2, RadicaleBrowser.unique(listOf(x, x.copy(photo = EmbeddedContactPhoto("image/png", byteArrayOf(4))))).size)
    }
    @Test fun sourceFilter() {
        assertTrue(RadicaleBrowser.visible(null, card))
        assertTrue(RadicaleBrowser.visible(null, null))
        assertTrue(RadicaleBrowser.visible("", null))
        assertFalse(RadicaleBrowser.visible("", card))
        assertTrue(RadicaleBrowser.visible(card.bookId, card))
        assertFalse(RadicaleBrowser.visible(card.bookId, null))
        assertFalse(RadicaleBrowser.visible("/synthetic/work/", card))
    }
}
