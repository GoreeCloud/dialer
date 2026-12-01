package com.goreecloud.dialer

import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import okio.Buffer
import java.net.URI
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader

/** Narrow read-only adaptation of GoreeCloud Contacts Dav.kt (e12901b, MIT). */
internal class RadicaleDirectory(user: String, password: String) {
    companion object {
        const val HOST = "https://radicale.goreecloud.com"
        const val MAX_CARDS = 1500
        const val MAX_BOOKS = 12
        private const val DAV = "DAV:"
        private const val CARDDAV = "urn:ietf:params:xml:ns:carddav"
        fun validUser(user: String) = user.matches(Regex("[A-Za-z0-9_.-]{1,80}")) && user != "." && user != ".."
        fun safePath(user: String, href: String): String {
            require(validUser(user))
            val u = URI(HOST).resolve(href)
            val p = u.rawPath ?: error("Invalid path")
            require(u.scheme == "https" && u.rawAuthority == "radicale.goreecloud.com" &&
                u.rawQuery == null && u.rawFragment == null && p.startsWith("/$user/") &&
                p.matches(Regex("/[A-Za-z0-9_.-]+/(?:[A-Za-z0-9_.-]+/(?:[A-Za-z0-9_.-]+)?)?")) &&
                p.split('/').none { it == "." || it == ".." })
            return p
        }
        fun parseXml(data: ByteArray): Element {
            val decoded = data.toString(Charsets.UTF_8)
            require(!decoded.contains('\u0000') && !Regex("<!\\s*(DOCTYPE|ENTITY)", RegexOption.IGNORE_CASE).containsMatchIn(decoded))
            val f = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                isExpandEntityReferences = false
            }
            val b = f.newDocumentBuilder()
            b.setEntityResolver { _, _ -> throw org.xml.sax.SAXException("External entities forbidden") }
            val root = b.parse(InputSource(StringReader(decoded))).documentElement
            require(root.namespaceURI == DAV && root.localName == "multistatus")
            return root
        }
    }
    init { require(validUser(user) && password.isNotEmpty() && password.length <= 512) }
    private val username = user
    private val auth = Credentials.basic(user, password, Charsets.UTF_8)
    private val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false).callTimeout(30, TimeUnit.SECONDS).build()
    @Volatile private var cancelled = false
    fun close() { cancelled = true; client.dispatcher.cancelAll(); client.connectionPool.evictAll() }
    private fun prop(e: Element, ns: String, name: String) = e.getElementsByTagNameNS(ns,name).item(0) as? Element
    private var remaining = 32L * 1024 * 1024
    private fun xml(method: String, path: String, body: String): List<Pair<String, Element>> {
        check(!cancelled)
        require(method == "PROPFIND" || method == "REPORT")
        val request = Request.Builder().url(HOST + safePath(username,path))
            .header("Authorization",auth).header("Cache-Control","no-store").header("Depth","1")
            .method(method,body.toRequestBody("application/xml; charset=utf-8".toMediaType())).build()
        val call = client.newCall(request)
        if (cancelled) { call.cancel(); error("Cancelled") }
        val data = call.execute().use { response ->
            if (response.code == 401 || response.code == 403) throw AuthenticationFailed()
            require(response.code == 207) { "DAV response failed" }
            val source = requireNotNull(response.body).source()
            val buffer = Buffer()
            val max = minOf(remaining, 16L * 1024 * 1024)
            while (true) {
                check(!cancelled)
                val n = source.read(buffer,8192)
                if (n < 0) break
                require(buffer.size <= max) { "Directory size limit" }
            }
            remaining -= buffer.size
            buffer.readByteArray()
        }
        val root = parseXml(data)
        val nodes = root.getElementsByTagNameNS(DAV,"response")
        require(nodes.length <= MAX_CARDS + 1)
        return (0 until nodes.length).map { i ->
            val n = nodes.item(i) as Element
            val h = safePath(username, requireNotNull(prop(n,DAV,"href")).textContent)
            val states = n.getElementsByTagNameNS(DAV,"propstat")
            val ok = (0 until states.length).map { states.item(it) as Element }.firstOrNull {
                Regex("\\b200\\b").containsMatchIn(prop(it,DAV,"status")?.textContent.orEmpty())
            }
            h to requireNotNull(ok)
        }
    }
    fun read(selected: Set<String>? = null): RadicaleRead {
        require(selected == null || RadicaleBookScope.valid(username, selected))
        remaining = 32L * 1024 * 1024
        val root = "/$username/"
        val books = xml("PROPFIND",root,"""<d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/><d:displayname/></d:prop></d:propfind>""")
            .filter { prop(it.second,CARDDAV,"addressbook") != null }
            .map { (path, element) -> path to (prop(element,DAV,"displayname")?.textContent.orEmpty().filterNot { it.isISOControl() }.trim().take(120).ifBlank { path.trimEnd('/').substringAfterLast('/') }) }.distinctBy { it.first }
        require(books.size <= MAX_BOOKS && books.all { it.first != root && it.first.endsWith("/") })
        val discovered = books.map { RadicaleBook(it.first, it.second) }
        val cards = mutableListOf<RadicaleCard>()
        var seen = 0
        for ((book, name) in RadicaleBookScope.select(discovered, selected)) {
            val rows = xml("REPORT",book,"""<c:addressbook-query xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:carddav"><d:prop><c:address-data/></d:prop><c:filter/></c:addressbook-query>""")
            for ((href, p) in rows) {
                check(!cancelled)
                require(href.startsWith(book) && href.endsWith(".vcf") && ++seen <= MAX_CARDS)
                RadicaleCards.parse(requireNotNull(prop(p,CARDDAV,"address-data")).textContent)?.let { cards.add(it.copy(bookId = book, bookName = name)) }
            }
        }
        return RadicaleRead(discovered, cards)
    }
    class AuthenticationFailed : Exception()
}
