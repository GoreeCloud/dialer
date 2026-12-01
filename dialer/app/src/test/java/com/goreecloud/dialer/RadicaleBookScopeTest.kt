package com.goreecloud.dialer

import org.junit.Assert.*
import org.junit.Test

class RadicaleBookScopeTest {
    private val books = listOf(RadicaleBook("/sample/family/","Family"), RadicaleBook("/sample/work/","Work"))
    @Test fun selectedBooksOnly() {
        assertEquals(books, RadicaleBookScope.select(books,null))
        assertTrue(RadicaleBookScope.select(books,emptySet()).isEmpty())
        assertEquals(listOf(books.first()), RadicaleBookScope.select(books,setOf(books.first().id,"/sample/removed/")))
    }
    @Test fun scopedPathsOnly() {
        assertTrue(RadicaleBookScope.valid("sample",books.map { it.id }.toSet()))
        assertFalse(RadicaleBookScope.valid("sample",setOf("/other/family/")))
        assertFalse(RadicaleBookScope.valid("sample",setOf("/sample/")))
        assertFalse(RadicaleBookScope.valid("sample",setOf("/sample/../other/")))
        assertFalse(RadicaleBookScope.valid("sample",setOf("https://evil.invalid/sample/family/")))
        assertFalse(RadicaleBookScope.valid("..",emptySet()))
    }
}
