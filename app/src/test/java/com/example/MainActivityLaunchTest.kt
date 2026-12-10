package com.example

import android.content.Intent
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityLaunchTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private fun waitForTag(tag: String, timeoutMs: Long = 10_000L) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()) {
            if (System.currentTimeMillis() > deadline) {
                throw AssertionError(
                    "Timed out waiting for tag '$tag'. Tree:\n" +
                        runCatching { composeRule.onRoot().printToString() }.getOrDefault("<no root>")
                )
            }
            ShadowLooper.idleMainLooper()
            composeRule.mainClock.advanceTimeBy(300L)
            composeRule.waitForIdle()
            Thread.sleep(40L)
        }
    }

    @Test
    fun `cold start navigates splash through onboarding to home all themes all tabs pdf maker and editor`() {
        val app = ApplicationProvider.getApplicationContext<SaWLimApp>()
        runBlocking {
            app.container.preferences.setOnboardingDone(false)
            app.container.preferences.setThemeMode(AppThemeMode.LIGHT)
            app.container.preferences.setBrowseRootUri(null)
            app.container.preferences.setPermissionPromptDismissed(false)
        }

        ActivityScenario.launch(MainActivity::class.java).use {
            waitForTag("onboarding_next_button")

            // Onboarding 1 -> Next -> Onboarding 2 -> Get Started -> Allow Access
            composeRule.onNodeWithTag("onboarding_next_button").performScrollTo().performClick()
            waitForTag("onboarding_get_started_button")
            composeRule.onNodeWithTag("onboarding_get_started_button").performScrollTo().performClick()
            waitForTag("not_now_button")

            // Allow Access -> Not Now -> All Set -> Let's Go -> Home
            composeRule.onNodeWithTag("not_now_button").performScrollTo().performClick()
            waitForTag("all_set_lets_go_button")
            composeRule.onNodeWithTag("all_set_lets_go_button").performScrollTo().performClick()

            // Auto-read PDF & Required Permissions dialog appears proactively after onboarding
            waitForTag("auto_read_permission_dialog")
            composeRule.onNodeWithTag("dialog_allow_all_btn").assertIsDisplayed()
            composeRule.onNodeWithTag("dialog_allow_downloads_btn").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("dialog_not_now_btn").performClick()

            waitForTag("home_greeting_title")
            composeRule.onNodeWithTag("home_greeting_title").assertIsDisplayed()
            composeRule.onNodeWithTag("home_grant_folder_card").assertIsDisplayed()

            // Cycle through Light -> Dark -> Soft Neumorphic themes on Home
            composeRule.onNodeWithTag("home_theme_badge").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("home_theme_badge").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("home_theme_badge").performClick()
            composeRule.waitForIdle()

            // Visit Files, Bookmarks, and Settings (including Permissions sheet)
            composeRule.onNodeWithTag("nav_tab_files").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("nav_tab_bookmarks").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("nav_tab_settings").performClick()
            waitForTag("settings_permissions_row")
            composeRule.onNodeWithTag("settings_permissions_row").performScrollTo().performClick()
            waitForTag("permissions_sheet_content")
            composeRule.onNodeWithTag("permissions_allow_all_btn").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("permissions_allow_notifications_btn").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("permissions_allow_downloads_btn").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("permissions_system_settings_btn").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("permissions_sheet_close_btn").performScrollTo().performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("nav_tab_tools").performClick()
            waitForTag("tools_pdf_maker_card")

            // Open PDF Maker -> Create & Edit in ProEditor
            composeRule.onNodeWithTag("tools_pdf_maker_card").performClick()
            waitForTag("maker_create_edit_button")
            composeRule.onNodeWithTag("maker_create_edit_button").performClick()

            waitForTag("editor_back_button", timeoutMs = 15_000L)
            composeRule.onNodeWithTag("editor_save_button").assertIsDisplayed()
        }
    }

    @Test
    fun `returning user starts on splash and lands on home in soft neumorphic theme`() {
        val app = ApplicationProvider.getApplicationContext<SaWLimApp>()
        runBlocking {
            app.container.preferences.setOnboardingDone(true)
            app.container.preferences.setPermissionPromptDismissed(true)
            app.container.preferences.setThemeMode(AppThemeMode.SOFT_NEUMORPHIC)
        }

        ActivityScenario.launch(MainActivity::class.java).use {
            waitForTag("home_greeting_title")
            composeRule.onNodeWithTag("home_greeting_title").assertIsDisplayed()
        }
    }

    @Test
    fun `external ACTION_VIEW intent opens pdf directly without crashing`() {
        val app = ApplicationProvider.getApplicationContext<SaWLimApp>()
        val pdfUri = runBlocking {
            app.container.preferences.setOnboardingDone(true)
            app.container.pdfWriter.createBlankPdf("external_launch.pdf").getOrThrow()
        }

        val intent = Intent(app, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            setDataAndType(pdfUri, "application/pdf")
        }

        ActivityScenario.launch<MainActivity>(intent).use {
            waitForTag("viewer_back_button", timeoutMs = 12_000L)
            composeRule.onNodeWithTag("viewer_back_button").assertIsDisplayed()
        }
    }
}
