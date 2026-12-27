package com.robert.fileParser

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith

class FileParserTest {
    val cases = listOf(
        "pv_1.bpm=100\npv_1.name=A" to "pv_1.bpm=100\npv_1.name=A",
        "pv_1.name=a=b" to "pv_1.name=a=b",
        "# hi\n\npv_1.bpm=100" to "pv_1.bpm=100",
        "pv_1.a=1\npv_2.a=2\npv_1.b=3" to "pv_1.a=1\npv_1.b=3\npv_2.a=2",
        "pv_1=5\npv_1.bpm=100" to ""
    )

    val trimCase = FileParser.parseString("pv_1.bpm=100\npv_2.bpm=200")

    fun runAssertStringTest(case: Pair<String, String>) {
        assertEquals(case.second, FileParser.parseString(case.first).toString())
    }

    @Test
    fun `Round trip test`() =
        runAssertStringTest(cases[0])

    @Test
    fun `Test = in value`() =
        runAssertStringTest(cases[1])

    @Test
    fun `Parser skips comments and blanks`() =
        runAssertStringTest(cases[2])

    @Test
    fun `Song grouping`() =
        runAssertStringTest(cases[3])

    @Test
    fun `Key is value and parent`() {
        assertFailsWith<IllegalStateException> { FileParser.parseString(cases[4].first) }
    }

    @Test
    fun `Test trim round trip`() {
        assertEquals("pv_2.bpm=200", trimCase.trim("2").toString())
    }

    @Test
    fun `Test invalid trim`() {
        assertFails { trimCase.trim("9") }
    }

    @Test
    fun `Test multiple trim`() {
        assertEquals("pv_1.bpm=100\npv_2.bpm=200", trimCase.trim(listOf("1", "2")).toString())
    }
}