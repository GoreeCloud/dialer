package com.goreecloud.dialer

import org.junit.Assert.*
import org.junit.Test

class RadicaleOriginTest {
    @Test fun independentOriginsAndPorts() {
        val a = RadicaleOrigin.parse("https://ONE.example:443/")
        val b = RadicaleOrigin.parse("https://two.example:8443")
        assertEquals("https://one.example", a)
        assertEquals("https://two.example:8443", b)
        assertEquals("/fixture/book/", RadicaleOrigin.path(a,"fixture","/fixture/book/"))
        assertEquals("/fixture/book/", RadicaleOrigin.path(b,"fixture","https://two.example:8443/fixture/book/"))
        assertTrue(runCatching { RadicaleOrigin.path(a,"fixture","https://two.example:8443/fixture/book/") }.isFailure)
        assertTrue(runCatching { RadicaleOrigin.relativePath("fixture","https://one.example/fixture/book/") }.isFailure)
    }
    @Test fun denyMissingAndUnsafe() {
        for (origin in listOf("","http://one.example","https://user:pass@one.example","https://one.example/path","https://one.example:99999","https://one.example?x","https://one.example#x")) {
            assertTrue(runCatching { RadicaleOrigin.parse(origin) }.isFailure)
        }
    }
}
