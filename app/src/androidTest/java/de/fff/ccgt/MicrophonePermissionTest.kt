package de.fff.ccgt

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import java.util.regex.Pattern
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MicrophonePermissionTest {

    private val permissionDialogPackage = Pattern.compile(
        ".*\\.(permissioncontroller|packageinstaller)$"
    )

    private val permissionAssumption = object : ExternalResource() {
        override fun before() {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            assumeFalse(
                "RECORD_AUDIO is already granted; uninstall the app to test the permission request.",
                context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
            )
        }
    }

    private val composeRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(permissionAssumption).around(composeRule)

    @After
    fun dismissPermissionDialog() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        if (device.hasObject(By.pkg(permissionDialogPackage))) {
            device.pressBack()
        }
    }

    @Test
    fun asksForMicrophonePermissionOnLaunch() {
        val permissionTitle = composeRule.activity.getString(R.string.permission_title)
        val allowButton = composeRule.activity.getString(R.string.permission_allow)

        composeRule.onNodeWithText(permissionTitle).assertIsDisplayed()
        composeRule.onNodeWithText(allowButton).performClick()

        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val permissionDialog = device.wait(
            Until.hasObject(By.pkg(permissionDialogPackage)),
            PERMISSION_DIALOG_TIMEOUT_MS
        )

        assertTrue("Expected the system microphone permission dialog", permissionDialog)
    }

    private companion object {
        const val PERMISSION_DIALOG_TIMEOUT_MS = 10_000L
    }
}
