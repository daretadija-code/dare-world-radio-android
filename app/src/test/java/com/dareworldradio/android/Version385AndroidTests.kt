// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only

package com.dareworldradio.android

import com.dareworldradio.android.domain.catalog.XyuCountryOrganizer
import com.dareworldradio.android.domain.model.AppLanguage
import com.dareworldradio.android.domain.model.AppSettings
import com.dareworldradio.android.domain.model.FacetItem
import com.dareworldradio.android.ui.accessibility.PluralFormatter
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 3.8.5 — complete international localization:
 * Automatic (phone language) default, English fallback, 15 languages, no Serbian leftovers in English.
 */
class Version385AndroidTests {

    private val newLocaleFolders = listOf(
        "values-hr", "values-bs", "values-mk", "values-de", "values-fr", "values-es",
        "values-it", "values-pt", "values-ru", "values-pl", "values-tr",
    )
    private val allLocaleFolders = listOf("values-b+sr+Latn", "values-b+sr+Cyrl", "values-sl") + newLocaleFolders

    @Test
    fun version385_metadataIsAligned() {
        val root = findRepoRoot()
        val versionJson = JSONObject(File(root, "version.json").readText())
        assertEquals("4.6.1", versionJson.getString("version"))
        assertEquals(40601, versionJson.getInt("androidVersionCode"))
        assertEquals("v4.6.1", versionJson.getString("releaseTag"))
        val history = JSONObject(File(root, "app/src/main/assets/catalog/version-history.json").readText())
        assertEquals("4.6.1", history.getString("latestVersion"))
    }

    @Test
    fun newInstallDefaultsToAutomaticNotSerbian() {
        assertEquals(AppLanguage.SYSTEM, AppSettings().language)
        assertEquals(AppLanguage.EN, AppLanguage.fromTag(null))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(""))
        assertEquals(AppLanguage.EN, AppLanguage.fromTag("xx-YY"))
        assertEquals(AppLanguage.EN, AppLanguage.FALLBACK)
        // Manual choices are persisted and restored exactly
        AppLanguage.manualLanguages.forEach { lang -> assertEquals(lang, AppLanguage.fromTag(lang.tag)) }
        assertEquals(27, AppLanguage.manualLanguages.size)
        assertFalse(AppLanguage.manualLanguages.contains(AppLanguage.SYSTEM))
    }

    @Test
    fun phoneLanguageResolvesToSupportedLanguageOrEnglish() {
        fun r(vararg tags: String) = AppLanguage.resolveFromLanguageTags(tags.toList())
        assertEquals(AppLanguage.EN, r("en-US"))
        assertEquals(AppLanguage.EN, r("en-GB"))
        assertEquals(AppLanguage.DE, r("de-DE"))
        assertEquals(AppLanguage.DE, r("de-AT"))
        assertEquals(AppLanguage.FR, r("fr-CA"))
        assertEquals(AppLanguage.ES, r("es-MX"))
        assertEquals(AppLanguage.IT, r("it-IT"))
        assertEquals(AppLanguage.PT, r("pt-BR"))
        assertEquals(AppLanguage.PT, r("pt-PT"))
        assertEquals(AppLanguage.RU, r("ru-RU"))
        assertEquals(AppLanguage.PL, r("pl-PL"))
        assertEquals(AppLanguage.TR, r("tr-TR"))
        assertEquals(AppLanguage.HR, r("hr-HR"))
        assertEquals(AppLanguage.BS, r("bs-BA"))
        assertEquals(AppLanguage.MK, r("mk-MK"))
        assertEquals(AppLanguage.SL, r("sl-SI"))
        assertEquals(AppLanguage.SR_LATN, r("sr-Latn-RS"))
        assertEquals(AppLanguage.SR_CYRL, r("sr-Cyrl-RS"))
        assertEquals(AppLanguage.SR_CYRL, r("sr-RS"))
        assertEquals(AppLanguage.SR_LATN, r("sr-ME"))
        // 4.3.5: Newly added languages resolve natively
        assertEquals(AppLanguage.JA, r("ja-JP"))
        assertEquals(AppLanguage.AR, r("ar-EG"))
        assertEquals(AppLanguage.ZH_CN, r("zh-Hans-CN"))
        assertEquals(AppLanguage.BG, r("bg-BG"))
        assertEquals(AppLanguage.RO, r("ro-RO"))
        assertEquals(AppLanguage.EL, r("el-GR"))
        assertEquals(AppLanguage.SQ, r("sq-AL"))
        // Unsupported phone languages fall back to English — never Serbian
        assertEquals(AppLanguage.EN, r("ko-KR"))
        assertEquals(AppLanguage.EN, r("fi-FI"))
        assertEquals(AppLanguage.EN, r("vi-VN"))
        assertEquals(AppLanguage.EN, r())
        // First supported language in the phone's ordered list wins
        assertEquals(AppLanguage.DE, r("ko-KR", "de-DE", "en-US"))
        assertEquals(AppLanguage.NL, r("nl-NL", "en-US", "sr-Latn-RS"))
        assertEquals(AppLanguage.SV, r("sv-SE", "en-US"))
    }

    @Test
    fun pluralsAreGrammaticalForNewLanguages() {
        assertEquals("1 station", PluralFormatter.formatStationCount(1, "en"))
        assertEquals("2 stations", PluralFormatter.formatStationCount(2, "en"))
        assertEquals("21 станция", PluralFormatter.formatStationCount(21, "ru"))
        assertEquals("3 станции", PluralFormatter.formatStationCount(3, "ru"))
        assertEquals("5 станций", PluralFormatter.formatStationCount(5, "ru"))
        assertEquals("1 stacja", PluralFormatter.formatStationCount(1, "pl"))
        assertEquals("22 stacje", PluralFormatter.formatStationCount(22, "pl"))
        assertEquals("12 stacji", PluralFormatter.formatStationCount(12, "pl"))
        assertEquals("0 station", PluralFormatter.formatStationCount(0, "fr"))
        assertEquals("2 stations", PluralFormatter.formatStationCount(2, "fr"))
        assertEquals("5 istasyon", PluralFormatter.formatStationCount(5, "tr"))
        assertEquals("1 Land", PluralFormatter.formatCountryCount(1, "de"))
        assertEquals("3 Länder", PluralFormatter.formatCountryCount(3, "de"))
        assertEquals("21 станица", PluralFormatter.formatStationCount(21, "mk"))
        assertEquals("2 станици", PluralFormatter.formatStationCount(2, "mk"))
        assertEquals("3 postaje", PluralFormatter.formatStationCount(3, "hr"))
        // Existing Serbian/Slovenian behavior is unchanged
        assertEquals("5 stanica", PluralFormatter.formatStationCount(5, "sr-Latn"))
        assertEquals("2 станице", PluralFormatter.formatStationCount(2, "sr-Cyrl"))
        assertEquals("2 postaji", PluralFormatter.formatStationCount(2, "sl"))
        // Unknown tag -> English
        assertEquals("7 stations", PluralFormatter.formatStationCount(7, "ja"))
    }

    @Test
    fun exYuCountryNamesFollowUiLanguage() {
        val raw = listOf(
            FacetItem(key = "Serbia", label = "Serbia", count = 700, countryCode = "RS"),
            FacetItem(key = "Croatia", label = "Croatia", count = 300, countryCode = "HR"),
        )
        assertEquals(listOf("Serbia", "Croatia"), XyuCountryOrganizer.buildXyuSubCountries(raw, "en").map { it.label })
        assertEquals(listOf("Serbien", "Kroatien"), XyuCountryOrganizer.buildXyuSubCountries(raw, "de").map { it.label })
        assertEquals(listOf("Srbija", "Hrvatska"), XyuCountryOrganizer.buildXyuSubCountries(raw, "sr-Latn").map { it.label })
        assertEquals(listOf("Србија", "Хрватска"), XyuCountryOrganizer.buildXyuSubCountries(raw, "sr-Cyrl").map { it.label })
    }

    @Test
    fun everyLocaleTranslatesEveryStringWithMatchingPlaceholders() {
        val root = findRepoRoot()
        val base = parseStrings(File(root, "app/src/main/res/values/strings.xml"), skipNonTranslatable = true)
        val placeholder = Regex("%\\d+\\$[sdf]")
        for (folder in allLocaleFolders) {
            val f = File(root, "app/src/main/res/$folder/strings.xml")
            assertTrue("Missing $folder/strings.xml", f.exists())
            val tr = parseStrings(f, skipNonTranslatable = false)
            val missing = base.keys - tr.keys
            assertTrue("$folder is missing ${missing.size} strings: ${missing.take(10)}", missing.isEmpty())
            for ((key, value) in base) {
                val expected = placeholder.findAll(value).map { it.value }.sorted().toList()
                val actual = placeholder.findAll(tr.getValue(key)).map { it.value }.sorted().toList()
                assertEquals("$folder/$key placeholders", expected, actual)
            }
        }
    }

    @Test
    fun englishBaseHasNoSerbianLeftovers() {
        val root = findRepoRoot()
        val base = parseStrings(File(root, "app/src/main/res/values/strings.xml"), skipNonTranslatable = true)
        val allowed = setOf("app_author", "app_about_summary", "about_author_bio", "license_dialog_summary", "language_sr_latn", "language_sr_cyrl", "language_sl", "language_cs")
        val serbianMarkers = Regex("[čćđšžČĆĐŠŽ]|\\b(stanica|stanice|podešavanja|omiljen\\w*|pretraga|jezik|greška|snimanje)\\b", RegexOption.IGNORE_CASE)
        for ((key, value) in base) {
            if (key in allowed) continue
            assertFalse("English string $key contains Serbian text: $value", serbianMarkers.containsMatchIn(value))
        }
    }

    @Test
    fun localeConfigListsAllLanguagesAndManifestUsesIt() {
        val root = findRepoRoot()
        val cfg = File(root, "app/src/main/res/xml/locales_config.xml").readText(Charsets.UTF_8)
        listOf("en", "sr-Latn", "sr-Cyrl", "hr", "bs", "mk", "sl", "de", "fr", "es", "it", "pt", "ru", "pl", "tr").forEach {
            assertTrue("locales_config missing $it", cfg.contains("android:name=\"$it\""))
        }
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText(Charsets.UTF_8)
        assertTrue(manifest.contains("android:localeConfig=\"@xml/locales_config\""))
    }

    private fun parseStrings(file: File, skipNonTranslatable: Boolean): Map<String, String> {
        val text = file.readText(Charsets.UTF_8)
        val re = Regex("<string name=\"([^\"]+)\"([^>]*)>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
        return re.findAll(text)
            .filterNot { skipNonTranslatable && it.groupValues[2].contains("translatable=\"false\"") }
            .associate { it.groupValues[1] to it.groupValues[3] }
    }

    private fun findRepoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").canonicalFile
        repeat(6) {
            if (File(dir, "version.json").exists() && File(dir, "app/src/main/res").exists()) {
                return dir
            }
            dir = dir.parentFile ?: return dir
        }
        return File(".")
    }
}
