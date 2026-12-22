package com.example

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.auth.isFirebaseAvailable
import com.example.auth.resolveDefaultWebClientId
import com.example.util.StartupCrashLog
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 33, 34, 36])
class StartupCrashTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun coldStart_rendersWelcomeAndOpensAuthScreens() {
        composeRule.waitForIdle()
        assertNull("No startup crash should be recorded", StartupCrashLog.getLastCrash(composeRule.activity))

        val nodes = composeRule.onAllNodesWithText("Sauge").fetchSemanticsNodes()
        assertTrue("Expected WelcomeScreen to display Sauge, found ${nodes.size} nodes", nodes.isNotEmpty())

        composeRule.onNodeWithTag("welcome_start_button").performClick()
        composeRule.waitForIdle()
        val signUpNodes = composeRule.onAllNodesWithTag("auth_email_submit_button").fetchSemanticsNodes()
        assertTrue("Expected AuthScreen signup submit button", signUpNodes.isNotEmpty())

        composeRule.onNodeWithTag("auth_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("welcome_existing_account_button").performClick()
        composeRule.waitForIdle()
        val signInNodes = composeRule.onAllNodesWithTag("auth_email_submit_button").fetchSemanticsNodes()
        assertTrue("Expected AuthScreen signin submit button", signInNodes.isNotEmpty())

        assertTrue("Firebase should be initialized when google-services.json is present", isFirebaseAvailable(composeRule.activity))
        val clientId = resolveDefaultWebClientId(composeRule.activity)
        assertNotNull("default_web_client_id should resolve from google-services.json", clientId)
        assertFalse("default_web_client_id must not be blank", clientId.isNullOrBlank())
        val dbId = composeRule.activity.getString(R.string.firestore_database_id)
        assertFalse("firestore_database_id must not be blank", dbId.isBlank())
    }
}
