// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.domain.search

import com.dareworldradio.android.domain.model.FavoriteSortMode
import com.dareworldradio.android.domain.model.FavoriteStation
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/**
 * Normalizes station names and search queries so Cyrillic, Latin, and diacritic
 * variants match identically (e.g. "Београд" == "Beograd", "Čačak" == "cacak",
 * "Đorđe" == "djordje" == "dorde").
 */
object TextNormalizer {

    private val cyrillicMap: Map<Char, String> = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d",
        'ђ' to "dj", 'е' to "e", 'ж' to "z", 'з' to "z", 'и' to "i",
        'ј' to "j", 'к' to "k", 'л' to "l", 'љ' to "lj", 'м' to "m",
        'н' to "n", 'њ' to "nj", 'о' to "o", 'п' to "p", 'р' to "r",
        'с' to "s", 'т' to "t", 'ћ' to "c", 'у' to "u", 'ф' to "f",
        'х' to "h", 'ц' to "c", 'ч' to "c", 'џ' to "dz", 'ш' to "s",
        // Common Russian / Macedonian Cyrillic extras
        'ё' to "e", 'й' to "j", 'щ' to "sc", 'ъ' to "", 'ы' to "y",
        'ь' to "", 'э' to "e", 'ю' to "ju", 'я' to "ja",
        'ѓ' to "gj", 'ќ' to "kj", 'ѕ' to "dz",
    )

    private val combiningMarksRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val whitespaceRegex = Regex("\\s+")

    fun normalize(input: String): String {
        if (input.isBlank()) return ""

        val lower = input.lowercase(Locale.ROOT)
        val transliterated = buildString(lower.length) {
            for (ch in lower) {
                when (ch) {
                    'đ' -> append("dj")
                    else -> {
                        val mapped = cyrillicMap[ch]
                        if (mapped != null) append(mapped) else append(ch)
                    }
                }
            }
        }

        val decomposed = Normalizer.normalize(transliterated, Normalizer.Form.NFD)
        val withoutMarks = combiningMarksRegex.replace(decomposed, "")
        return whitespaceRegex.replace(withoutMarks.trim(), " ")
    }

    /**
     * Generates bounded diacritic/digraph search variants so typing plain 'd' matches 'đ'/'dj'
     * (e.g. "dorde" -> "djordje", "arandelovac" -> "arandjelovac") and vice versa.
     */
    fun expandDiacriticVariants(normalizedToken: String): List<String> {
        if (normalizedToken.isBlank()) return emptyList()
        val variants = ArrayList<String>(4)
        variants.add(normalizedToken)

        if (normalizedToken.contains("dj")) {
            val withoutJ = normalizedToken.replace("dj", "d")
            if (withoutJ !in variants) variants.add(withoutJ)
        }

        if (normalizedToken != "radio" && normalizedToken.contains('d') && variants.size < 4) {
            val sb = StringBuilder(normalizedToken.length + 4)
            var changed = false
            for (i in normalizedToken.indices) {
                val ch = normalizedToken[i]
                sb.append(ch)
                if (ch == 'd' && i + 1 < normalizedToken.length && normalizedToken[i + 1] != 'j' &&
                    normalizedToken[i + 1] in "aeiou"
                ) {
                    sb.append('j')
                    changed = true
                }
            }
            if (changed) {
                val expanded = sb.toString()
                if (expanded !in variants) variants.add(expanded)
            }
            if (variants.size < 4) {
                for (i in 0 until normalizedToken.length - 1) {
                    if (normalizedToken[i] == 'd' && normalizedToken[i + 1] != 'j' &&
                        normalizedToken[i + 1] in "aeiou"
                    ) {
                        val single = normalizedToken.substring(0, i + 1) + "j" + normalizedToken.substring(i + 1)
                        if (single !in variants) variants.add(single)
                        break
                    }
                }
            }
        }
        return variants
    }

    /** Sorts favorites according to all 5 user-selectable modes using true Serbian A–Š collation. */
    fun sortFavorites(
        favorites: List<FavoriteStation>,
        mode: FavoriteSortMode,
    ): List<FavoriteStation> {
        if (favorites.size <= 1) return favorites
        val srCollator = Collator.getInstance(Locale.forLanguageTag("sr-Latn-RS")).apply {
            strength = Collator.PRIMARY
        }
        return when (mode) {
            FavoriteSortMode.ADDED_NEWEST_FIRST -> favorites.sortedWith(
                compareByDescending<FavoriteStation> { it.addedAtUtc }.thenBy { it.sortOrder }
            )
            FavoriteSortMode.ADDED_OLDEST_FIRST -> favorites.sortedWith(
                compareBy<FavoriteStation> { it.addedAtUtc }.thenBy { it.sortOrder }
            )
            FavoriteSortMode.NAME_ASC -> favorites.sortedWith { a, b ->
                srCollator.compare(a.snapshotName, b.snapshotName)
            }
            FavoriteSortMode.NAME_DESC -> favorites.sortedWith { a, b ->
                srCollator.compare(b.snapshotName, a.snapshotName)
            }
            FavoriteSortMode.MANUAL -> favorites.sortedWith(
                compareBy<FavoriteStation> { it.sortOrder }.thenByDescending { it.addedAtUtc }
            )
        }
    }
}
