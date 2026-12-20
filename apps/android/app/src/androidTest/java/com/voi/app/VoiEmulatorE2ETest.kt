package com.voi.app

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class VoiEmulatorE2ETest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun resetLocalStateBeforeLaunch() {
            val ctx = InstrumentationRegistry.getInstrumentation().targetContext
            ctx.getSharedPreferences("com.voi.app.auth.secure", Context.MODE_PRIVATE).edit().clear().commit()
            ctx.getSharedPreferences("com.voi.app.auth.fallback", Context.MODE_PRIVATE).edit().clear().commit()
            File(ctx.filesDir, "datastore/voi_prefs.preferences_pb").delete()
        }
    }

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun fullLiveFlowFromOnboardingToUnifiedFeedDetailChatAndSettings() {
        // 1. Onboarding (3 slides -> Get started)
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithTag("onboarding_cta").fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithTag("login_screen").fetchSemanticsNodes().isNotEmpty()
        }

        if (composeRule.onAllNodesWithTag("onboarding_cta").fetchSemanticsNodes().isNotEmpty()) {
            repeat(3) {
                composeRule.onNodeWithTag("onboarding_cta").performClick()
                composeRule.waitForIdle()
            }
        }

        // 2. Sign in with seeded host account via dev login
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("login_screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("dev_email_input").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("dev_email_input").performTextInput("host@example.com")
        composeRule.onNodeWithTag("dev_name_input").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("dev_name_input").performTextInput("Host")
        composeRule.onNodeWithTag("dev_signin_btn").performScrollTo().performClick()

        // 3. Wait for unified feed (community listing at top + native session below)
        composeRule.waitUntil(timeoutMillis = 20_000) {
            composeRule.onAllNodesWithTag("community_card_atlas-community-1")
                .fetchSemanticsNodes().isNotEmpty()
        }

        // 4. Open Community Detail & verify venue title renders cleanly
        composeRule.onNodeWithTag("community_card_atlas-community-1").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithText("CLB Cầu Lông Kỳ Hòa", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("home_feed").fetchSemanticsNodes().isNotEmpty()
        }

        // 5. Scroll unified LazyColumn to native session card & open Session Detail
        composeRule.onNodeWithTag("home_feed")
            .performScrollToNode(hasTestTag("session_card_seed-session-tuesday-night"))
        composeRule.onNodeWithTag("session_card_seed-session-tuesday-night").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("session_detail_screen").fetchSemanticsNodes().isNotEmpty()
        }

        // 6. Open Realtime Chat & send a live message via local API
        composeRule.onNodeWithTag("session_detail_chat_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("chat_screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("chat_input").performTextInput("Android live test ping!")
        composeRule.onNodeWithTag("chat_send_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithText("Android live test ping!").fetchSemanticsNodes().isNotEmpty()
        }

        // Navigate back to root tabs (Chat -> Session Detail -> Home)
        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("tab_tab_messages").fetchSemanticsNodes().isNotEmpty()
        }

        // 7. Walk through Messages, Alerts, Profile, and Settings (theme + language)
        composeRule.onNodeWithTag("tab_tab_messages").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("messages_screen").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("tab_tab_alerts").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("notifications_screen").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("tab_tab_profile").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("profile_screen").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("profile_settings_btn").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("settings_screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("theme_dark").performClick()
        composeRule.onNodeWithTag("lang_en").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lang_vi").performClick()
        composeRule.onNodeWithTag("theme_light").performClick()
    }
}
