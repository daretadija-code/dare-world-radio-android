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
