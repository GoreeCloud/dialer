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
                "Example", "Test", true, null, "/synthetic-user/family/", "Family", "Sam", listOf("Example Street"), "2000-01-02", listOf("https://example.invalid/"))), 12345L)
        val token = RadicaleVault.lease()
        val file = File(context.noBackupFilesDir,"radicale-v1.enc")
        try {
            assertTrue(vault.write(token,session))
            assertEquals(session,vault.read(token))
            val cipherText = file.readBytes()
            assertFalse(String(cipherText,Charsets.ISO_8859_1).contains(session.password))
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
    @Test fun interruptedLegacyWriteRestoresLastCommittedSnapshot() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val vault = RadicaleVault(context)
        val base = File(context.noBackupFilesDir, "radicale-v1.enc")
        val backup = File(base.path + ".bak")
        val pending = File(base.path + ".new")
        assertFalse("Refusing to modify existing saved contact data", vault.exists())
        assertFalse("Refusing to modify pending data", pending.exists())
        val session = RadicaleVault.Session("synthetic-user", "synthetic-test-secret", emptyList(), 12345L)
        try {
            val token = RadicaleVault.lease()
            assertTrue(vault.write(token, session))
            val committed = base.readBytes()
            assertTrue(base.renameTo(backup))
            assertFalse(base.exists())
            val restarted = RadicaleVault(context)
            assertTrue(restarted.exists())
            assertEquals(session, restarted.read(RadicaleVault.lease()))
            assertArrayEquals(committed, base.readBytes())
            assertFalse(backup.exists())
            // A partial replacement must not supersede the committed backup.
            assertTrue(base.renameTo(backup))
            base.writeBytes(byteArrayOf(1, 2, 3))
            assertEquals(session, restarted.read(RadicaleVault.lease()))
            assertArrayEquals(committed, base.readBytes())
            assertTrue(base.renameTo(backup))
            restarted.clear()
            assertFalse(restarted.exists())
            assertFalse(backup.exists())
            assertFalse(pending.exists())
        } finally { vault.clear() }
    }

    @Test fun uncommittedNewFileIsNotAnOfflineSession() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val vault = RadicaleVault(context)
        val pending = File(context.noBackupFilesDir, "radicale-v1.enc.new")
        assertFalse("Refusing to modify existing saved contact data", vault.exists())
        assertFalse("Refusing to modify pending data", pending.exists())
        try {
            pending.writeBytes(byteArrayOf(1, 2, 3))
            assertFalse(vault.exists())
            assertNull(vault.read(RadicaleVault.lease()))
        } finally { vault.clear(); pending.delete() }
    }
}
