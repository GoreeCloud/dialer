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
    @Test fun interruptedLegacyWriteRestoresLastCommittedSnapshot() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val vault = RadicaleVault(context)
        val base = File(context.noBackupFilesDir, "radicale-v1.enc")
        val backup = File(base.path + ".bak")
        val pending = File(base.path + ".new")
        assertFalse("Refusing to modify existing saved contact data", vault.exists())
        assertFalse("Refusing to modify pending data", pending.exists())
        val session = RadicaleVault.Session("synthetic-user", "synthetic-test-secret", emptyList(), 12345L, origin = "https://directory.example")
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

    @Test fun legacyCiphertextRemainsOfflineAndUnchanged() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val vault = RadicaleVault(context)
        assertFalse("Refusing to modify existing saved contact data", vault.exists())
        val token = RadicaleVault.lease()
        val file = File(context.noBackupFilesDir,"radicale-v1.enc")
        try {
            // Establish a disposable Android Keystore key using the normal writer.
            val initial = RadicaleVault.Session("fixture","synthetic-only",emptyList(),1L,origin="https://one.example")
            assertTrue(vault.write(token,initial))
            val key = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                .getKey("goreecloud.dialer.radicale.v1",null)
            val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(javax.crypto.Cipher.ENCRYPT_MODE,key)
            val legacy = """{"user":"fixture","password":"synthetic-legacy-only","saved":2,"cards":[{"name":"Offline fixture","phones":[],"emails":[],"org":"","title":"","favorite":false}]}"""
            val bytes = byteArrayOf(1) + cipher.iv + cipher.doFinal(legacy.toByteArray(Charsets.UTF_8))
            file.writeBytes(bytes)
            val restored = requireNotNull(vault.read(token))
            assertNull(restored.origin)
            assertEquals("",restored.password)
            assertEquals("Offline fixture",restored.cards.single().name)
            assertArrayEquals(bytes,file.readBytes())
            assertTrue(runCatching { vault.write(token,restored) }.isFailure)
            assertArrayEquals(bytes,file.readBytes())
            assertTrue(runCatching { vault.replaceLegacy(token,initial.copy(origin=null)) }.isFailure)
            assertArrayEquals(bytes,file.readBytes())
            val freshToken = RadicaleVault.lease()
            assertFalse(vault.replaceLegacy(token,initial))
            assertArrayEquals(bytes,file.readBytes())
            val replacement = initial.copy(origin="https://two.example:8443",user="new-user")
            assertTrue(vault.replaceLegacy(freshToken,replacement))
            assertEquals(replacement,vault.read(freshToken))
            val committed = file.readBytes()
            assertFalse(vault.replaceLegacy(freshToken,initial))
            assertArrayEquals(committed,file.readBytes())
            // A version-2 ciphertext cannot be downgraded by changing its clear header.
            val modified = file.readBytes()
            modified[0] = 1
            file.writeBytes(modified)
            assertTrue(runCatching { vault.read(freshToken) }.isFailure)
            RadicaleVault.invalidate(freshToken)
            assertFalse(vault.write(freshToken,replacement))
        } finally { vault.clear() }
    }
}
