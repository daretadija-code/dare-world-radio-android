// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.domain.catalog

import com.dareworldradio.android.domain.model.FacetItem
import java.text.Collator
import java.util.Locale

/**
 * Organizes the existing Countries menu identically to Dare World Radio for Windows:
 * 1. First entry is the logical "XYU" group (with summed station count across the 6 XYU countries).
 * 2. Selecting "XYU" reveals the exact 6 countries in fixed order:
 *    1) Srbija (RS)
 *    2) Crna Gora (ME)
 *    3) Bosna i Hercegovina (BA)
 *    4) Slovenija (SI)
 *    5) Severna Makedonija (MK)
 *    6) Hrvatska (HR)
 * 3. All remaining countries of the world follow alphabetically without repeating the 6 XYU countries.
 */
object XyuCountryOrganizer {
    const val XYU_GROUP_KEY = "__XYU__"
    const val XYU_GROUP_LABEL = "XYU"

    val ORDERED_XYU_CODES: List<String> = listOf("RS", "ME", "BA", "SI", "MK", "HR")
    private val XYU_CODE_SET: Set<String> = ORDERED_XYU_CODES.toSet()

    /**
     * All Balkan countries for the restored XY / Balkan card:
     * 6 Ex-YU countries in exact order + Albania, Bulgaria, Greece, Romania.
     */
    val ORDERED_BALKAN_CODES: List<String> = listOf("RS", "ME", "BA", "SI", "MK", "HR", "AL", "BG", "GR", "RO")
    private val BALKAN_CODE_SET: Set<String> = ORDERED_BALKAN_CODES.toSet()

    private val COUNTRY_NAME_TO_XYU_CODE: Map<String, String> = mapOf(
        "serbia" to "RS",
        "srbija" to "RS",
        "montenegro" to "ME",
        "crna gora" to "ME",
        "bosnia and herzegovina" to "BA",
        "bosnia & herzegovina" to "BA",
        "bosna i hercegovina" to "BA",
        "slovenia" to "SI",
        "slovenija" to "SI",
        "north macedonia" to "MK",
        "macedonia" to "MK",
        "severna makedonija" to "MK",
        "croatia" to "HR",
        "hrvatska" to "HR",
    )

    private val COUNTRY_NAME_TO_BALKAN_CODE: Map<String, String> = COUNTRY_NAME_TO_XYU_CODE + mapOf(
        "albania" to "AL",
        "albanija" to "AL",
        "bulgaria" to "BG",
        "bugarska" to "BG",
        "greece" to "GR",
        "grčka" to "GR",
        "grcka" to "GR",
        "romania" to "RO",
        "rumunija" to "RO",
    )

    fun isBalkanCountryCode(code: String?): Boolean =
        !code.isNullOrBlank() && BALKAN_CODE_SET.contains(code.trim().uppercase(Locale.ROOT))

    fun resolveCountryCode(facet: FacetItem): String {
        val code = facet.countryCode.trim().uppercase(Locale.ROOT)
        if (code.length == 2) return code
        return COUNTRY_NAME_TO_XYU_CODE[facet.key.trim().lowercase(Locale.ROOT)]
            ?: COUNTRY_NAME_TO_XYU_CODE[facet.label.trim().lowercase(Locale.ROOT)]
            ?: ""
    }

    fun isXyuCountryCode(code: String?): Boolean =
        !code.isNullOrBlank() && XYU_CODE_SET.contains(code.trim().uppercase(Locale.ROOT))

    fun isXyuGroup(key: String?): Boolean =
        key != null && key.equals(XYU_GROUP_KEY, ignoreCase = true)

    fun buildPrimaryCountriesMenu(
        allCountries: List<FacetItem>,
        locale: Locale = Locale.getDefault(),
    ): List<FacetItem> {
        var xyuTotal = 0
        val rest = mutableListOf<FacetItem>()

        for (item in allCountries) {
            val code = resolveCountryCode(item)
            if (isXyuCountryCode(code)) {
                xyuTotal += item.count
            } else {
                rest.add(item)
            }
        }

        val collator = Collator.getInstance(locale).apply { strength = Collator.PRIMARY }
        rest.sortWith { a, b -> collator.compare(a.label, b.label) }

        val result = ArrayList<FacetItem>(rest.size + 1)
        if (xyuTotal > 0 || allCountries.isNotEmpty()) {
            result.add(
                FacetItem(
                    key = XYU_GROUP_KEY,
                    label = XYU_GROUP_LABEL,
                    count = xyuTotal,
                    countryCode = "",
                )
            )
        }
        result.addAll(rest)
        return result
    }

    /** Ex-YU country names per UI language, in [ORDERED_XYU_CODES] order: RS, ME, BA, SI, MK, HR. */
    private val XYU_NAMES: Map<String, List<String>> = mapOf(
        "sr-latn" to listOf("Srbija", "Crna Gora", "Bosna i Hercegovina", "Slovenija", "Severna Makedonija", "Hrvatska"),
        "sr-cyrl" to listOf("Србија", "Црна Гора", "Босна и Херцеговина", "Словенија", "Северна Македонија", "Хрватска"),
        "hr" to listOf("Srbija", "Crna Gora", "Bosna i Hercegovina", "Slovenija", "Sjeverna Makedonija", "Hrvatska"),
        "bs" to listOf("Srbija", "Crna Gora", "Bosna i Hercegovina", "Slovenija", "Sjeverna Makedonija", "Hrvatska"),
        "mk" to listOf("Србија", "Црна Гора", "Босна и Херцеговина", "Словенија", "Северна Македонија", "Хрватска"),
        "sl" to listOf("Srbija", "Črna gora", "Bosna in Hercegovina", "Slovenija", "Severna Makedonija", "Hrvaška"),
        "en" to listOf("Serbia", "Montenegro", "Bosnia and Herzegovina", "Slovenia", "North Macedonia", "Croatia"),
        "de" to listOf("Serbien", "Montenegro", "Bosnien und Herzegowina", "Slowenien", "Nordmazedonien", "Kroatien"),
        "fr" to listOf("Serbie", "Monténégro", "Bosnie-Herzégovine", "Slovénie", "Macédoine du Nord", "Croatie"),
        "es" to listOf("Serbia", "Montenegro", "Bosnia y Herzegovina", "Eslovenia", "Macedonia del Norte", "Croacia"),
        "it" to listOf("Serbia", "Montenegro", "Bosnia ed Erzegovina", "Slovenia", "Macedonia del Nord", "Croazia"),
        "pt" to listOf("Sérvia", "Montenegro", "Bósnia e Herzegovina", "Eslovênia", "Macedônia do Norte", "Croácia"),
        "ru" to listOf("Сербия", "Черногория", "Босния и Герцеговина", "Словения", "Северная Македония", "Хорватия"),
        "pl" to listOf("Serbia", "Czarnogóra", "Bośnia i Hercegowina", "Słowenia", "Macedonia Północna", "Chorwacja"),
        "tr" to listOf("Sırbistan", "Karadağ", "Bosna-Hersek", "Slovenya", "Kuzey Makedonya", "Hırvatistan"),
        "sv" to listOf("Serbien", "Montenegro", "Bosnien och Hercegovina", "Slovenien", "Nordmakedonien", "Kroatien"),
        "nl" to listOf("Servië", "Montenegro", "Bosnië en Herzegovina", "Slovenië", "Noord-Macedonië", "Kroatië"),
        "cs" to listOf("Srbsko", "Černá Hora", "Bosna a Hercegovina", "Slovinsko", "Severní Makedonie", "Chorvatsko"),
        "hu" to listOf("Szerbia", "Montenegró", "Bosznia-Hercegovina", "Szlovénia", "Észak-Macedónia", "Horvátország"),
        "uk" to listOf("Сербія", "Чорногорія", "Боснія і Герцеговина", "Словенія", "Північна Македонія", "Хорватія"),
        "ar" to listOf("صربيا", "الجبل الأسود", "البوسنة والهرسك", "سلوفينيا", "مقدونيا الشمالية", "كرواتيا"),
        "zh" to listOf("塞尔维亚", "黑山", "波斯尼亚和黑塞哥维那", "斯洛文尼亚", "北马其顿", "克罗地亚"),
        "ja" to listOf("セルビア", "モンテネグロ", "ボスニア・ヘルツェゴビナ", "スロベニア", "北マケドニア", "クロアチア"),
    )

    private val EXTRA_BALKAN_NAMES: Map<String, Map<String, String>> = mapOf(
        "sr-latn" to mapOf("AL" to "Albanija", "BG" to "Bugarska", "GR" to "Grčka", "RO" to "Rumunija"),
        "sr-cyrl" to mapOf("AL" to "Албанија", "BG" to "Бугарска", "GR" to "Грчка", "RO" to "Румунија"),
        "hr" to mapOf("AL" to "Albanija", "BG" to "Bugarska", "GR" to "Grčka", "RO" to "Rumunjska"),
        "bs" to mapOf("AL" to "Albanija", "BG" to "Bugarska", "GR" to "Grčka", "RO" to "Rumunija"),
        "en" to mapOf("AL" to "Albania", "BG" to "Bulgaria", "GR" to "Greece", "RO" to "Romania"),
    )

    fun localizedBalkanDisplayName(code: String, languageTag: String = "sr-Latn"): String {
        val upper = code.trim().uppercase(Locale.ROOT)
        if (isXyuCountryCode(upper)) return localizedXyuDisplayName(upper, languageTag)
        val tag = languageTag.trim().lowercase(Locale.ROOT).replace('_', '-')
        val table = EXTRA_BALKAN_NAMES[tag]
            ?: when {
                tag.startsWith("sr") && tag.contains("cyrl") -> EXTRA_BALKAN_NAMES.getValue("sr-cyrl")
                tag.startsWith("sr") -> EXTRA_BALKAN_NAMES.getValue("sr-latn")
                else -> EXTRA_BALKAN_NAMES[tag.substringBefore('-')] ?: EXTRA_BALKAN_NAMES.getValue("en")
            }
        return table[upper] ?: upper
    }

    private fun xyuNamesFor(languageTag: String): List<String> {
        val tag = languageTag.trim().lowercase(Locale.ROOT).replace('_', '-')
        XYU_NAMES[tag]?.let { return it }
        return when {
            tag.startsWith("sr") && tag.contains("cyrl") -> XYU_NAMES.getValue("sr-cyrl")
            tag.startsWith("sr") -> XYU_NAMES.getValue("sr-latn")
            else -> XYU_NAMES[tag.substringBefore('-')] ?: XYU_NAMES.getValue("en")
        }
    }

    fun localizedXyuDisplayName(code: String, languageTag: String = "sr-Latn"): String {
        val idx = ORDERED_XYU_CODES.indexOf(code.trim().uppercase(Locale.ROOT))
        if (idx < 0) return ""
        return xyuNamesFor(languageTag)[idx]
    }

    fun localizeCountryLabel(countryName: String, countryCode: String = "", languageTag: String = "sr-Latn"): String {
        val resolvedCode = countryCode.trim().uppercase(Locale.ROOT).takeIf { it.length == 2 }
            ?: COUNTRY_NAME_TO_XYU_CODE[countryName.trim().lowercase(Locale.ROOT)]
            ?: ""
        if (isXyuCountryCode(resolvedCode)) {
            val localized = localizedXyuDisplayName(resolvedCode, languageTag)
            if (localized.isNotEmpty()) return localized
        }
        return countryName
    }

    fun buildXyuSubCountries(
        allCountries: List<FacetItem>,
        languageTag: String = "sr-Latn",
    ): List<FacetItem> {
        val byCode = LinkedHashMap<String, FacetItem>(6)
        for (item in allCountries) {
            val code = resolveCountryCode(item)
            if (!isXyuCountryCode(code)) continue
            val displayLabel = localizedXyuDisplayName(code, languageTag).ifBlank { item.label }
            val existing = byCode[code]
            if (existing != null) {
                byCode[code] = existing.copy(count = existing.count + item.count, label = displayLabel)
            } else {
                byCode[code] = item.copy(label = displayLabel, countryCode = code)
            }
        }

        return ORDERED_XYU_CODES.mapNotNull { code -> byCode[code] }
    }

    /**
     * Builds all 10 Balkan countries (6 Ex-YU first in exact order, followed by AL, BG, GR, RO)
     * for the restored XY / Balkan card.
     */
    fun buildBalkanSubCountries(
        allCountries: List<FacetItem>,
        languageTag: String = "sr-Latn",
    ): List<FacetItem> {
        val byCode = LinkedHashMap<String, FacetItem>(10)
        for (item in allCountries) {
            val rawCode = item.countryCode.trim().uppercase(Locale.ROOT)
            val code = if (rawCode.length == 2) {
                rawCode
            } else {
                COUNTRY_NAME_TO_BALKAN_CODE[item.key.trim().lowercase(Locale.ROOT)]
                    ?: COUNTRY_NAME_TO_BALKAN_CODE[item.label.trim().lowercase(Locale.ROOT)]
                    ?: ""
            }
            if (!isBalkanCountryCode(code)) continue
            val displayLabel = localizedBalkanDisplayName(code, languageTag).ifBlank { item.label }
            val existing = byCode[code]
            if (existing != null) {
                byCode[code] = existing.copy(count = existing.count + item.count, label = displayLabel)
            } else {
                byCode[code] = item.copy(label = displayLabel, countryCode = code)
            }
        }
        return ORDERED_BALKAN_CODES.mapNotNull { code -> byCode[code] }
    }
}
