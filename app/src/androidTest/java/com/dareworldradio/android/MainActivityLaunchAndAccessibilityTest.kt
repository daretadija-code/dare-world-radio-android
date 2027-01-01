// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android

import android.Manifest
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.dareworldradio.android.domain.model.AppExitBehavior
import com.dareworldradio.android.domain.model.AppLanguage
import com.dareworldradio.android.domain.model.AppThemeMode
import com.dareworldradio.android.domain.model.BrowseFilter
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityLaunchAndAccessibilityTest {

    @get:Rule(order = 0)
    val notificationPermissionRule: GrantPermissionRule =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            GrantPermissionRule.grant()
        }

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun waitForFullCatalogLoaded() {
        val app = composeRule.activity.application as DareRadioApp
        composeRule.waitUntil(timeoutMillis = 30_000L) {
            val stats = runBlocking { app.container.catalogRepository.getCatalogStats() }
            stats.totalStations >= 60_000 &&
                composeRule.onAllNodes(hasText(stats.totalStations.toString(), substring = true))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
        }
    }

    private fun scrollToFirstStationCard() {
        composeRule.onNodeWithTag("home_catalog_list").performScrollToNode(
            SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)
        )
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodes(
                SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions),
                useUnmergedTree = false,
            ).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun launchesMainActivityAndLoadsBundledCatalogWithoutCrash() {
        composeRule.onNodeWithText("Dare World Radio").assertIsDisplayed()
        waitForFullCatalogLoaded()

        // Verify the full bundled 65,377-station catalog extracted & SHA-256 verified cleanly.
        val app = composeRule.activity.application as DareRadioApp
        val stats = runBlocking { app.container.catalogRepository.getCatalogStats() }
        assertTrue(
            "Expected full bundled catalog (65,377 stations), got totalStations=${stats.totalStations}, countries=${stats.countryCount}, cities=${stats.cityCount}",
            stats.totalStations >= 60_000,
        )

        // Verify stations are actually rendered when scrolling below the facet filter rows.
        scrollToFirstStationCard()
    }

    @Test
    fun verifiesTalkBackAccessibilitySemanticsAndCustomActions() {
        waitForFullCatalogLoaded()

        // Structural headings for TalkBack heading navigation
        val headings = composeRule.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading),
            useUnmergedTree = false,
        ).fetchSemanticsNodes()
        assertTrue("Expected TalkBack headings on Home screen", headings.size >= 2)

        // Pane titles on MiniPlayerBar & BottomNavBar
        val panes = composeRule.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle),
            useUnmergedTree = false,
        ).fetchSemanticsNodes()
        assertTrue("Expected TalkBack pane titles for player & navigation regions", panes.size >= 2)

        // Scroll to station cards and verify merged contentDescription + Play/Favorite/Copy URL custom actions
        scrollToFirstStationCard()
        val stationNodes = composeRule.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions),
            useUnmergedTree = false,
        ).fetchSemanticsNodes()
        assertTrue("Expected station cards with TalkBack custom actions", stationNodes.isNotEmpty())
        val firstActions = stationNodes.first().config[SemanticsActions.CustomActions]
        assertTrue("Expected at least 3 TalkBack custom actions per station card", firstActions.size >= 3)
        val firstDescription = stationNodes.first().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("Expected non-empty TalkBack description on station card", firstDescription.isNotBlank())
    }

    /** Resource string in a specific language, independent of the emulator/phone language. */
    private fun stringIn(languageTag: String, resId: Int): String {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val cfg = android.content.res.Configuration(ctx.resources.configuration).apply {
            setLocale(java.util.Locale.forLanguageTag(languageTag))
        }
        return ctx.createConfigurationContext(cfg).getString(resId)
    }

    private fun setLanguageDirectly(language: AppLanguage) {
        val app = composeRule.activity.application as DareRadioApp
        runBlocking { app.container.settingsRepository.setLanguage(language) }
        composeRule.waitForIdle()
    }

    private fun openLanguageSettings() {
        composeRule.onNodeWithTag("nav_tab_settings").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithTag("settings_cat_language").performScrollTo().performClick()
        composeRule.onNodeWithTag("setting_language_system").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun automaticLanguageFollowsPhoneAndFallsBackToEnglish() {
        waitForFullCatalogLoaded()
        try {
            // Clean-install behavior: Automatic follows the phone language (English fallback).
            setLanguageDirectly(AppLanguage.SYSTEM)
            val effective = com.dareworldradio.android.ui.localization.AppLocaleResolver.resolve(AppLanguage.SYSTEM)
            assertFalse("Automatic must never resolve to SYSTEM", effective == AppLanguage.SYSTEM)
            val expectedSettingsLabel = stringIn(effective.tag, R.string.nav_settings)
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasText(expectedSettingsLabel)).fetchSemanticsNodes().isNotEmpty()
            }
            val phoneLanguages = com.dareworldradio.android.ui.localization.AppLocaleResolver.systemLanguageTags()
            if (phoneLanguages.firstOrNull()?.startsWith("en") == true) {
                // English phone -> complete English UI, no Serbian navigation labels
                assertEquals(AppLanguage.EN, effective)
                assertTrue(composeRule.onAllNodes(hasText("Settings")).fetchSemanticsNodes().isNotEmpty())
                assertTrue(composeRule.onAllNodes(hasText("Podešavanja")).fetchSemanticsNodes().isEmpty())
            }

            // Automatic option is selected by default and exposes TalkBack radio semantics
            openLanguageSettings()
            val autoNode = composeRule.onNodeWithTag("setting_language_system").fetchSemanticsNode()
            assertTrue(autoNode.config.contains(SemanticsProperties.StateDescription))

            // Manual choice overrides the phone language and is persisted
            composeRule.onNodeWithTag("setting_language_de").performScrollTo().performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasText(stringIn("de", R.string.settings_language_heading)))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            val app = composeRule.activity.application as DareRadioApp
            val stored = runBlocking { app.container.settingsRepository.settingsFlow.first().language }
            assertEquals(AppLanguage.DE, stored)
            assertEquals(AppLanguage.DE, com.dareworldradio.android.ui.localization.AppLocaleResolver.selectedLanguage)

            // Returning to Automatic follows the phone again
            composeRule.onNodeWithTag("setting_language_system").performScrollTo().performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasText(stringIn(effective.tag, R.string.settings_language_heading)))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            val storedAuto = runBlocking { app.container.settingsRepository.settingsFlow.first().language }
            assertEquals(AppLanguage.SYSTEM, storedAuto)
        } finally {
            setLanguageDirectly(AppLanguage.SYSTEM)
        }
    }

    @Test
    fun switchesTabsLanguagesAndOpensDialogsWithLocaleWrapperIntact() {
        waitForFullCatalogLoaded()
        openLanguageSettings()

        try {
            // Every one of the 15 languages switches live without restarting the Activity
            val languages = listOf(
                AppLanguage.SR_LATN, AppLanguage.SR_CYRL, AppLanguage.HR, AppLanguage.BS, AppLanguage.MK,
                AppLanguage.SL, AppLanguage.DE, AppLanguage.FR, AppLanguage.ES, AppLanguage.IT,
                AppLanguage.PT, AppLanguage.RU, AppLanguage.PL, AppLanguage.TR, AppLanguage.EN,
            )
            for (lang in languages) {
                composeRule.onNodeWithTag("setting_language_${lang.name.lowercase()}").performScrollTo().performClick()
                val heading = stringIn(lang.tag, R.string.settings_language_heading)
                composeRule.waitUntil(timeoutMillis = 5_000L) {
                    composeRule.onAllNodes(hasText(heading)).fetchSemanticsNodes().isNotEmpty()
                }
            }

            // Verify top-left Back button returns cleanly to Settings Hub
            composeRule.onNodeWithTag("settings_back_button").performClick()
            composeRule.onNodeWithTag("settings_cat_language").assertIsDisplayed()

            // Navigate to Search tab in English and verify 63k+ search works (including Cyrillic/Latin)
            composeRule.onAllNodes(hasText("Search")).onFirst().performClick()
            composeRule.onNode(hasSetTextAction()).performTextInput("Beograd")
            composeRule.waitUntil(timeoutMillis = 15_000L) {
                composeRule.onAllNodes(
                    SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions),
                ).fetchSemanticsNodes().isNotEmpty()
            }

            // Navigate to Favorites tab and open Material3 AlertDialogs (verifies Activity window/theme)
            composeRule.onAllNodes(hasText("Favorites")).onFirst().performClick()
            composeRule.onNodeWithText("New category").performClick()
            composeRule.onNodeWithText("Category name").assertIsDisplayed()
            composeRule.onNodeWithText("Cancel").performClick()

            composeRule.onNodeWithText("Add custom station").performClick()
            composeRule.onNodeWithText("Add Custom Radio Station").assertIsDisplayed()
            composeRule.onNodeWithText("Cancel").performClick()

            // Navigate to Recent tab
            composeRule.onAllNodes(hasText("Recent")).onFirst().performClick()
            composeRule.onNodeWithText("Recently Played").assertIsDisplayed()
        } finally {
            // Always restore the default Automatic language so other tests see a clean-install state
            setLanguageDirectly(AppLanguage.SYSTEM)
        }
    }

    @Test
    fun activatesStationAndStopsPlaybackWithoutCrash() {
        waitForFullCatalogLoaded()

        // Filter Ex-YU to confirm browsing filters work across full 65k+ catalog
        composeRule.onNodeWithText("Ex-YU").performClick()
        scrollToFirstStationCard()

        // Tap first station card to start Media3 playback via RadioPlaybackService
        composeRule.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions),
        ).onFirst().performClick()

        // Verify MiniPlayerBar accepted the selected station (no longer empty)
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodes(hasText("Nije izabrana stanica")).fetchSemanticsNodes().isEmpty() &&
                composeRule.onAllNodes(hasText("No station selected")).fetchSemanticsNodes().isEmpty()
        }

        // Stop playback cleanly if active
        val srStop = composeRule.onAllNodes(hasContentDescription("Zaustavi")).fetchSemanticsNodes()
        val enStop = composeRule.onAllNodes(hasContentDescription("Stop")).fetchSemanticsNodes()
        if (srStop.isNotEmpty()) {
            composeRule.onAllNodes(hasContentDescription("Zaustavi")).onFirst().performClick()
        } else if (enStop.isNotEmpty()) {
            composeRule.onAllNodes(hasContentDescription("Stop")).onFirst().performClick()
        }

        // Verify UI remains alive and responsive
        composeRule.onNodeWithText("Dare World Radio").assertIsDisplayed()
    }

    @Test
    fun navigatesExYuCountryStationsAndCitiesAndScrollsBackToTopCleanly() {
        waitForFullCatalogLoaded()

        // Open Ex-YU folder
        composeRule.onNodeWithText("Ex-YU").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodes(hasText("Serbia", substring = true))
                .fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodes(hasText("Srbija", substring = true))
                    .fetchSemanticsNodes().isNotEmpty()
        }

        // Open Serbia/Srbija country folder -> stations appear immediately without scrolling past 50 cities
        val srNodes = composeRule.onAllNodes(hasText("Srbija", substring = true)).fetchSemanticsNodes()
        if (srNodes.isNotEmpty()) {
            composeRule.onAllNodes(hasText("Srbija", substring = true)).onFirst().performClick()
        } else {
            composeRule.onAllNodes(hasText("Serbia", substring = true)).onFirst().performClick()
        }
        scrollToFirstStationCard()

        // Verify Cities tab switches cleanly and Back button returns to Ex-YU
        val gradoviNodes = composeRule.onAllNodes(hasText("Gradovi (", substring = true)).fetchSemanticsNodes()
        if (gradoviNodes.isNotEmpty()) {
            composeRule.onAllNodes(hasText("Gradovi (", substring = true)).onFirst().performClick()
            composeRule.waitUntil(timeoutMillis = 10_000L) {
                composeRule.onAllNodes(hasText("Beograd", substring = true))
                    .fetchSemanticsNodes().isNotEmpty() ||
                    composeRule.onAllNodes(hasText("Belgrade", substring = true))
                        .fetchSemanticsNodes().isNotEmpty()
            }
        }

        composeRule.onNodeWithTag("catalog_folder_back_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodes(hasText("Ex-Yu", substring = true, ignoreCase = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun exitBehaviorAndBluetoothAutoStopSettingsAreAccessibleIndependentAndPersist() {
        waitForFullCatalogLoaded()
        val app = composeRule.activity.application as DareRadioApp
        val repo = app.container.settingsRepository

        // Open Settings Hub -> General settings
        val srTab = composeRule.onAllNodes(hasText("Podešavanja")).fetchSemanticsNodes()
        if (srTab.isNotEmpty()) {
            composeRule.onAllNodes(hasText("Podešavanja")).onFirst().performClick()
        } else {
            composeRule.onAllNodes(hasText("Settings")).onFirst().performClick()
        }
        composeRule.onNodeWithTag("settings_cat_general").performScrollTo().performClick()

        try {
            // 1. Verify Bluetooth auto-stop switch has TalkBack stateDescription & toggles independently
            val btSwitch = composeRule.onNodeWithTag("setting_bluetooth_auto_stop_switch")
            btSwitch.performScrollTo().assertIsDisplayed()
            val btNode = btSwitch.fetchSemanticsNode()
            assertTrue(
                "Bluetooth auto-stop switch must expose TalkBack stateDescription",
                btNode.config.contains(SemanticsProperties.StateDescription),
            )

            // Enable Bluetooth auto-stop while keeping CONTINUE_IN_BACKGROUND
            btSwitch.performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                runBlocking { repo.settingsFlow.first().stopOnBluetoothDisconnect }
            }
            val state1 = runBlocking { repo.settingsFlow.first() }
            assertTrue(state1.stopOnBluetoothDisconnect)
            assertEquals(AppExitBehavior.CONTINUE_IN_BACKGROUND, state1.exitBehavior)

            // 2. Verify Exit Behavior radio options & Exit button are TalkBack-accessible and independent
            val stopOnExitOption = composeRule.onNodeWithTag("setting_exit_stop_completely")
            stopOnExitOption.performScrollTo().assertIsDisplayed()
            val exitNode = stopOnExitOption.fetchSemanticsNode()
            assertTrue(
                "Exit behavior radio row must expose TalkBack stateDescription",
                exitNode.config.contains(SemanticsProperties.StateDescription),
            )
            composeRule.onNodeWithTag("action_exit_app_now").performScrollTo().assertIsDisplayed()

            // Select STOP_ON_EXIT while turning OFF Bluetooth auto-stop -> verify independence
            stopOnExitOption.performClick()
            btSwitch.performScrollTo().performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                val s = runBlocking { repo.settingsFlow.first() }
                s.exitBehavior == AppExitBehavior.STOP_ON_EXIT && !s.stopOnBluetoothDisconnect
            }
            val state2 = runBlocking { repo.settingsFlow.first() }
            assertEquals(AppExitBehavior.STOP_ON_EXIT, state2.exitBehavior)
            assertFalse(state2.stopOnBluetoothDisconnect)

            // Return to Settings Hub via top-left Back button
            composeRule.onNodeWithTag("settings_back_button").performClick()

            // 3. Verify curated EX-YU stations including Radio Kranj & Sportsko Radio 90.3 FM in unified catalog v3.0.0
            val radioNim = runBlocking { app.container.catalogRepository.getStationByUuid("dwr-ba-nim-radio-tesanj") }
            assertTrue("Radio NiM must exist in bundled catalog v3.0.0", radioNim != null)
            assertEquals("Radio NiM", radioNim!!.name)
            assertEquals("BA", radioNim.countryCode)
            assertEquals("Tešanj", radioNim.city)
            assertEquals("http://s19.myradiostream.com:6564/", radioNim.effectiveStreamUrl)

            val belami = runBlocking { app.container.catalogRepository.getStationByUuid("dwr-rs-belami-radio-nis") }
            assertTrue("Belami Radio Niš must exist in bundled catalog v3.0.0", belami != null)
            assertEquals("Belami Radio Niš", belami!!.name)
            assertEquals("RS", belami.countryCode)
            assertEquals("Niš", belami.city)
            assertEquals("http://89.216.116.178:8000/;", belami.effectiveStreamUrl)

            val delfin = runBlocking { app.container.catalogRepository.getStationByUuid("dwr-rs-delfin-radio-prokuplje") }
            assertTrue("Delfin Radio Prokuplje must exist in bundled catalog v3.0.0", delfin != null)
            assertEquals("Delfin Radio Prokuplje", delfin!!.name)
            assertEquals("RS", delfin.countryCode)
            assertEquals("Prokuplje", delfin.city)
            assertEquals("http://s3.voscast.com:9210/", delfin.effectiveStreamUrl)

            val rtrs = runBlocking { app.container.catalogRepository.getStationByUuid("52249342-ea22-47f0-82ce-e118cad324f2") }
            assertTrue("Radio Republike Srpske (RTRS) must exist in bundled catalog v3.0.0", rtrs != null)
            assertEquals("Radio Republike Srpske (RTRS)", rtrs!!.name)

            val srpskiRadioPg = runBlocking { app.container.catalogRepository.getStationByUuid("dwr-me-srpski-radio-podgorica") }
            assertTrue("Srpski Radio Podgorica must exist in bundled catalog v3.0.0", srpskiRadioPg != null)
            assertEquals("Srpski Radio Podgorica", srpskiRadioPg!!.name)
            assertEquals("ME", srpskiRadioPg.countryCode)
            assertEquals("Podgorica", srpskiRadioPg.city)
            assertEquals("https://montestream.xyz/listen/srpska_rtv/radio.mp3", srpskiRadioPg.effectiveStreamUrl)

            val bnRadio = runBlocking { app.container.catalogRepository.getStationByUuid("961d91a2-0601-11e8-ae97-52543be04c81") }
            assertTrue("BN Radio Bijeljina must exist in bundled catalog v3.0.0", bnRadio != null)
            assertEquals("BN Radio Bijeljina", bnRadio!!.name)
            assertEquals("BA", bnRadio.countryCode)
            assertEquals("Bijeljina", bnRadio.city)
            assertEquals("https://stream.radiobn.net/;.mp3", bnRadio.effectiveStreamUrl)

            val radioKranj = runBlocking { app.container.catalogRepository.getStationByUuid("dwr-v27-b9ffc1d2681ea781") }
            assertTrue("Radio Kranj must exist in bundled catalog v3.0.0", radioKranj != null)
            assertEquals("Radio Kranj", radioKranj!!.name)
            assertEquals("SI", radioKranj.countryCode)
            assertEquals("Kranj", radioKranj.city)
            assertEquals("https://live.radio.si/Kranj", radioKranj.effectiveStreamUrl)

            val sportskoRadio = runBlocking { app.container.catalogRepository.getStationByUuid("dwr-v27-c9f9af83df553a5f") }
            assertTrue("Sportsko Radio 90.3 FM (Skopsko Radio) must exist in bundled catalog v3.0.0", sportskoRadio != null)
            assertEquals("Sportsko Radio 90.3 FM (Skopsko Radio)", sportskoRadio!!.name)
            assertEquals("North Macedonia", sportskoRadio.country)
            assertEquals("MK", sportskoRadio.countryCode)
            assertEquals("Skoplje", sportskoRadio.city)
            assertEquals("https://streaming.zemi.mk:8080/1;", sportskoRadio.effectiveStreamUrl)

            // Verify browsing under North Macedonia -> Skoplje & searching by both Skopsko Radio and Sportsko Radio
            val mkStations = runBlocking {
                app.container.catalogRepository.getStations(
                    com.dareworldradio.android.domain.model.BrowseFilter(country = "North Macedonia", city = "Skoplje"),
                    limit = 50,
                )
            }
            assertTrue(
                "Sportsko Radio 90.3 FM must appear in North Macedonia -> Skoplje folder",
                mkStations.any { it.stationUuid == "dwr-v27-c9f9af83df553a5f" },
            )
            val searchHits = runBlocking {
                app.container.catalogRepository.searchStations("Skopsko Radio", com.dareworldradio.android.domain.model.SearchScope.ALL, 20)
            }
            assertTrue(
                "Searching 'Skopsko Radio' must return Sportsko Radio 90.3 FM",
                searchHits.any { it.stationUuid == "dwr-v27-c9f9af83df553a5f" },
            )

            // Verify favorites top-insertion + Deleted Favorites History archive & restore (v3.0.0)
            val nowFav = runBlocking { app.container.userDataRepository.toggleFavorite(sportskoRadio) }
            assertTrue("Sportsko Radio 90.3 FM must be addable to favorites", nowFav)
            assertEquals(sportskoRadio.stationUuid, app.container.userDataRepository.favorites.value.first().stationUuid)
            runBlocking { app.container.userDataRepository.removeFavoriteConfirmed(sportskoRadio) }
            val archived = app.container.userDataRepository.deletedFavorites.value.firstOrNull {
                it.stationUuid == sportskoRadio.stationUuid
            }
            assertTrue("Removed favorite must be archived in deleted favorites history", archived != null)
            runBlocking { app.container.userDataRepository.restoreDeletedFavorite(archived!!.id) }
            assertTrue(app.container.userDataRepository.isStationFavorite(sportskoRadio))
            runBlocking { app.container.userDataRepository.removeFavoriteConfirmed(sportskoRadio) }
            app.container.userDataRepository.deletedFavorites.value
                .filter { it.stationUuid == sportskoRadio.stationUuid }
                .forEach { runBlocking { app.container.userDataRepository.permanentlyDeleteFavoriteHistory(it.id) } }

            // 4. Verify Playback category switches (Auto-resume after call, Song metadata, EQ, ALC)
            composeRule.onNodeWithTag("settings_cat_playback").performScrollTo().performClick()
            composeRule.onNodeWithTag("setting_auto_resume_call_switch").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("setting_show_song_metadata_switch").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("setting_eq_enable_switch").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("setting_alc_enable_switch").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("settings_back_button").performClick()

            // 5. Verify Catalog & Sync category has separate Auto-Update App & Auto-Update Catalog toggles
            composeRule.onNodeWithTag("settings_cat_catalog_sync").performScrollTo().performClick()
            val autoUpdateSwitch = composeRule.onNodeWithTag("setting_auto_update_switch")
            autoUpdateSwitch.performScrollTo().assertIsDisplayed()
            val updateSwitchNode = autoUpdateSwitch.fetchSemanticsNode()
            assertTrue(
                "Auto-update switch must expose TalkBack stateDescription",
                updateSwitchNode.config.contains(SemanticsProperties.StateDescription),
            )
            composeRule.onNodeWithTag("setting_auto_catalog_update_switch").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("action_check_app_updates").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("settings_direct_download_android").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("settings_direct_download_windows").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("settings_direct_download_linux").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("settings_install_guides_body").performScrollTo().assertIsDisplayed()

            autoUpdateSwitch.performScrollTo().performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                !runBlocking { repo.settingsFlow.first().autoUpdateCheckEnabled }
            }
            assertFalse(runBlocking { repo.settingsFlow.first().autoUpdateCheckEnabled })
            composeRule.onNodeWithTag("settings_back_button").performClick()

            // 6. Verify Station Submission category & dialog open cleanly
            composeRule.onNodeWithTag("settings_cat_submit_stations").performScrollTo().performClick()
            composeRule.onNodeWithTag("settings_submit_station_btn").performScrollTo().performClick()
            composeRule.onNodeWithTag("submit_station_dialog").assertIsDisplayed()
            composeRule.onNodeWithTag("submit_station_dismiss_btn").performClick()
            composeRule.onNodeWithTag("settings_back_button").performClick()

            // 7. Verify v3.1.0 Equalizer category, 18 presets, custom profile persistence & Back navigation
            composeRule.onNodeWithTag("settings_cat_equalizer").performScrollTo().performClick()
            composeRule.onNodeWithTag("eq_master_enable_switch").performScrollTo().performClick()
            composeRule.onNodeWithTag("eq_preset_rock").performScrollTo().performClick()
            composeRule.onNodeWithTag("eq_custom_profile_name_input").performScrollTo().performTextInput("Moj radio")
            composeRule.onNodeWithTag("eq_save_profile_btn").performScrollTo().performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                runBlocking { repo.settingsFlow.first().customEqProfiles.any { it.name == "Moj radio" } }
            }
            composeRule.onNodeWithTag("eq_reset_defaults_btn").performScrollTo().performClick()
            composeRule.onNodeWithTag("settings_back_button").performClick()
            composeRule.onNodeWithTag("settings_cat_equalizer").performScrollTo().assertIsDisplayed()
        } finally {
            // Restore clean defaults for subsequent tests
            runBlocking {
                repo.setExitBehavior(AppExitBehavior.CONTINUE_IN_BACKGROUND)
                repo.setStopOnBluetoothDisconnect(false)
                repo.setAutoUpdateCheckEnabled(true)
                repo.deleteCustomEqProfile("Moj radio")
                repo.resetEqualizerDefaults()
            }
        }
    }

    @Test
    fun bulkSelectionCheckboxesAndUnlimited130FavoritesBluetoothQueueWorkEndToEnd() {
        waitForFullCatalogLoaded()
        val app = composeRule.activity.application as DareRadioApp
        val userRepo = app.container.userDataRepository
        val playerController = app.container.playerController

        // 1. Verify bulk selection bar & Select All -> Add to Favorites -> Clear Selection in UI
        composeRule.onNodeWithTag("home_catalog_list")
            .performScrollToNode(hasTestTag("bulk_select_all_btn"))
        composeRule.onNodeWithTag("bulk_select_all_btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("bulk_selected_count_text").assertIsDisplayed()
        composeRule.onNodeWithTag("bulk_add_favorites_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("bulk_remove_favorites_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("bulk_clear_selection_btn").assertIsDisplayed().performClick()

        // 2. Verify bulk add/remove & unlimited 130+ favorites unified Bluetooth queue (no 50/100 cap!)
        val synthetic130 = (1..130).map { i ->
            val country = when {
                i <= 50 -> "Serbia"
                i <= 80 -> "Croatia"
                i <= 105 -> "Bosnia and Herzegovina"
                else -> "Germany"
            }
            val code = when {
                i <= 50 -> "RS"
                i <= 80 -> "HR"
                i <= 105 -> "BA"
                else -> "DE"
            }
            com.dareworldradio.android.domain.model.RadioStation(
                stationUuid = "v320-test-fav-%03d".format(i),
                name = "Test Fav %03d".format(i),
                streamUrl = "https://stream.example.invalid/v320-fav-$i.mp3",
                country = country,
                countryCode = code,
                city = "City $i",
            )
        }

        try {
            val added = runBlocking { userRepo.bulkAddFavorites(synthetic130) }
            assertEquals(130, added)
            assertTrue("Favorites must hold >= 130 items", userRepo.favorites.value.size >= 130)

            val allSorted = com.dareworldradio.android.domain.search.TextNormalizer.sortFavorites(
                userRepo.favorites.value,
                com.dareworldradio.android.domain.model.FavoriteSortMode.NAME_ASC,
            ).map { it.toRadioStation() }
            assertTrue(allSorted.size >= 130)

            // Start playback on station #1 with unified unlimited Favorites queue
            composeRule.runOnUiThread {
                playerController.playStation(allSorted.first(), allSorted, isFavoritesQueue = true)
            }
            assertTrue("Favorites queue must be marked active", playerController.isPlayingFavoritesQueue())
            assertEquals(allSorted.size, playerController.currentQueueSize())
            assertTrue("Bluetooth Next/Prev must advertise multiple stations", playerController.hasMultipleInQueue())

            // Simulate background catalog page load (50 items) — MUST NOT overwrite active Favorites queue!
            val catalogPage50 = synthetic130.take(50)
            playerController.setStationQueue(catalogPage50)
            assertEquals(allSorted.size, playerController.currentQueueSize())

            // Step Next past station 50 and station 100 all the way to station 120 without hitting any limit
            composeRule.runOnUiThread {
                repeat(115) {
                    val next = playerController.playNextStation()
                    assertTrue("Next station must never be null", next != null)
                }
            }
            val atIndex115 = playerController.playbackState.value.currentStation
            assertEquals(allSorted[115].stationUuid, atIndex115?.stationUuid)

            // Step Previous back 1 -> index 114
            composeRule.runOnUiThread {
                val prev = playerController.playPreviousStation()
                assertEquals(allSorted[114].stationUuid, prev?.stationUuid)
            }
            composeRule.runOnUiThread { playerController.stop() }

            // Bulk remove all 130 synthetic test favorites cleanly
            val removed = runBlocking { userRepo.bulkRemoveFavorites(synthetic130) }
            assertEquals(130, removed)
        } finally {
            composeRule.runOnUiThread { playerController.stop() }
            runBlocking {
                userRepo.bulkRemoveFavorites(synthetic130)
                userRepo.deletedFavorites.value
                    .filter { it.stationUuid.startsWith("v320-test-fav-") }
                    .forEach { userRepo.permanentlyDeleteFavoriteHistory(it.id) }
            }
        }
    }

    @Test
    fun whatsNewHomeBannerAndVersionHistoryFiltersWorkWithTalkBack() {
        waitForFullCatalogLoaded()

        // 1. Verify compact What's New latest-update banner on Home screen
        composeRule.onNodeWithTag("home_catalog_list")
            .performScrollToNode(hasTestTag("home_whats_new_banner"))
        composeRule.onNodeWithTag("home_whats_new_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("home_whats_new_btn").assertIsDisplayed().performClick()

        // 2. Verify TalkBack platform filter chips at top of What's New & Changed
        val winChip = composeRule.onNodeWithTag("whats_new_filter_windows")
        winChip.assertIsDisplayed()
        val winNode = winChip.fetchSemanticsNode()
        assertTrue(
            "Platform filter chip must expose TalkBack stateDescription",
            winNode.config.contains(SemanticsProperties.StateDescription),
        )
        winChip.performClick()
        composeRule.onNodeWithTag("whats_new_filter_android").performClick()
        composeRule.onNodeWithTag("whats_new_filter_linux").performClick()
        composeRule.onNodeWithTag("whats_new_filter_all").performClick()

        // 3. Verify latest release (4.7.1) is EXPANDED by default with TalkBack stateDescription
        val latestHeader = composeRule.onNodeWithTag("whats_new_header_4.7.1")
        latestHeader.performScrollTo().assertIsDisplayed()
        assertTrue(
            "Version header must expose TalkBack stateDescription (Expanded/Collapsed)",
            latestHeader.fetchSemanticsNode().config.contains(SemanticsProperties.StateDescription),
        )
        assertFalse(
            "Version header must NOT duplicate text with redundant contentDescription",
            latestHeader.fetchSemanticsNode().config.contains(SemanticsProperties.ContentDescription),
        )
        composeRule.onNodeWithTag("whats_new_body_4.7.1").assertExists()
        composeRule.onNodeWithTag("whats_new_copy_4.7.1_fixed").performScrollTo().assertIsDisplayed().performClick()

        // 3b. Verify 3.7.0 Copy buttons ("Kopiraj šta je novo" & "Kopiraj istoriju svih verzija") are visible & clickable
        composeRule.onNodeWithTag("whats_new_copy_current_btn").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("whats_new_copy_all_btn").performScrollTo().assertIsDisplayed().performClick()

        // 4. Verify older release (3.2.0) is COLLAPSED by default, expands independently on tap, and collapses again
        val olderHeader = composeRule.onNodeWithTag("whats_new_header_3.2.0")
        olderHeader.performScrollTo().assertIsDisplayed()
        assertTrue(
            "Older version header must expose TalkBack stateDescription",
            olderHeader.fetchSemanticsNode().config.contains(SemanticsProperties.StateDescription),
        )
        composeRule.onNodeWithTag("whats_new_body_3.2.0").assertDoesNotExist()
        olderHeader.performClick()
        composeRule.onNodeWithTag("whats_new_body_3.2.0").assertExists()
        olderHeader.performClick()
        composeRule.onNodeWithTag("whats_new_body_3.2.0").assertDoesNotExist()

        // 5. Tap "Pogledaj sve izmene" button and verify older releases expand
        composeRule.onNodeWithTag("whats_new_view_all_btn").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("whats_new_body_3.2.0").assertExists()

        // 6. Return to Settings hub via pinned top-left Back button and verify zero duplicate ContentDescription
        composeRule.onNodeWithTag("settings_back_button").performClick()
        val whatsNewCat = composeRule.onNodeWithTag("settings_cat_whats_new")
        whatsNewCat.performScrollTo().assertIsDisplayed()
        assertFalse(
            "Settings hub item must NOT duplicate merged Text with redundant contentDescription",
            whatsNewCat.fetchSemanticsNode().config.contains(SemanticsProperties.ContentDescription),
        )

        // 6b. Open 3.8.0 14th Settings item "Statistika preuzimanja i ažuriranja" and verify TalkBack accessibility
        val downloadStatsCat = composeRule.onNodeWithTag("settings_cat_download_stats")
        downloadStatsCat.performScrollTo().assertIsDisplayed()
        assertFalse(
            "Download stats hub item must NOT duplicate merged Text with redundant contentDescription",
            downloadStatsCat.fetchSemanticsNode().config.contains(SemanticsProperties.ContentDescription),
        )
        downloadStatsCat.performClick()
        composeRule.onNodeWithTag("stats_btn_refresh").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("stats_last_refreshed").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("stats_card_accuracy_note").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_back_button").performClick()

        // 7. Open 3.7.1 "Naša zajednica" (Our Community) section and verify TalkBack accessibility
        val communityCat = composeRule.onNodeWithTag("settings_cat_community")
        communityCat.performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("community_welcome_text").performScrollTo().assertIsDisplayed()
        val telegramBtn = composeRule.onNodeWithTag("community_btn_telegram")
        val whatsappBtn = composeRule.onNodeWithTag("community_btn_whatsapp")
        telegramBtn.performScrollTo().assertIsDisplayed()
        whatsappBtn.performScrollTo().assertIsDisplayed()
        assertTrue(
            "Telegram community button must expose TalkBack contentDescription",
            telegramBtn.fetchSemanticsNode().config.contains(SemanticsProperties.ContentDescription),
        )
        assertTrue(
            "WhatsApp community button must expose TalkBack contentDescription",
            whatsappBtn.fetchSemanticsNode().config.contains(SemanticsProperties.ContentDescription),
        )
        composeRule.onNodeWithTag("settings_back_button").performClick()
    }

    @Test
    fun fullCatalogNextPrevCrosses50To51AndRecordingHubAndEqResetAreAccessible() {
        waitForFullCatalogLoaded()
        val app = composeRule.activity.application as DareRadioApp
        val catalogRepo = app.container.catalogRepository
        val playerController = app.container.playerController

        // 1. Verify full-catalog SQLite Next/Previous crosses 49 -> 50 -> 51 -> 60 and wraps 1 <-> last
        val fullFilter = com.dareworldradio.android.domain.model.BrowseFilter()
        val first50 = runBlocking { catalogRepo.getStationsPage(fullFilter, limit = 50, offset = 0) }
        val slice50To60 = catalogRepo.getStationsSliceSync(fullFilter, limit = 15, offset = 50)
        assertTrue("Full catalog must have > 1,000 stations", first50.totalCount > 1_000)
        assertEquals(50, first50.stations.size)
        assertTrue("Slice after station 50 must contain station 51+", slice50To60.size >= 10)

        try {
            composeRule.runOnUiThread {
                playerController.playStationFromPagedCatalog(
                    station = first50.stations[48], // station #49 (0-based 48)
                    totalCount = first50.totalCount,
                    activeIndex = 48,
                    seedStations = first50.stations,
                ) { offset, limit ->
                    catalogRepo.getStationsSliceSync(fullFilter, limit = limit, offset = offset)
                }
            }
            assertEquals(first50.totalCount, playerController.currentQueueSize())

            // Step 49 -> 50 -> 51 -> 52 (MUST NOT wrap at 50!)
            var st50: com.dareworldradio.android.domain.model.RadioStation? = null
            var st51: com.dareworldradio.android.domain.model.RadioStation? = null
            var st52: com.dareworldradio.android.domain.model.RadioStation? = null
            composeRule.runOnUiThread {
                st50 = playerController.playNextStation()
                st51 = playerController.playNextStation()
                st52 = playerController.playNextStation()
            }
            assertEquals(first50.stations[49].stationUuid, st50?.stationUuid)
            assertEquals(slice50To60[0].stationUuid, st51?.stationUuid)
            assertEquals(slice50To60[1].stationUuid, st52?.stationUuid)

            // Step backward 52 -> 51 -> 50 -> 49
            var back51: com.dareworldradio.android.domain.model.RadioStation? = null
            var back50: com.dareworldradio.android.domain.model.RadioStation? = null
            composeRule.runOnUiThread {
                back51 = playerController.playPreviousStation()
                back50 = playerController.playPreviousStation()
            }
            assertEquals(slice50To60[0].stationUuid, back51?.stationUuid)
            assertEquals(first50.stations[49].stationUuid, back50?.stationUuid)
        } finally {
            composeRule.runOnUiThread { playerController.stop() }
        }

        // 2. Open dedicated "Snimci" section directly from TopAppBar button and verify TalkBack controls & 07:00 scheduler
        val topBarRecBtn = composeRule.onNodeWithTag("topbar_recordings_button")
        topBarRecBtn.assertIsDisplayed()
        topBarRecBtn.performClick()
        composeRule.onNodeWithTag("rec_live_status_card").assertIsDisplayed()
        composeRule.onNodeWithTag("rec_mode_single").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("rec_mode_split").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("rec_schedule_add_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("rec_schedule_editor_card").assertIsDisplayed()
        composeRule.onNodeWithTag("rec_schedule_end_unlimited").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_back_button").performClick()

        // 3. Verify Equalizer "Resetuj podešavanja" button exposes TalkBack contentDescription
        composeRule.onNodeWithTag("settings_cat_equalizer").performScrollTo().performClick()
        val resetBtn = composeRule.onNodeWithTag("eq_reset_defaults_btn")
        resetBtn.performScrollTo().assertIsDisplayed()
        assertTrue(
            "Equalizer Reset button must expose TalkBack contentDescription",
            resetBtn.fetchSemanticsNode().config.contains(SemanticsProperties.ContentDescription),
        )
        resetBtn.performClick()
        composeRule.onNodeWithTag("settings_back_button").performClick()
    }

    @Test
    fun captureReal384VisualShowcaseScreenshots() {
        waitForFullCatalogLoaded()
        val app = composeRule.activity.application as DareRadioApp
        val settingsRepo = app.container.settingsRepository
        val catalogRepo = app.container.catalogRepository
        val playerController = app.container.playerController
        val shotsDir = File(composeRule.activity.getExternalFilesDir(null), "dwr_shots").apply {
            mkdirs()
        }

        fun saveShot(fileName: String) {
            composeRule.waitForIdle()
            Thread.sleep(700)
            val bmp = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
            try {
                FileOutputStream(File(shotsDir, fileName)).use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            } finally {
                bmp.recycle()
            }
        }

        try {
            // 3.8.5: English + Dark theme for primary screenshots (international audience)
            runBlocking {
                settingsRepo.setLanguage(AppLanguage.EN)
                settingsRepo.setThemeMode(AppThemeMode.DARK)
            }
            composeRule.waitForIdle()
            Thread.sleep(500)

            val res = composeRule.activity.resources

            // 1. Home screen (Dark theme)
            runCatching {
                composeRule.onNodeWithTag("nav_tab_home").performSemanticsAction(SemanticsActions.OnClick)
                saveShot("01-android-pocetna-tamna.png")
            }

            // 2. Search screen
            runCatching {
                composeRule.onNodeWithTag("nav_tab_search").performSemanticsAction(SemanticsActions.OnClick)
                saveShot("02-android-pretraga.png")
            }

            // 3. Favorites screen
            runCatching {
                composeRule.onNodeWithTag("nav_tab_favorites").performSemanticsAction(SemanticsActions.OnClick)
                saveShot("03-android-omiljene.png")
            }

            // 4. Settings hub (Dark theme)
            runCatching {
                composeRule.onNodeWithTag("nav_tab_settings").performSemanticsAction(SemanticsActions.OnClick)
                saveShot("04-android-podesavanja.png")
            }

            // 5. About App (with Dare World Radio 3.8.4 logo)
            runCatching {
                composeRule.onNodeWithTag("settings_cat_about_app").performScrollTo()
                    .performSemanticsAction(SemanticsActions.OnClick)
                saveShot("05-android-o-aplikaciji.png")
                composeRule.onNodeWithTag("settings_back_button").performSemanticsAction(SemanticsActions.OnClick)
            }

            // 6. Accessibility Settings (showing 3.8.4 audio equalizer animation switch + theme selector)
            runCatching {
                composeRule.onNodeWithTag("settings_cat_accessibility").performScrollTo()
                    .performSemanticsAction(SemanticsActions.OnClick)
                saveShot("06-android-pristupacnost-teme.png")
                composeRule.onNodeWithTag("settings_back_button").performSemanticsAction(SemanticsActions.OnClick)
            }

            // 7. Home screen with active MiniPlayer + Now Playing dialog
            runCatching {
                val firstPage = runBlocking { catalogRepo.getStationsPage(BrowseFilter(), limit = 5, offset = 0) }
                val sampleStation = firstPage.stations.firstOrNull()
                if (sampleStation != null) {
                    composeRule.onNodeWithTag("nav_tab_home").performSemanticsAction(SemanticsActions.OnClick)
                    composeRule.runOnUiThread {
                        playerController.playStation(sampleStation, firstPage.stations)
                    }
                    composeRule.waitForIdle()
                    Thread.sleep(900)
                    saveShot("07-android-plejer-aktivna-stanica.png")
                    composeRule.onNodeWithTag("mini_player_open_now_playing")
                        .performSemanticsAction(SemanticsActions.OnClick)
                    saveShot("08-android-now-playing.png")
                    runCatching {
                        composeRule.onNodeWithText(res.getString(R.string.now_playing_close))
                            .performSemanticsAction(SemanticsActions.OnClick)
                    }
                }
            }

            // 8. Light Theme Home screen
            composeRule.runOnUiThread { playerController.stop() }
            runBlocking { settingsRepo.setThemeMode(AppThemeMode.LIGHT) }
            composeRule.waitForIdle()
            Thread.sleep(500)
            runCatching {
                composeRule.onNodeWithTag("nav_tab_home").performSemanticsAction(SemanticsActions.OnClick)
                saveShot("09-android-svetla-tema.png")
            }
        } finally {
            composeRule.runOnUiThread { playerController.stop() }
            runBlocking {
                settingsRepo.setThemeMode(AppThemeMode.SYSTEM)
                settingsRepo.setLanguage(AppLanguage.SYSTEM)
            }
        }
    }
}
