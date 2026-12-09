package com.goreecloud.dialer

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Synthetic only. Refuse to touch an existing saved directory. */
@RunWith(AndroidJUnit4::class)
class RadicaleVaultTest {
    @Test fun encryptedRoundTripTamperAndDisconnect() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val vault = RadicaleVault(context)
        assertFalse("Refusing to modify existing saved contact data", vault.exists())
        val session = RadicaleVault.Session("synthetic-user","synthetic-test-secret",
            listOf(RadicaleCard("Synthetic Person",listOf("+12025550100"),listOf("test@example.invalid"),
                "Example", "Test", true, null, "/synthetic-user/family/", "Family", "Sam", listOf("Example Street"), "2000-01-02", listOf("https://example.invalid/"))), 12345L, origin = "https://directory.example")
        val token = RadicaleVault.lease()
        val file = File(context.noBackupFilesDir,"radicale-v1.enc")
        try {
            assertTrue(vault.write(token,session))
            assertEquals(session,vault.read(token))
            val cipherText = file.readBytes()
            assertEquals(2.toByte(),cipherText[0])
            assertFalse(String(cipherText,Charsets.ISO_8859_1).contains(session.password))
            assertFalse(String(cipherText,Charsets.ISO_8859_1).contains(session.origin!!))
            assertTrue(runCatching { vault.write(token,session.copy(origin=null)) }.isFailure)
            assertEquals(session,vault.read(token))
            assertFalse(String(cipherText,Charsets.ISO_8859_1).contains("Synthetic Person"))
            val next = RadicaleVault.lease()
            assertFalse(vault.write(token,session))
            assertEquals(session,vault.read(next))
            cipherText[cipherText.lastIndex] = (cipherText.last().toInt() xor 1).toByte()
            file.writeBytes(cipherText)
            assertTrue(runCatching { vault.read(next) }.isFailure)
            vault.clear()
            assertFalse(vault.exists())
            assertFalse(vault.write(next,session))
            assertNull(vault.read(RadicaleVault.lease()))
        } finally { vault.clear() }
    }
}
