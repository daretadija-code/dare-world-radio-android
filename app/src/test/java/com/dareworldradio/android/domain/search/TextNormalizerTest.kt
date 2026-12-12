// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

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
