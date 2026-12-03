package com.dareworldradio.android.domain.search

import org.junit.Assert.assertEquals
import org.junit.Test

class TextNormalizerTest {

    @Test
    fun normalizesSerbianCyrillicAndLatinEquivalently() {
        assertEquals("beograd", TextNormalizer.normalize("Београд"))
        assertEquals("beograd", TextNormalizer.normalize("Beograd"))
        assertEquals("cacak", TextNormalizer.normalize("Чачак"))
        assertEquals("cacak", TextNormalizer.normalize("Čačak"))
        assertEquals("djakovica", TextNormalizer.normalize("Ђаковица"))
        assertEquals("djakovica", TextNormalizer.normalize("Đakovica"))
        assertEquals("nis", TextNormalizer.normalize("Ниш"))
        assertEquals("nis", TextNormalizer.normalize("Niš"))
    }

    @Test
    fun collapsesExtraWhitespaceAndHandlesBlankInput() {
        assertEquals("", TextNormalizer.normalize("   "))
        assertEquals("radio beograd 202", TextNormalizer.normalize("  Радио   Београд  202 "))
    }
}
