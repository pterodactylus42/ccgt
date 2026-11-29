package de.fff.ccgt

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppSmokeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun launchesAndOpensSettings() {
        val appName = composeRule.activity.getString(R.string.app_name)
        val settingsTitle = composeRule.activity.getString(R.string.settings_title)
        val referencePitch = composeRule.activity.getString(R.string.settings_reference_pitch)
        val noiseAttenuation = composeRule.activity.getString(R.string.settings_noise_attenuation)
        val done = composeRule.activity.getString(R.string.action_done)

        composeRule.onNodeWithText(appName).assertIsDisplayed()

        composeRule
            .onNode(hasClickAction() and hasText("A4", substring = true))
            .performClick()

        composeRule.onNodeWithText(settingsTitle).assertIsDisplayed()
        composeRule.onNodeWithText(referencePitch).assertExists()
        composeRule.onNodeWithText(noiseAttenuation).assertExists()

        composeRule.onNodeWithText(done).performClick()
        composeRule.onNodeWithText(settingsTitle).assertDoesNotExist()
    }
}
