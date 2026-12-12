package com.mohamed.mediaforge

import android.app.PictureInPictureParams
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mohamed.mediaforge.domain.model.EngineInitState
import com.mohamed.mediaforge.ui.locale.LocaleManager
import com.mohamed.mediaforge.ui.navigation.MainScreen
import com.mohamed.mediaforge.ui.onboarding.AnimatedEngineSplash
import com.mohamed.mediaforge.ui.onboarding.OnboardingScreen
import com.mohamed.mediaforge.ui.theme.MediaForgeTheme
import com.mohamed.mediaforge.ui.viewmodel.ForgeViewModel
import com.mohamed.mediaforge.ui.viewmodel.ThemeViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private val themeViewModel: ThemeViewModel by viewModels()
    private val forgeViewModel: ForgeViewModel by viewModels()
    private val pendingPlaylistState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        pendingPlaylistState.value = intent?.getStringExtra(EXTRA_OPEN_PLAYLIST_URL)

        setContent {
            val themeSettings by themeViewModel.themeSettings.collectAsStateWithLifecycle()
            val engineInitState by forgeViewModel.engineInitState.collectAsStateWithLifecycle()
            var splashDismissed by remember { mutableStateOf(false) }

            LaunchedEffect(themeSettings.language) {
                LocaleManager.applyApplicationLocale(themeSettings.language)
            }

            // Show animated splash while native yt-dlp / FFmpeg initializes, with a smooth cap
            LaunchedEffect(engineInitState) {
                if (engineInitState is EngineInitState.Ready || engineInitState is EngineInitState.Error) {
                    delay(450)
                    splashDismissed = true
                }
            }
            LaunchedEffect(Unit) {
                delay(2_200)
                splashDismissed = true
            }

            MediaForgeTheme(settings = themeSettings) {
                val screenStage = when {
                    !splashDismissed -> 0
                    !themeSettings.onboardingCompleted -> 1
                    else -> 2
                }

                AnimatedContent(
                    targetState = screenStage,
                    label = "root_stage_transition"
                ) { stage ->
                    when (stage) {
                        0 -> AnimatedEngineSplash(engineInitState = engineInitState)
                        1 -> OnboardingScreen(
                            themeSettings = themeSettings,
                            themeViewModel = themeViewModel,
                            onComplete = { themeViewModel.setOnboardingCompleted(true) }
                        )
                        else -> Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                        ) {
                            MainScreen(
                                themeSettings = themeSettings,
                                themeViewModel = themeViewModel,
                                forgeViewModel = forgeViewModel,
                                pendingPlaylistUrl = pendingPlaylistState.value,
                                onPlaylistUrlConsumed = { pendingPlaylistState.value = null },
                                onEnterPip = ::requestPictureInPicture
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_OPEN_PLAYLIST_URL)?.let { url ->
            pendingPlaylistState.value = url
        }
    }

    fun requestPictureInPicture(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        return runCatching {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        }.getOrDefault(false)
    }

    companion object {
        const val EXTRA_OPEN_PLAYLIST_URL = "extra_open_playlist_url"
    }
}
