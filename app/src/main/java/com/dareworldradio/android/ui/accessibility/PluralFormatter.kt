// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.accessibility

import java.util.Locale
import kotlin.math.abs

/**
 * Grammar-accurate pluralization helper with full CLDR Slovenian dual (dvojina),
 * Serbian (Latin & Cyrillic), and English plural rules.
 *
 * Slovenian rules (n = abs(count) % 100):
 * - n == 1      -> singular (1 postaja, 101 postaja)
 * - n == 2      -> dual / dvojina (2 postaji, 102 postaji)
 * - n in 3..4   -> few (3 postaje, 4 postaje, 103 postaje, 104 postaje)
 * - else        -> other (0, 5..100, 105.. -> 5 postaj, 6 postaj, 11 postaj, 12 postaj)
 */
object PluralFormatter {

    enum class PluralCategory { ONE, TWO, FEW, OTHER }

    fun slovenianCategory(count: Int): PluralCategory {
        val mod100 = abs(count) % 100
        return when {
            mod100 == 1 -> PluralCategory.ONE
            mod100 == 2 -> PluralCategory.TWO
            mod100 == 3 || mod100 == 4 -> PluralCategory.FEW
            else -> PluralCategory.OTHER
        }
    }

    fun serbianCategory(count: Int): PluralCategory {
        val mod10 = abs(count) % 10
        val mod100 = abs(count) % 100
        return when {
            mod10 == 1 && mod100 != 11 -> PluralCategory.ONE
            mod10 in 2..4 && mod100 !in 12..14 -> PluralCategory.FEW
            else -> PluralCategory.OTHER
        }
    }

    fun formatStationCount(count: Int, languageTag: String): String {
        val tag = languageTag.trim().lowercase(Locale.ROOT)
        return when {
            tag.startsWith("sl") -> when (slovenianCategory(count)) {
                PluralCategory.ONE -> "$count postaja"
                PluralCategory.TWO -> "$count postaji"
                PluralCategory.FEW -> "$count postaje"
                PluralCategory.OTHER -> "$count postaj"
            }
            tag.contains("cyrl") -> when (serbianCategory(count)) {
                PluralCategory.ONE -> "$count станица"
                PluralCategory.FEW -> "$count станице"
                else -> "$count станица"
            }
            tag.startsWith("sr") || tag.startsWith("hr") || tag.startsWith("bs") -> when (serbianCategory(count)) {
                PluralCategory.ONE -> "$count stanica"
                PluralCategory.FEW -> "$count stanice"
                else -> "$count stanica"
            }
            else -> if (abs(count) == 1) "$count station" else "$count stations"
        }
    }

    fun formatCountryCount(count: Int, languageTag: String): String {
        val tag = languageTag.trim().lowercase(Locale.ROOT)
        return when {
            tag.startsWith("sl") -> when (slovenianCategory(count)) {
                PluralCategory.ONE -> "$count država"
                PluralCategory.TWO -> "$count državi"
                PluralCategory.FEW -> "$count države"
                PluralCategory.OTHER -> "$count držav"
            }
            tag.contains("cyrl") -> when (serbianCategory(count)) {
                PluralCategory.ONE -> "$count држава"
                PluralCategory.FEW -> "$count државе"
                else -> "$count држава"
            }
            tag.startsWith("sr") || tag.startsWith("hr") || tag.startsWith("bs") -> when (serbianCategory(count)) {
                PluralCategory.ONE -> "$count država"
                PluralCategory.FEW -> "$count države"
                else -> "$count država"
            }
            else -> if (abs(count) == 1) "$count country" else "$count countries"
        }
    }

    fun formatCityCount(count: Int, languageTag: String): String {
        val tag = languageTag.trim().lowercase(Locale.ROOT)
        return when {
            tag.startsWith("sl") -> when (slovenianCategory(count)) {
                PluralCategory.ONE -> "$count mesto"
                PluralCategory.TWO -> "$count mesti"
                PluralCategory.FEW -> "$count mesta"
                PluralCategory.OTHER -> "$count mest"
            }
            tag.contains("cyrl") -> when (serbianCategory(count)) {
                PluralCategory.ONE -> "$count град"
                PluralCategory.FEW -> "$count града"
                else -> "$count градова"
            }
            tag.startsWith("sr") || tag.startsWith("hr") || tag.startsWith("bs") -> when (serbianCategory(count)) {
                PluralCategory.ONE -> "$count grad"
                PluralCategory.FEW -> "$count grada"
                else -> "$count gradova"
            }
            else -> if (abs(count) == 1) "$count city" else "$count cities"
        }
    }

    fun formatCatalogStatsSummary(stations: Int, countries: Int, cities: Int, languageTag: String): String =
        "${formatStationCount(stations, languageTag)} • ${formatCountryCount(countries, languageTag)} • ${formatCityCount(cities, languageTag)}"

    fun formatFavoritesCount(count: Int, languageTag: String): String {
        val tag = languageTag.trim().lowercase(Locale.ROOT)
        return when {
            tag.startsWith("sl") -> when (slovenianCategory(count)) {
                PluralCategory.ONE -> "$count priljubljena postaja"
                PluralCategory.TWO -> "$count priljubljeni postaji"
                PluralCategory.FEW -> "$count priljubljene postaje"
                PluralCategory.OTHER -> "$count priljubljenih postaj"
            }
            tag.contains("cyrl") -> when (serbianCategory(count)) {
                PluralCategory.ONE -> "$count омиљена станица"
                PluralCategory.FEW -> "$count омиљене станице"
                else -> "$count омиљених станица"
            }
            tag.startsWith("sr") || tag.startsWith("hr") || tag.startsWith("bs") -> when (serbianCategory(count)) {
                PluralCategory.ONE -> "$count omiljena stanica"
                PluralCategory.FEW -> "$count omiljene stanice"
                else -> "$count omiljenih stanica"
            }
            else -> if (abs(count) == 1) "$count favorite station" else "$count favorite stations"
        }
    }

    fun formatSearchResultsCount(count: Int, languageTag: String): String {
        val tag = languageTag.trim().lowercase(Locale.ROOT)
        return when {
            tag.startsWith("sl") -> when (slovenianCategory(count)) {
                PluralCategory.ONE -> "Najdena $count radijska postaja"
                PluralCategory.TWO -> "Najdeni $count radijski postaji"
                PluralCategory.FEW -> "Najdene $count radijske postaje"
                PluralCategory.OTHER -> "Najdenih $count radijskih postaj"
            }
            tag.contains("cyrl") -> when (serbianCategory(count)) {
                PluralCategory.ONE -> "Пронађена $count радио-станица"
                PluralCategory.FEW -> "Пронађене $count радио-станице"
                else -> "Пронађено $count радио-станица"
            }
            tag.startsWith("sr") || tag.startsWith("hr") || tag.startsWith("bs") -> when (serbianCategory(count)) {
                PluralCategory.ONE -> "Pronađena $count radio-stanica"
                PluralCategory.FEW -> "Pronađene $count radio-stanice"
                else -> "Pronađeno $count radio-stanica"
            }
            else -> if (abs(count) == 1) "$count radio station found" else "$count radio stations found"
        }
    }

    fun formatVersionsCount(count: Int, languageTag: String): String {
        val tag = languageTag.trim().lowercase(Locale.ROOT)
        return when {
            tag.startsWith("sl") -> when (slovenianCategory(count)) {
                PluralCategory.ONE -> "$count različica"
                PluralCategory.TWO -> "$count različici"
                PluralCategory.FEW -> "$count različice"
                PluralCategory.OTHER -> "$count različic"
            }
            tag.contains("cyrl") -> when (serbianCategory(count)) {
                PluralCategory.ONE -> "$count верзија"
                PluralCategory.FEW -> "$count верзије"
                else -> "$count верзија"
            }
            tag.startsWith("sr") || tag.startsWith("hr") || tag.startsWith("bs") -> when (serbianCategory(count)) {
                PluralCategory.ONE -> "$count verzija"
                PluralCategory.FEW -> "$count verzije"
                else -> "$count verzija"
            }
            else -> if (abs(count) == 1) "$count version" else "$count versions"
        }
    }
}
