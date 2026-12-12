package com.mohamed.mediaforge.ui.share

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mohamed.mediaforge.MainActivity
import com.mohamed.mediaforge.R
import com.mohamed.mediaforge.ui.locale.LocaleManager
import com.mohamed.mediaforge.ui.theme.MediaForgeTheme
import com.mohamed.mediaforge.ui.viewmodel.ForgeViewModel
import com.mohamed.mediaforge.ui.viewmodel.ThemeViewModel
import com.mohamed.mediaforge.util.TextAndUrlUtils
import dagger.hilt.android.AndroidEntryPoint

/**
 * Transparent floating Activity invoked when sharing from YouTube, YouTube Music, Spotify,
 * Tidal, Instagram, TikTok, Facebook, X, VK — or launched from the Glance Home Screen Widget
 * and Quick Settings Tile to instantly grab a copied link from the clipboard.
 */
@AndroidEntryPoint
class SharePopupActivity : AppCompatActivity() {

    private val themeViewModel: ThemeViewModel by viewModels()
    private val forgeViewModel: ForgeViewModel by viewModels()
    private val incomingUrlState = mutableStateOf<String?>(null)
    private var pendingClipboardRead = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        handleIntent(intent)

        setContent {
            val themeSettings by themeViewModel.themeSettings.collectAsStateWithLifecycle()
            val probeState by forgeViewModel.videoProbeState.collectAsStateWithLifecycle()
            val savedFolders by forgeViewModel.savedFolders.collectAsStateWithLifecycle()
            val targetUrl = incomingUrlState.value

            LaunchedEffect(themeSettings.language) {
                LocaleManager.applyApplicationLocale(themeSettings.language)
            }

            LaunchedEffect(targetUrl) {
                if (!targetUrl.isNullOrBlank()) {
                    forgeViewModel.probeVideo(targetUrl)
                }
            }

            MediaForgeTheme(settings = themeSettings) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { finish() }
                        ),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .navigationBarsPadding()
                            .padding(top = 48.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { /* consume backdrop click inside sheet */ }
                            )
                    ) {
                        YouTubeShareBottomSheetContent(
                            probeState = probeState,
                            defaultSaveFolder = themeSettings.defaultSaveFolder,
                            allowAv01 = themeSettings.allowAv01,
                            cookiesFilePath = themeSettings.cookiesFilePath,
                            savedFolders = savedFolders,
                            onSaveCustomFolder = forgeViewModel::addSavedFolder,
                            onOpenFullPlaylist = { playlistUrl ->
                                val openIntent = Intent(this@SharePopupActivity, MainActivity::class.java).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                    putExtra(MainActivity.EXTRA_OPEN_PLAYLIST_URL, playlistUrl)
                                }
                                startActivity(openIntent)
                                finish()
                            },
                            onStartDownload = { spec ->
                                forgeViewModel.enqueueDownload(spec)
                                finish()
                            },
                            onDismiss = { finish() }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && pendingClipboardRead) {
            pendingClipboardRead = false
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
            val extracted = TextAndUrlUtils.extractFirstUrl(clipText)
            if (!extracted.isNullOrBlank()) {
                incomingUrlState.value = extracted
            } else {
                Toast.makeText(this, getString(R.string.qs_tile_no_url_in_clipboard), Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    private fun handleIntent(intent: Intent?) {
        val fromClipboard = intent?.getBooleanExtra(EXTRA_FROM_CLIPBOARD, false) == true
        val extracted = extractIncomingUrl(intent)
        if (!extracted.isNullOrBlank()) {
            pendingClipboardRead = false
            incomingUrlState.value = extracted
        } else if (fromClipboard) {
            pendingClipboardRead = true
        }
    }

    private fun extractIncomingUrl(intent: Intent?): String? {
        if (intent == null) return null
        val raw = when (intent.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW -> intent.dataString
            else -> intent.getStringExtra(EXTRA_PREVIEW_URL)
        }
        return raw?.let { TextAndUrlUtils.extractFirstUrl(it) ?: it.trim() }
    }

    companion object {
        const val EXTRA_PREVIEW_URL = "extra_preview_url"
        const val EXTRA_FROM_CLIPBOARD = "extra_from_clipboard"
    }
}
