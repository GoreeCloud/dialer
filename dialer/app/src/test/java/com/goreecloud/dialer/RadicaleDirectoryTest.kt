package com.goreecloud.dialer

import org.junit.Assert.*
import org.junit.Test

class RadicaleDirectoryTest {
    @Test fun scopeAndAuthorityAreStrict() {
        val origin = RadicaleOrigin.parse("https://one.example/")
        assertEquals("https://one.example", origin)
        assertEquals("/sample/book/a.vcf", RadicaleOrigin.path(origin, "sample", "/sample/book/a.vcf"))
        assertEquals("/sample/book/", RadicaleOrigin.path(origin, "sample", "https://one.example/sample/book/"))
        for (href in listOf("http://one.example/sample/book/", "https://two.example/sample/book/",
            "//two.example/sample/book/", "/other/book/", "/sample/../other/", "/sample/%2e%2e/book/",
            "/sample/book/?secret=1", "/sample/book/#a", "https://one.example:8443/sample/book/")) {
            assertTrue(href, runCatching { RadicaleOrigin.path(origin, "sample", href) }.isFailure)
        }
        assertFalse(RadicaleDirectory.validUser(".."))
    }
    @Test fun parserHandlesFoldedVcardsAndReadOnlyProfileFields() {
        val card = requireNotNull(RadicaleCards.parse("BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Test Person\r\nTEL;TYPE=CELL:+1 (202) 555-0132\r\nTEL:tel:+12025550133\r\nEMAIL:test@example.invalid\r\nORG:Example\r\nTITLE:Engineer\r\nX-GOREECLOUD-FAVORITE:TRUE\r\nPHOTO;ENCODING=b;TYPE=JPEG:/9j/\r\n AA==\r\nEND:VCARD"))
        assertEquals("Test Person", card.name)
        assertEquals(listOf("+12025550132", "+12025550133"), card.phones)
        assertEquals(listOf("test@example.invalid"), card.emails)
        assertEquals("Example", card.organization)
        assertEquals("Engineer", card.title)
        assertTrue(card.favorite)
        assertEquals("image/jpeg", card.photo?.mime)
    }
    @Test fun excludedCardsAndExternalPhotosNeverBecomeCallers() {
        for (line in listOf("KIND:group", "X-GOREECLOUD-TRASHED:TRUE", "X-GOREECLOUD-ARCHIVED:TRUE")) {
            assertNull(RadicaleCards.parse("BEGIN:VCARD\nFN:Hidden\n$line\nEND:VCARD"))
        }
        val card = requireNotNull(RadicaleCards.parse("BEGIN:VCARD\nFN:Test\nTEL:911\nPHOTO:https://example.invalid/track\nEND:VCARD"))
        assertTrue(card.phones.isEmpty())
        assertNull(card.photo)
        assertNull(RadicaleCards.parse("BEGIN:VCARD\nFN:Test\nPHOTO;ENCODING=b;TYPE=JPEG:AAAA\nEND:VCARD")?.photo)
    }
    @Test fun davXmlRejectsEntitiesAndInvalidRoot() {
        assertEquals("multistatus", RadicaleDirectory.parseXml("<d:multistatus xmlns:d=\"DAV:\"/>".toByteArray()).localName)
        assertTrue(runCatching { RadicaleDirectory.parseXml("<!DOCTYPE x [<!ENTITY e SYSTEM 'file:///etc/passwd'>]><x>&e;</x>".toByteArray()) }.isFailure)
        assertTrue(runCatching { RadicaleDirectory.parseXml("<x/>".toByteArray()) }.isFailure)
    }
}
