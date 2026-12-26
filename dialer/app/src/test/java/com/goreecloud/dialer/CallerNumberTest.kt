package com.goreecloud.dialer

import org.junit.Assert.*
import org.junit.Test

class CallerNumberTest {
    private val us: (String, String) -> String? = { number, region ->
        val digits = number.removePrefix("+")
        when {
            region != "US" -> null
            number.startsWith("+") -> number
            digits.length == 10 -> "+1$digits"
            digits.length == 11 && digits.startsWith("1") -> "+$digits"
            else -> null
        }
    }

    @Test fun theSameNumberMatchesHoweverItIsWritten() {
        val key = CallerNumber.key("+13125550142", "us", us)
        assertEquals("+13125550142", key)
        for (written in listOf("(312) 555-0142", "312.555.0142", "1 312 555 0142", "+1 (312) 555-0142"))
            assertEquals(key, CallerNumber.key(written, "us", us))
    }
    @Test fun differentNumbersStayDifferent() {
        assertNotEquals(CallerNumber.key("(312) 555-0142", "us", us), CallerNumber.key("(312) 555-0143", "us", us))
        // The last seven digits alone never match another area.
        assertNotEquals(CallerNumber.key("(312) 555-0142", "us", us), CallerNumber.key("(773) 555-0142", "us", us))
        assertNotEquals(CallerNumber.key("555-0142", "us", us), CallerNumber.key("(312) 555-0142", "us", us))
    }
    @Test fun withoutACountryOnlyEqualDigitsMatch() {
        assertEquals("3125550142", CallerNumber.key("(312) 555-0142", null, us))
        assertEquals("3125550142", CallerNumber.key("(312) 555-0142", "", us))
        assertNotEquals(CallerNumber.key("+13125550142", null, us), CallerNumber.key("3125550142", null, us))
    }
    @Test fun shortCodesAndServiceStringsHaveNoKey() {
        for (value in listOf("911", "*#06#", "", "CALL911")) assertNull(CallerNumber.key(value, "us", us))
        assertNull(CallerNumber.key("911", "us") { _, _ -> "+1911" })
    }
}
