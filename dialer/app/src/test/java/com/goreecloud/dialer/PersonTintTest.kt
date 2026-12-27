package com.goreecloud.dialer

import org.junit.Assert.*
import org.junit.Test

class PersonTintTest {
    /** Fixed on purpose: Contacts must give the same person the same color. */
    @Test fun aNameAlwaysHasTheSameColor() {
        assertEquals(PersonTint.Rose, PersonTint.of("Nora Field"))
        assertEquals(PersonTint.Rose, PersonTint.of("Grandma June"))
        assertEquals(PersonTint.Plum, PersonTint.of("Theo Brandt"))
        assertEquals(PersonTint.Coral, PersonTint.of("Mateo Ruiz"))
        assertEquals(PersonTint.Amber, PersonTint.of("José Núñez"))
    }
    @Test fun caseAndSpacingDoNotChangeIt() {
        assertEquals(PersonTint.of("Nora Field"), PersonTint.of("  nora   FIELD "))
    }
    @Test fun nobodyIsGray() {
        assertEquals(PersonTint.Unknown, PersonTint.of(null))
        assertEquals(PersonTint.Unknown, PersonTint.of("  "))
    }
    @Test fun textKeepsAtLeastFourAndAHalfToOneOnEveryColor() {
        fun light(value: Long): Double {
            fun part(shift: Int): Double {
                val c = (value shr shift and 0xFF) / 255.0
                return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
            }
            return 0.2126 * part(16) + 0.7152 * part(8) + 0.0722 * part(0)
        }
        fun contrast(a: Long, b: Long): Double {
            val x = light(a); val y = light(b)
            return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
        }
        PersonTint.entries.forEach { tint ->
            assertTrue(tint.name, contrast(tint.light, 0xFF3A3A3A) >= 4.5)
            assertTrue(tint.name, contrast(tint.light, tint.ink) >= 7.0)
            assertTrue(tint.name, contrast(tint.dark, 0xFFF4F4F4) >= 4.5)
        }
    }
}
