package com.mohamed.mediaforge.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.Button
import androidx.glance.ButtonDefaults
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.mohamed.mediaforge.MainActivity
import com.mohamed.mediaforge.R
import com.mohamed.mediaforge.ui.share.SharePopupActivity

/**
 * Jetpack Glance Home Screen Widget styled with Material 3 GlanceTheme:
 * - Displays active download counter badge
 * - Quick button: "Paste & Download" (captures clipboard link in SharePopupActivity)
 * - Quick button: "Playlist" (opens PlaylistDownloaderScreen directly)
 */
class MediaForgeGlanceWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val prefs = currentState<Preferences>()
            val activeCount = prefs[KEY_ACTIVE_DOWNLOADS] ?: 0
            GlanceTheme {
                WidgetContent(context = context, activeCount = activeCount)
            }
        }
    }

    @Composable
    private fun WidgetContent(context: Context, activeCount: Int) {
        val pasteIntent = Intent(context, SharePopupActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(SharePopupActivity.EXTRA_FROM_CLIPBOARD, true)
        }
        val playlistIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_PLAYLIST_URL, "")
        }

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.surface)
                .cornerRadius(22.dp)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Top Row: App Name + Active Download Counter Pill
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = context.getString(R.string.app_name),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = GlanceModifier.defaultWeight()
                )
                Box(
                    modifier = GlanceModifier
                        .background(
                            if (activeCount > 0) GlanceTheme.colors.primaryContainer
                            else GlanceTheme.colors.surfaceVariant
                        )
                        .cornerRadius(12.dp)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = context.getString(R.string.widget_active_count, activeCount),
                        style = TextStyle(
                            color = if (activeCount > 0) GlanceTheme.colors.onPrimaryContainer
                            else GlanceTheme.colors.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }

            Spacer(modifier = GlanceModifier.height(12.dp))

            // Action Buttons Row: Paste & Download + Playlist
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    text = context.getString(R.string.widget_paste_download),
                    onClick = actionStartActivity(pasteIntent),
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = GlanceTheme.colors.primary,
                        contentColor = GlanceTheme.colors.onPrimary
                    ),
                    modifier = GlanceModifier
                        .defaultWeight()
                        .cornerRadius(14.dp)
                )
                Spacer(modifier = GlanceModifier.width(8.dp))
                Button(
                    text = context.getString(R.string.widget_playlist),
                    onClick = actionStartActivity(playlistIntent),
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = GlanceTheme.colors.secondaryContainer,
                        contentColor = GlanceTheme.colors.onSecondaryContainer
                    ),
                    modifier = GlanceModifier
                        .defaultWeight()
                        .cornerRadius(14.dp)
                )
            }
        }
    }

    companion object {
        private val KEY_ACTIVE_DOWNLOADS = intPreferencesKey("widget_active_downloads")

        suspend fun updateActiveCount(context: Context, activeCount: Int) {
            val manager = GlanceAppWidgetManager(context)
            val glanceIds = manager.getGlanceIds(MediaForgeGlanceWidget::class.java)
            glanceIds.forEach { glanceId ->
                updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                    prefs.toMutablePreferences().apply {
                        this[KEY_ACTIVE_DOWNLOADS] = activeCount
                    }
                }
                MediaForgeGlanceWidget().update(context, glanceId)
            }
        }
    }
}

class MediaForgeGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MediaForgeGlanceWidget()
}
