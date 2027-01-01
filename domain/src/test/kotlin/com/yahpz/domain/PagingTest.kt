package com.yahpz.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class PagingTest {
    private fun rows(count: Int) = List(count) { "row-$it" }

    private fun page(rows: List<String>, first: Long, last: Long) = rows.drop(first.toInt()).take((last - first + 1).toInt())

    @Test
    fun `rows past the first page are read too`() {
        val stored = rows(2_300)
        assertEquals(stored, readAllPages<String>({ it }) { first, last -> page(stored, first, last) })
    }

    @Test
    fun `a full last page ends with one empty read`() {
        val stored = rows(1_000)
        var reads = 0
        assertEquals(stored, readAllPages<String>({ it }) { first, last -> reads += 1; page(stored, first, last) })
        assertEquals(2, reads)
    }

    @Test
    fun `a row pushed onto the next page is kept once`() {
        val stored = rows(1_200)
        val read = readAllPages<String>({ it }) { first, last ->
            page(if (first == 0L) stored else listOf("added") + stored, first, last)
        }
        assertEquals(stored, read)
    }
}
