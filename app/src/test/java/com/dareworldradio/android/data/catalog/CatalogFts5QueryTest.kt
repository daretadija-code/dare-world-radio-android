// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.data.catalog

import com.dareworldradio.android.domain.model.SearchScope
import com.dareworldradio.android.domain.search.TextNormalizer
import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogFts5QueryTest {

    @Test
    fun buildsScopedFts5PrefixQueries() {
        val norm = TextNormalizer.normalize("Радио Београд 202")
        assertEquals("radio* AND beograd* AND 202*", CatalogDatabaseHelper.buildFts5MatchQuery(norm, SearchScope.ALL))
        assertEquals("name_norm:radio* AND name_norm:beograd* AND name_norm:202*", CatalogDatabaseHelper.buildFts5MatchQuery(norm, SearchScope.NAME))
        assertEquals("country_norm:serbia*", CatalogDatabaseHelper.buildFts5MatchQuery("serbia", SearchScope.COUNTRY))
        assertEquals("city_norm:novi* AND city_norm:sad*", CatalogDatabaseHelper.buildFts5MatchQuery("novi sad", SearchScope.CITY))
        assertEquals("tags_norm:rock*", CatalogDatabaseHelper.buildFts5MatchQuery("rock", SearchScope.GENRE))
    }

    @Test
    fun ignoresPunctuationOnlyQueries() {
        assertEquals("", CatalogDatabaseHelper.buildFts5MatchQuery("--- !!!", SearchScope.ALL))
    }
}
