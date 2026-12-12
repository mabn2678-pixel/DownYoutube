package com.mohamed.mediaforge

import android.Manifest
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.mohamed.mediaforge.ui.locale.LocaleManager
import com.mohamed.mediaforge.ui.locale.LocalizedContextWrapper
import com.mohamed.mediaforge.ui.theme.AppLanguage
import com.mohamed.mediaforge.ui.theme.MediaForgeTheme
import com.mohamed.mediaforge.ui.theme.ThemeSettings
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OnboardingFlowRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun localizedContextWrapperPreservesActivityAndSupportsPermissionLauncherAndBackHandler() {
        var foundActivityViaUnwrap = false
        var arabicNavLabel = ""

        composeRule.setContent {
            MediaForgeTheme(
                settings = ThemeSettings(language = AppLanguage.ARABIC),
                updateSystemBars = false
            ) {
                val ctx = LocalContext.current
                assertTrue(ctx is LocalizedContextWrapper)
                var current: android.content.Context? = ctx
                while (current is ContextWrapper) {
                    if (current is ComponentActivity) {
                        foundActivityViaUnwrap = true
                        break
                    }
                    current = current.baseContext
                }

                // This is what previously crashed on Onboarding Step 4!
                val launcher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) {}
                checkNotNull(launcher)

                // This is what runs in MainScreen & PlaylistDownloaderScreen!
                BackHandler(enabled = true) {}

                arabicNavLabel = stringResource(R.string.onboarding_perm_title)
                Text(text = arabicNavLabel)
            }
        }

        composeRule.waitForIdle()
        assertTrue("LocalizedContextWrapper must preserve Activity baseContext", foundActivityViaUnwrap)
        assertTrue("Arabic localized string should resolve", arabicNavLabel.isNotBlank())
        composeRule.onNodeWithText(arabicNavLabel).assertIsDisplayed()

        // Verify direct LocaleManager helper also returns a ContextWrapper around the base context
        val wrappedEn = LocaleManager.createLocalizedContext(composeRule.activity, AppLanguage.ENGLISH)
        assertTrue(wrappedEn is LocalizedContextWrapper)
        assertTrue((wrappedEn as ContextWrapper).baseContext === composeRule.activity)
    }
}
