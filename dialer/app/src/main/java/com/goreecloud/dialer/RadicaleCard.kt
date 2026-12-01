package com.goreecloud.dialer

import java.util.Locale
import java.util.Base64

/** Read-only projection of the GoreeCloud Contacts vCard conventions. No raw cards retained. */
internal data class RadicaleCard(
    val name: String, val phones: List<String>, val emails: List<String>,
    val organization: String, val title: String, val favorite: Boolean,
    val photo: EmbeddedContactPhoto?,
    val bookId: String = "", val bookName: String = "",
    val nickname: String = "", val addresses: List<String> = emptyList(),
    val birthday: String = "", val websites: List<String> = emptyList()
)
internal data class EmbeddedContactPhoto(val mime: String, val bytes: ByteArray)

internal object RadicaleCards {
    fun lines(raw: String) = raw.replace(Regex("\\r?\\n[ \\t]"), "").split(Regex("\\r?\\n"))
    fun key(line: String) = line.substringBefore(':').substringBefore(';').substringAfterLast('.').uppercase(Locale.ROOT)
    private fun unescape(s: String) = Regex("\\\\([nN,;\\\\])").replace(s) {
        if (it.groupValues[1].equals("n", true)) "\n" else it.groupValues[1]
    }
    private fun clean(value: String, max: Int) = value.filterNot { it.isISOControl() }.trim().take(max)
    fun parse(raw: String): RadicaleCard? {
        val lines = lines(raw)
        require(lines.count { it.equals("BEGIN:VCARD", true) } == 1 &&
            lines.count { it.equals("END:VCARD", true) } == 1) { "Invalid card" }
        fun values(k: String) = lines.filter { key(it) == k }.map { unescape(it.substringAfter(':', "")) }
        fun flag(k: String) = values(k).any { it.equals("TRUE", true) }
        if ((values("KIND") + values("X-ADDRESSBOOKSERVER-KIND")).any { it.equals("group", true) } ||
            flag("X-GOREECLOUD-TRASHED") || flag("X-GOREECLOUD-ARCHIVED")) return null
        val phones = values("TEL").mapNotNull { input ->
            val rawNumber = if (input.startsWith("tel:", true)) input.substring(4) else input
            SpeedDialPolicy.number(rawNumber)
        }.distinct().take(32)
        val name = clean(values("FN").firstOrNull().orEmpty(), 200).ifBlank {
            clean(values("N").firstOrNull().orEmpty().replace(';', ' '), 200)
        }.ifBlank { phones.firstOrNull() ?: "Unnamed contact" }
        return RadicaleCard(name, phones, values("EMAIL").map { clean(it, 254) }.filter { it.isNotBlank() }.distinct().take(16),
            clean(values("ORG").firstOrNull().orEmpty().replace(';', ' '), 200),
            clean(values("TITLE").firstOrNull().orEmpty(), 200), flag("X-GOREECLOUD-FAVORITE"),
            lines.filter { key(it) == "PHOTO" }.singleOrNull()?.let(::photo),
            nickname = clean(values("NICKNAME").firstOrNull().orEmpty(), 200),
            addresses = values("ADR").map { clean(it.replace(';', ' '), 512) }.filter { it.isNotBlank() }.distinct().take(8),
            birthday = clean(values("BDAY").firstOrNull().orEmpty(), 40),
            websites = values("URL").map { clean(it, 512) }.filter { it.isNotBlank() }.distinct().take(8))
    }
    // Adapted from GoreeCloud/contacts PhotoProperty.kt at e12901b (MIT).
    private fun photo(line: String): EmbeddedContactPhoto? {
        val limit = 96 * 1024
        if (line.length > ((limit + 2) / 3) * 4 + 100) return null
        val head = line.substringBefore(':').uppercase(Locale.ROOT)
        val value = line.substringAfter(':', "")
        val (mime, encoded) = when {
            head in setOf("PHOTO;ENCODING=B;TYPE=JPEG", "PHOTO;TYPE=JPEG;ENCODING=B") -> "image/jpeg" to value
            head in setOf("PHOTO;ENCODING=B;TYPE=PNG", "PHOTO;TYPE=PNG;ENCODING=B") -> "image/png" to value
            head in setOf("PHOTO", "PHOTO;VALUE=URI") && value.startsWith("data:image/jpeg;base64,") -> "image/jpeg" to value.substringAfter(',')
            head in setOf("PHOTO", "PHOTO;VALUE=URI") && value.startsWith("data:image/png;base64,") -> "image/png" to value.substringAfter(',')
            else -> return null // Never follow a photo URI.
        }
        val b = runCatching { Base64.getDecoder().decode(encoded) }.getOrNull() ?: return null
        if (b.size !in 4..limit) return null
        val valid = if (mime == "image/jpeg") b[0] == 0xff.toByte() && b[1] == 0xd8.toByte() && b[2] == 0xff.toByte()
        else b.size >= 8 && b.copyOfRange(0,8).contentEquals(byteArrayOf(0x89.toByte(),0x50,0x4e,0x47,0x0d,0x0a,0x1a,0x0a))
        return if (valid) EmbeddedContactPhoto(mime,b) else null
    }
}
