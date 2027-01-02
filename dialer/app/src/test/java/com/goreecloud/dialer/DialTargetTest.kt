package com.goreecloud.dialer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DialTargetTest {
    private val nora = "+1 (312) 555-0142"
    private fun means(typed: String, emergency: Boolean = false) = DialTarget.means(typed, nora, emergency)

    @Test fun aPartOfANumberOrNameMeansTheOnlyPersonWhoFits() {
        for (typed in listOf("667", "3125", "312 555 01", "312-555-014", "3125550142", "+13125550142", "5550142")) assertTrue(typed, means(typed))
    }
    @Test fun whateverCouldBeANumberOfItsOwnIsCalledAsTyped() {
        // Short, a service, a code, a complete local number, or a complete number that differs.
        for (typed in listOf("", "6", "66", "911", "411", "988", "999", "112", "*67312", "#31#", "3125550", "3125550199", "+13125550199")) assertFalse(typed, means(typed))
    }
    @Test fun anEmergencyNumberIsNeverReplaced() = assertFalse(means("3125", emergency = true))
    @Test fun aServiceIsNotOfferedForAShortNumber() = assertFalse(DialTarget.means("6671", "66712", false))
}
