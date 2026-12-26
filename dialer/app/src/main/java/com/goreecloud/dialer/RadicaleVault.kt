package com.goreecloud.dialer

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.util.Base64

/** Explicit opt-in encrypted snapshot. No backup, plaintext fallback or network access. */
internal class RadicaleVault(context: Context) {
    data class Session(val user: String, val password: String, val cards: List<RadicaleCard>, val savedAt: Long,
        val selectedBooks: Set<String>? = null, val books: List<RadicaleBook> = emptyList(),
        val origin: String? = null)
    private val base = File(context.noBackupFilesDir, "radicale-v1.enc")
    private val file = AtomicFile(base)
    // Android's legacy AtomicFile protocol moves the last committed value to
    // .bak before writing. openRead() restores it, including on newer Android.
    // Never regard an uncommitted .new file as a saved session.
    private val backup = File(base.path + ".bak")
    private fun hasCommittedSnapshot(): Boolean = base.exists() || backup.exists()
    companion object {
        private const val ALIAS = "goreecloud.dialer.radicale.v1"
        private const val LIMIT = 36 * 1024 * 1024
        private val lock = Any()
        private var epoch = 0L
        fun lease(): Long = synchronized(lock) { ++epoch }
        fun invalidate(token: Long) = synchronized(lock) { if (token == epoch) ++epoch }
    }
    private fun keys() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private fun key(create: Boolean): SecretKey {
        val existing = keys().getKey(ALIAS, null) as? SecretKey
        if (existing != null) return existing
        check(create) { "Missing encryption key" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).setRandomizedEncryptionRequired(true).build())
        }.generateKey()
    }
    fun exists(): Boolean = synchronized(lock) { hasCommittedSnapshot() }
    fun clear() = synchronized(lock) {
        ++epoch
        file.delete()
        File(base.path + ".new").delete()
        keys().deleteEntry(ALIAS)
        check(!hasCommittedSnapshot() && !File(base.path + ".new").exists()) { "Saved session cleanup incomplete" }
    }
    fun read(token: Long): Session? = synchronized(lock) {
        if (token != epoch || !hasCommittedSnapshot()) return@synchronized null
        val data = file.openRead().use { stream ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                require(output.size() + count <= LIMIT)
                output.write(buffer,0,count)
            }
            output.toByteArray().also { require(it.size >= 30) }
        }
        val version = data[0].toInt()
        require(version == 1 || version == 2)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, data.copyOfRange(1,13)))
        if (version == 2) cipher.updateAAD(byteArrayOf(2))
        val plain = cipher.doFinal(data,13,data.size-13)
        try {
            val root = JSONObject(String(plain, Charsets.UTF_8))
            val user = root.getString("user"); val password = root.getString("password")
            require(RadicaleDirectory.validUser(user) && password.isNotEmpty() && password.length <= 512)
            val array = root.getJSONArray("cards")
            require(array.length() <= 1500)
            val cards = (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                fun strings(k: String, max: Int): List<String> {
                    val a = o.getJSONArray(k); require(a.length() <= max)
                    return (0 until a.length()).map { a.getString(it) }
                }
                val photo = if (o.has("photo")) {
                    val mime = o.getString("mime")
                    val b = Base64.getDecoder().decode(o.getString("photo"))
                    require(mime in setOf("image/jpeg","image/png") && b.size <= 96*1024)
                    EmbeddedContactPhoto(mime,b)
                } else null
                RadicaleCard(o.getString("name"),strings("phones",32),strings("emails",16),
                    o.getString("org"),o.getString("title"),o.getBoolean("favorite"),photo,
                    o.optString("bookId"), o.optString("bookName"), o.optString("nickname"),
                    if (o.has("addresses")) strings("addresses",8) else emptyList(),
                    o.optString("birthday"), if (o.has("websites")) strings("websites",8) else emptyList())
            }
            val selected = if (root.has("selectedBooks")) {
                val a = root.getJSONArray("selectedBooks")
                require(a.length() <= RadicaleDirectory.MAX_BOOKS)
                (0 until a.length()).map { a.getString(it) }.toSet().also { require(RadicaleBookScope.valid(user,it)) }
            } else null
            val books = if (root.has("books")) {
                val a = root.getJSONArray("books")
                require(a.length() <= RadicaleDirectory.MAX_BOOKS)
                (0 until a.length()).map { i -> val b = a.getJSONObject(i)
                    RadicaleBook(b.getString("id"), b.getString("name").take(120))
                }.also { require(RadicaleBookScope.valid(user,it.map { b -> b.id }.toSet())) }
            } else emptyList()
            require(selected == null || cards.all { it.bookId in selected })
            val origin = if (version == 2) root.getString("origin").also {
                require(RadicaleOrigin.parse(it) == it)
            } else null
            // Legacy snapshots remain readable offline, but never return reusable credentials.
            Session(user,if (origin != null) password else "",cards,root.getLong("saved"),selected,books,origin)
        } finally { plain.fill(0) }
    }
    /** Replace an authenticated legacy snapshot only after explicit fresh sign-in.
     * No old credentials, book selection or cards are used in the new session.
     * AtomicFile preserves the prior ciphertext on an unsuccessful write.
     */
    fun replaceLegacy(token: Long, fresh: Session): Boolean = synchronized(lock) {
        if (token != epoch) return@synchronized false
        val previous = read(token) ?: return@synchronized false
        if (previous.origin != null) return@synchronized false
        write(token, fresh)
    }
    fun write(token: Long, session: Session): Boolean = synchronized(lock) {
        if (token != epoch) return@synchronized false
        val origin = requireNotNull(session.origin) { "Explicit origin required for saved directory" }
        require(RadicaleOrigin.parse(origin) == origin && RadicaleDirectory.validUser(session.user) &&
            session.password.isNotEmpty() && session.password.length <= 512)
        require(session.cards.size <= 1500)
        val cards = JSONArray()
        session.cards.forEach { card ->
            val o = JSONObject().put("name",card.name).put("phones",JSONArray(card.phones))
                .put("emails",JSONArray(card.emails)).put("org",card.organization)
                .put("title",card.title).put("favorite",card.favorite)
                .put("bookId",card.bookId).put("bookName",card.bookName).put("nickname",card.nickname)
                .put("addresses",JSONArray(card.addresses)).put("birthday",card.birthday)
                .put("websites",JSONArray(card.websites))
            card.photo?.let { o.put("mime",it.mime).put("photo",Base64.getEncoder().encodeToString(it.bytes)) }
            cards.put(o)
        }
        require(session.selectedBooks == null || (RadicaleBookScope.valid(session.user,session.selectedBooks) &&
            session.cards.all { it.bookId in session.selectedBooks }))
        require(session.books.size <= RadicaleDirectory.MAX_BOOKS &&
            RadicaleBookScope.valid(session.user,session.books.map { it.id }.toSet()))
        val root = JSONObject().put("origin",origin).put("user",session.user).put("password",session.password)
            .put("saved",session.savedAt).put("cards",cards)
        session.selectedBooks?.let { root.put("selectedBooks",JSONArray(it.toList())) }
        root.put("books",JSONArray(session.books.map { JSONObject().put("id",it.id).put("name",it.name) }))
        val plain = root.toString().toByteArray(Charsets.UTF_8)
        try {
            require(plain.size <= LIMIT - 30)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE,key(true))
            require(cipher.iv.size == 12)
            cipher.updateAAD(byteArrayOf(2))
            val output = file.startWrite()
            try {
                output.write(2); output.write(cipher.iv); output.write(cipher.doFinal(plain))
                file.finishWrite(output)
            } catch (e: Exception) { file.failWrite(output); throw e }
            true
        } finally { plain.fill(0) }
    }
}
