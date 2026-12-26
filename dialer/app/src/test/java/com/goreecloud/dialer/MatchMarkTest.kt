package com.goreecloud.dialer

import org.junit.Assert.*
import org.junit.Test

class MatchMarkTest {
    @Test fun marksTheLettersThatWereTyped() {
        assertEquals(0..2, MatchMark.name("667", "Nora Field"))
        assertEquals(0..2, MatchMark.name("667", "Moss Hardware"))
        assertEquals(5..7, MatchMark.name("343", "Nora Field"))
    }
    @Test fun prefersTheStartOfAWord() {
        // "Anna Nash": 62 fits inside Anna and at the start of Nash.
        assertEquals(5..6, MatchMark.name("62", "Anna Nash"))
    }
    @Test fun goesAcrossSpacesAndAccents() {
        assertEquals(0..5, MatchMark.name("56737", "José Reyes"))
    }
    @Test fun marksDigitsInAWrittenNumber() {
        assertEquals(1..3, MatchMark.number("667", "(667) 555-0175"))
        assertEquals(6..10, MatchMark.number("5550", "(312) 555-0142"))
    }
    @Test fun nothingFits() {
        assertNull(MatchMark.name("999", "Nora"))
        assertNull(MatchMark.name("66725", "Nor"))
        assertNull(MatchMark.number("9", "123"))
        assertNull(MatchMark.name("", "Nora"))
        assertNull(MatchMark.number("+*#", "123"))
    }
    @Test fun everyMatchTheKeypadFindsCanBeShown() {
        for (name in listOf("Nora Field", "José Núñez", "O'Neil", "Harbor Clinic 24"))
            for (typed in listOf("667", "63", "56", "24", "42"))
                if (PhoneMatcher.t9(name).contains(typed)) assertNotNull("$typed in $name", MatchMark.name(typed, name))
    }
}
