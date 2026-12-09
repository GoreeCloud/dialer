package com.goreecloud.dialer

import java.net.URI
import java.util.Locale

/** Pure origin/path validation; no network or implicit remote destination. */
internal object RadicaleOrigin {
    fun parse(value: String): String {
        val u = runCatching { URI(value.trim()) }.getOrNull()
        require(u != null && u.scheme == "https" && !u.host.isNullOrEmpty() &&
            u.rawUserInfo == null && u.rawQuery == null && u.rawFragment == null &&
            (u.rawPath == "" || u.rawPath == "/") && (u.port == -1 || u.port in 1..65535))
        val port = if (u.port == 443) -1 else u.port
        return URI("https", null, u.host.lowercase(Locale.ROOT), port, null, null, null).toASCIIString()
    }

    fun relativePath(user: String, path: String): String {
        require(user.matches(Regex("[A-Za-z0-9_.-]{1,80}")) && user != "." && user != "..")
        require(path.startsWith("/$user/") &&
            path.matches(Regex("/[A-Za-z0-9_.-]+/(?:[A-Za-z0-9_.-]+/(?:[A-Za-z0-9_.-]+)?)?")) &&
            path.split('/').none { it == "." || it == ".." })
        return path
    }

    fun path(origin: String, user: String, href: String): String {
        val base = URI(parse(origin))
        val raw = URI(href)
        require(raw.rawPath != null && raw.rawPath.split('/').none { it == "." || it == ".." })
        val u = base.resolve(raw)
        require(u.scheme == "https" && u.rawUserInfo == null && u.rawQuery == null && u.rawFragment == null)
        require(parse(URI(u.scheme, null, u.host, u.port, null, null, null).toASCIIString()) == base.toASCIIString())
        return relativePath(user, requireNotNull(u.rawPath))
    }
}
