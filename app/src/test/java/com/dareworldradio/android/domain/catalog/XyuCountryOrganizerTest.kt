// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.domain.catalog

import com.dareworldradio.android.domain.model.FacetItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class XyuCountryOrganizerTest {

    @Test
    fun placesXyuFirstWithExactSixCountryOrderAndNoRepetition() {
        val rawCountries = listOf(
            FacetItem(key = "Germany", label = "Germany", count = 5689, countryCode = "DE"),
            FacetItem(key = "Croatia", label = "Croatia", count = 409, countryCode = "HR"),
            FacetItem(key = "Austria", label = "Austria", count = 405, countryCode = "AT"),
            FacetItem(key = "Serbia", label = "Serbia", count = 707, countryCode = "RS"),
            FacetItem(key = "Brazil", label = "Brazil", count = 2000, countryCode = "BR"),
            FacetItem(key = "Montenegro", label = "Montenegro", count = 91, countryCode = "ME"),
            FacetItem(key = "Slovenia", label = "Slovenia", count = 170, countryCode = "SI"),
            FacetItem(key = "North Macedonia", label = "North Macedonia", count = 160, countryCode = "MK"),
            FacetItem(key = "Bosnia and Herzegovina", label = "Bosnia and Herzegovina", count = 306, countryCode = "BA"),
            FacetItem(key = "Switzerland", label = "Switzerland", count = 586, countryCode = "CH"),
        )

        val primary = XyuCountryOrganizer.buildPrimaryCountriesMenu(rawCountries, Locale.ENGLISH)

        // First item must be XYU logical group with summed station count
        assertTrue(XyuCountryOrganizer.isXyuGroup(primary.first().key))
        assertEquals("XYU", primary.first().label)
        assertEquals(707 + 91 + 306 + 170 + 160 + 409, primary.first().count)

        // None of the 6 XYU countries may repeat in the remaining primary list
        val restCodes = primary.drop(1).map { it.countryCode }
        for (xyuCode in XyuCountryOrganizer.ORDERED_XYU_CODES) {
            assertFalse("XYU country $xyuCode must not repeat in primary list", restCodes.contains(xyuCode))
        }

        // Remaining countries must be alphabetically ordered
        val restLabels = primary.drop(1).map { it.label }
        assertEquals(listOf("Austria", "Brazil", "Germany", "Switzerland"), restLabels)

        // Clicking XYU reveals exact 6 countries in fixed order: RS, ME, BA, SI, MK, HR
        val xyuSub = XyuCountryOrganizer.buildXyuSubCountries(rawCountries)
        assertEquals(listOf("RS", "ME", "BA", "SI", "MK", "HR"), xyuSub.map { it.countryCode })
    }
}
