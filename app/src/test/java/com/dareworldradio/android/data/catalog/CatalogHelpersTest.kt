// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.catalog

import com.dareworldradio.android.ui.components.formatDurationSeconds
import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogHelpersTest {

    @Test
    fun escapesSqlLikeWildcardsSafely() {
        assertEquals("100\\%\\_rock\\\\pop", CatalogDatabaseHelper.escapeLikePattern("100%_rock\\pop"))
    }

    @Test
    fun formatsSleepTimerDurationConsistently() {
        assertEquals("00:00", formatDurationSeconds(0))
        assertEquals("00:00", formatDurationSeconds(-10))
        assertEquals("05:09", formatDurationSeconds(309))
        assertEquals("60:00", formatDurationSeconds(3600))
    }
}
