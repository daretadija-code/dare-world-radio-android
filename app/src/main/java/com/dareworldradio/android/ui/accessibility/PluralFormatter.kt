// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.ui.accessibility

import java.util.Locale
import kotlin.math.abs

/**
 * Grammar-accurate pluralization helper (3.8.5) for all 15 UI languages, following CLDR rules:
 * - English, German, Spanish, Italian: one (1) / other
 * - French, Portuguese: one (0, 1) / other
 * - Serbian (Latin & Cyrillic), Croatian, Bosnian, Russian: one / few / other(many)
 * - Polish: one (1) / few (2–4, not 12–14) / many
 * - Macedonian: one (…1, not 11) / other
 * - Slovenian: one / two (dvojina) / few / other
 * - Turkish: nouns stay singular after numerals
 *
 * Slovenian rules (n = abs(count) % 100):
 * - n == 1      -> singular (1 postaja, 101 postaja)
 * - n == 2      -> dual / dvojina (2 postaji, 102 postaji)
 * - n in 3..4   -> few (3 postaje, 4 postaje, 103 postaje, 104 postaje)
 * - else        -> other (0, 5..100, 105.. -> 5 postaj, 6 postaj, 11 postaj, 12 postaj)
 *
 * Unknown languages fall back to English.
 */
object PluralFormatter {

    enum class PluralCategory { ONE, TWO, FEW, OTHER }

    private enum class Lang { EN, SR_LATN, SR_CYRL, HR, BS, MK, SL, RU, PL, DE, FR, ES, IT, PT, TR }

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

    private fun langOf(languageTag: String): Lang {
        val tag = languageTag.trim().lowercase(Locale.ROOT).replace('_', '-')
        val primary = tag.substringBefore('-')
        return when {
            primary == "sl" -> Lang.SL
            primary == "sr" && tag.contains("cyrl") -> Lang.SR_CYRL
            primary == "sr" || primary == "sh" || primary == "cnr" -> Lang.SR_LATN
            primary == "hr" -> Lang.HR
            primary == "bs" -> Lang.BS
            primary == "mk" -> Lang.MK
            primary == "ru" -> Lang.RU
            primary == "pl" -> Lang.PL
            primary == "de" -> Lang.DE
            primary == "fr" -> Lang.FR
            primary == "es" -> Lang.ES
            primary == "it" -> Lang.IT
            primary == "pt" -> Lang.PT
            primary == "tr" -> Lang.TR
            else -> Lang.EN
        }
    }

    /** Index into the per-language form list for [count]. */
    private fun formIndex(count: Int, lang: Lang): Int {
        val n = abs(count)
        return when (lang) {
            Lang.SL -> when (slovenianCategory(count)) {
                PluralCategory.ONE -> 0
                PluralCategory.TWO -> 1
                PluralCategory.FEW -> 2
                PluralCategory.OTHER -> 3
            }
            Lang.SR_LATN, Lang.SR_CYRL, Lang.HR, Lang.BS, Lang.RU -> when (serbianCategory(count)) {
                PluralCategory.ONE -> 0
                PluralCategory.FEW -> 1
                else -> 2
            }
            Lang.PL -> when {
                n == 1 -> 0
                n % 10 in 2..4 && n % 100 !in 12..14 -> 1
                else -> 2
            }
            Lang.MK -> if (n % 10 == 1 && n % 100 != 11) 0 else 1
            Lang.FR, Lang.PT -> if (n == 0 || n == 1) 0 else 1
            Lang.TR -> 0
            Lang.EN, Lang.DE, Lang.ES, Lang.IT -> if (n == 1) 0 else 1
        }
    }

    private fun format(count: Int, languageTag: String, forms: Map<Lang, List<String>>): String {
        val lang = langOf(languageTag)
        val list = forms[lang] ?: forms.getValue(Lang.EN)
        val template = list[formIndex(count, lang).coerceIn(0, list.size - 1)]
        return template.replace("%d", count.toString())
    }

    private val STATION_FORMS: Map<Lang, List<String>> = mapOf(
        Lang.EN to listOf("%d station", "%d stations"),
        Lang.SR_LATN to listOf("%d stanica", "%d stanice", "%d stanica"),
        Lang.SR_CYRL to listOf("%d станица", "%d станице", "%d станица"),
        Lang.HR to listOf("%d postaja", "%d postaje", "%d postaja"),
        Lang.BS to listOf("%d stanica", "%d stanice", "%d stanica"),
        Lang.MK to listOf("%d станица", "%d станици"),
        Lang.SL to listOf("%d postaja", "%d postaji", "%d postaje", "%d postaj"),
        Lang.RU to listOf("%d станция", "%d станции", "%d станций"),
        Lang.PL to listOf("%d stacja", "%d stacje", "%d stacji"),
        Lang.DE to listOf("%d Sender", "%d Sender"),
        Lang.FR to listOf("%d station", "%d stations"),
        Lang.ES to listOf("%d emisora", "%d emisoras"),
        Lang.IT to listOf("%d stazione", "%d stazioni"),
        Lang.PT to listOf("%d estação", "%d estações"),
        Lang.TR to listOf("%d istasyon"),
    )

    private val COUNTRY_FORMS: Map<Lang, List<String>> = mapOf(
        Lang.EN to listOf("%d country", "%d countries"),
        Lang.SR_LATN to listOf("%d država", "%d države", "%d država"),
        Lang.SR_CYRL to listOf("%d држава", "%d државе", "%d држава"),
        Lang.HR to listOf("%d država", "%d države", "%d država"),
        Lang.BS to listOf("%d država", "%d države", "%d država"),
        Lang.MK to listOf("%d држава", "%d држави"),
        Lang.SL to listOf("%d država", "%d državi", "%d države", "%d držav"),
        Lang.RU to listOf("%d страна", "%d страны", "%d стран"),
        Lang.PL to listOf("%d kraj", "%d kraje", "%d krajów"),
        Lang.DE to listOf("%d Land", "%d Länder"),
        Lang.FR to listOf("%d pays", "%d pays"),
        Lang.ES to listOf("%d país", "%d países"),
        Lang.IT to listOf("%d paese", "%d paesi"),
        Lang.PT to listOf("%d país", "%d países"),
        Lang.TR to listOf("%d ülke"),
    )

    private val CITY_FORMS: Map<Lang, List<String>> = mapOf(
        Lang.EN to listOf("%d city", "%d cities"),
        Lang.SR_LATN to listOf("%d grad", "%d grada", "%d gradova"),
        Lang.SR_CYRL to listOf("%d град", "%d града", "%d градова"),
        Lang.HR to listOf("%d grad", "%d grada", "%d gradova"),
        Lang.BS to listOf("%d grad", "%d grada", "%d gradova"),
        Lang.MK to listOf("%d град", "%d градови"),
        Lang.SL to listOf("%d mesto", "%d mesti", "%d mesta", "%d mest"),
        Lang.RU to listOf("%d город", "%d города", "%d городов"),
        Lang.PL to listOf("%d miasto", "%d miasta", "%d miast"),
        Lang.DE to listOf("%d Stadt", "%d Städte"),
        Lang.FR to listOf("%d ville", "%d villes"),
        Lang.ES to listOf("%d ciudad", "%d ciudades"),
        Lang.IT to listOf("%d città", "%d città"),
        Lang.PT to listOf("%d cidade", "%d cidades"),
        Lang.TR to listOf("%d şehir"),
    )

    private val FAVORITES_FORMS: Map<Lang, List<String>> = mapOf(
        Lang.EN to listOf("%d favorite station", "%d favorite stations"),
        Lang.SR_LATN to listOf("%d omiljena stanica", "%d omiljene stanice", "%d omiljenih stanica"),
        Lang.SR_CYRL to listOf("%d омиљена станица", "%d омиљене станице", "%d омиљених станица"),
        Lang.HR to listOf("%d omiljena postaja", "%d omiljene postaje", "%d omiljenih postaja"),
        Lang.BS to listOf("%d omiljena stanica", "%d omiljene stanice", "%d omiljenih stanica"),
        Lang.MK to listOf("%d омилена станица", "%d омилени станици"),
        Lang.SL to listOf("%d priljubljena postaja", "%d priljubljeni postaji", "%d priljubljene postaje", "%d priljubljenih postaj"),
        Lang.RU to listOf("%d избранная станция", "%d избранные станции", "%d избранных станций"),
        Lang.PL to listOf("%d ulubiona stacja", "%d ulubione stacje", "%d ulubionych stacji"),
        Lang.DE to listOf("%d Lieblingssender", "%d Lieblingssender"),
        Lang.FR to listOf("%d station favorite", "%d stations favorites"),
        Lang.ES to listOf("%d emisora favorita", "%d emisoras favoritas"),
        Lang.IT to listOf("%d stazione preferita", "%d stazioni preferite"),
        Lang.PT to listOf("%d estação favorita", "%d estações favoritas"),
        Lang.TR to listOf("%d favori istasyon"),
    )

    private val SEARCH_RESULT_FORMS: Map<Lang, List<String>> = mapOf(
        Lang.EN to listOf("%d radio station found", "%d radio stations found"),
        Lang.SR_LATN to listOf("Pronađena %d radio-stanica", "Pronađene %d radio-stanice", "Pronađeno %d radio-stanica"),
        Lang.SR_CYRL to listOf("Пронађена %d радио-станица", "Пронађене %d радио-станице", "Пронађено %d радио-станица"),
        Lang.HR to listOf("Pronađena %d radijska postaja", "Pronađene %d radijske postaje", "Pronađeno %d radijskih postaja"),
        Lang.BS to listOf("Pronađena %d radio-stanica", "Pronađene %d radio-stanice", "Pronađeno %d radio-stanica"),
        Lang.MK to listOf("Пронајдена %d радиостаница", "Пронајдени %d радиостаници"),
        Lang.SL to listOf("Najdena %d radijska postaja", "Najdeni %d radijski postaji", "Najdene %d radijske postaje", "Najdenih %d radijskih postaj"),
        Lang.RU to listOf("Найдена %d радиостанция", "Найдены %d радиостанции", "Найдено %d радиостанций"),
        Lang.PL to listOf("Znaleziono %d stację radiową", "Znaleziono %d stacje radiowe", "Znaleziono %d stacji radiowych"),
        Lang.DE to listOf("%d Radiosender gefunden", "%d Radiosender gefunden"),
        Lang.FR to listOf("%d station de radio trouvée", "%d stations de radio trouvées"),
        Lang.ES to listOf("%d emisora de radio encontrada", "%d emisoras de radio encontradas"),
        Lang.IT to listOf("%d stazione radio trovata", "%d stazioni radio trovate"),
        Lang.PT to listOf("%d estação de rádio encontrada", "%d estações de rádio encontradas"),
        Lang.TR to listOf("%d radyo istasyonu bulundu"),
    )

    private val VERSION_FORMS: Map<Lang, List<String>> = mapOf(
        Lang.EN to listOf("%d version", "%d versions"),
        Lang.SR_LATN to listOf("%d verzija", "%d verzije", "%d verzija"),
        Lang.SR_CYRL to listOf("%d верзија", "%d верзије", "%d верзија"),
        Lang.HR to listOf("%d verzija", "%d verzije", "%d verzija"),
        Lang.BS to listOf("%d verzija", "%d verzije", "%d verzija"),
        Lang.MK to listOf("%d верзија", "%d верзии"),
        Lang.SL to listOf("%d različica", "%d različici", "%d različice", "%d različic"),
        Lang.RU to listOf("%d версия", "%d версии", "%d версий"),
        Lang.PL to listOf("%d wersja", "%d wersje", "%d wersji"),
        Lang.DE to listOf("%d Version", "%d Versionen"),
        Lang.FR to listOf("%d version", "%d versions"),
        Lang.ES to listOf("%d versión", "%d versiones"),
        Lang.IT to listOf("%d versione", "%d versioni"),
        Lang.PT to listOf("%d versão", "%d versões"),
        Lang.TR to listOf("%d sürüm"),
    )

    fun formatStationCount(count: Int, languageTag: String): String = format(count, languageTag, STATION_FORMS)

    fun formatCountryCount(count: Int, languageTag: String): String = format(count, languageTag, COUNTRY_FORMS)

    fun formatCityCount(count: Int, languageTag: String): String = format(count, languageTag, CITY_FORMS)

    fun formatCatalogStatsSummary(stations: Int, countries: Int, cities: Int, languageTag: String): String =
        "${formatStationCount(stations, languageTag)} • ${formatCountryCount(countries, languageTag)} • ${formatCityCount(cities, languageTag)}"

    fun formatFavoritesCount(count: Int, languageTag: String): String = format(count, languageTag, FAVORITES_FORMS)

    fun formatSearchResultsCount(count: Int, languageTag: String): String = format(count, languageTag, SEARCH_RESULT_FORMS)

    fun formatVersionsCount(count: Int, languageTag: String): String = format(count, languageTag, VERSION_FORMS)
}
