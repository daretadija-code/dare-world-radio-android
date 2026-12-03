package com.dareworldradio.android.domain.search

import java.text.Normalizer
import java.util.Locale

/**
 * Normalizes station names and search queries so Cyrillic, Latin, and diacritic
 * variants match identically (e.g. "Београд" == "Beograd", "Čačak" == "cacak").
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
}
