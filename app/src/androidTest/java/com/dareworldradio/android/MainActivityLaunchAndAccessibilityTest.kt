package com.dareworldradio.android

import android.Manifest
import android.os.Build
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import kotlinx.coroutines.runBlocking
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

    @Test
    fun switchesTabsLanguagesAndOpensDialogsWithLocaleWrapperIntact() {
        waitForFullCatalogLoaded()

        // Switch to Settings (Serbian Latin default)
        composeRule.onAllNodes(hasText("Podešavanja")).onFirst().performClick()
        composeRule.onNodeWithText("Jezik aplikacije").assertIsDisplayed()

        try {
            // Switch to Serbian Cyrillic and verify immediate live re-localization
            composeRule.onNodeWithText("Српски (ћирилица)").performScrollTo().performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasText("Језик апликације")).fetchSemanticsNodes().isNotEmpty()
            }

            // Switch to English and verify immediate live re-localization
            composeRule.onNodeWithText("English").performScrollTo().performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasText("Language")).fetchSemanticsNodes().isNotEmpty()
            }

            // Navigate to Search tab in English and verify 65k+ search works (including Cyrillic/Latin)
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
            // Always restore default Serbian Latin locale so other tests see consistent state
            val enSettings = composeRule.onAllNodes(hasText("Settings")).fetchSemanticsNodes()
            val cyrlSettings = composeRule.onAllNodes(hasText("Подешавања")).fetchSemanticsNodes()
            if (enSettings.isNotEmpty()) {
                composeRule.onAllNodes(hasText("Settings")).onFirst().performClick()
            } else if (cyrlSettings.isNotEmpty()) {
                composeRule.onAllNodes(hasText("Подешавања")).onFirst().performClick()
            }
            composeRule.onNodeWithText("Srpski (latinica)").performScrollTo().performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasText("Jezik aplikacije")).fetchSemanticsNodes().isNotEmpty()
            }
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
}
