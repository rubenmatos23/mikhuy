package com.crazyapps.mikhuy.ui.common

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class FormatTest {

    @Test
    fun initialsTakeTheFirstLetterOfTwoWords() {
        assertEquals("PN", initials("[Player name]"))
        assertEquals("A", initials("Ana"))
        assertEquals("MJ", initials("María José Rodríguez"))
        assertEquals("", initials(""))
    }

    @Test
    fun dates() {
        assertEquals("Nov 2026", formatMonthYear(LocalDate(2026, 11, 9)))
        assertEquals("14 Nov 2026", formatDate(LocalDate(2026, 11, 14)))
    }

    @Test
    fun languageNames() {
        assertEquals("English", languageName("en"))
        assertEquals("Czech", languageName("cs"))
        assertEquals("qu", languageName("qu"))
    }
}
