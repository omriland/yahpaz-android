package com.yahpz.domain

/** The server returns at most this many rows per request and says nothing about the rest. */
const val FETCH_PAGE_ROWS = 1000

/**
 * Reads every row of a query, page by page. The query needs a fixed order, ending in the id.
 * A row added while the pages are read pushes the others down, so one can arrive twice: it is kept once.
 */
inline fun <Row> readAllPages(idOf: (Row) -> String, readPage: (first: Long, last: Long) -> List<Row>): List<Row> {
    val rowsById = linkedMapOf<String, Row>()
    var first = 0L
    while (true) {
        val page = readPage(first, first + FETCH_PAGE_ROWS - 1)
        page.forEach { rowsById[idOf(it)] = it }
        if (page.size < FETCH_PAGE_ROWS) return rowsById.values.toList()
        first += FETCH_PAGE_ROWS
    }
}
