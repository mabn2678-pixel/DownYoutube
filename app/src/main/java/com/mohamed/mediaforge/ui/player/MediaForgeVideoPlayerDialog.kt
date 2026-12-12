package com.mohamed.mediaforge.ui.player

import android.graphics.Typeface
import android.net.Uri
import android.util.TypedValue
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.mohamed.mediaforge.R
import com.mohamed.mediaforge.domain.model.VideoChapter
import com.mohamed.mediaforge.ui.theme.MonoDataStyle
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import java.io.File
import java.util.Locale

data class AudioTrackChoice(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val isSelected: Boolean,
    val group: Tracks.Group
)

/**
 * Full-featured Media3 ExoPlayer dialog supporting:
 * 1. Automatic sibling `.srt` discovery & loading matching the video filename.
 * 2. Live subtitle font size & color customization via CaptionStyleCompat.
 * 3. Multi-language embedded audio track switching (--audio-multistreams).
 * 4. Interactive video chapter navigation.
 */
@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaForgeVideoPlayerDialog(
    title: String,
    filePath: String,
    explicitSrtPath: String? = null,
    chapters: List<VideoChapter> = emptyList(),
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val mediaFile = remember(filePath) { File(filePath) }

    val discoveredSrts = remember(filePath, explicitSrtPath) {
        findMatchingSrtFiles(mediaFile, explicitSrtPath)
    }
    val resolvedChapters = remember(filePath, chapters) {
        chapters.ifEmpty { discoverSidecarChapters(mediaFile) }
    }

    var subtitleTextSizeSp by remember { mutableFloatStateOf(18f) }
    var subtitleColorArgb by remember { mutableIntStateOf(android.graphics.Color.WHITE) }
    var audioTracks by remember { mutableStateOf<List<AudioTrackChoice>>(emptyList()) }
    var selectedSrtIndex by remember { mutableIntStateOf(if (discoveredSrts.isNotEmpty()) 0 else -1) }
    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }

    val exoPlayer = remember(filePath, discoveredSrts) {
        ExoPlayer.Builder(context).build().apply {
            val subtitleConfigs = discoveredSrts.mapIndexed { index, srtFile ->
                val langCode = extractSrtLanguageCode(srtFile.name)
                MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(srtFile))
                    .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                    .setLanguage(langCode)
                    .setLabel(srtFile.name)
                    .setSelectionFlags(if (index == 0) C.SELECTION_FLAG_DEFAULT else 0)
                    .build()
            }
            val item = MediaItem.Builder()
                .setUri(Uri.fromFile(mediaFile))
                .setSubtitleConfigurations(subtitleConfigs)
                .build()
            setMediaItem(item)
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                val found = mutableListOf<AudioTrackChoice>()
                tracks.groups.forEachIndexed { gIdx, group ->
                    if (group.type == C.TRACK_TYPE_AUDIO) {
                        for (tIdx in 0 until group.length) {
                            val format = group.getTrackFormat(tIdx)
                            val lang = format.language?.uppercase(Locale.US) ?: "TRACK ${found.size + 1}"
                            val label = format.label?.takeIf { it.isNotBlank() } ?: lang
                            found += AudioTrackChoice(
                                groupIndex = gIdx,
                                trackIndex = tIdx,
                                label = label,
                                isSelected = group.isTrackSelected(tIdx),
                                group = group
                            )
                        }
                    }
                }
                audioTracks = found
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    fun applySubtitleStyle(view: PlayerView?) {
        view?.subtitleView?.apply {
            setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, subtitleTextSizeSp)
            setStyle(
                CaptionStyleCompat(
                    subtitleColorArgb,
                    android.graphics.Color.argb(165, 0, 0, 0),
                    android.graphics.Color.TRANSPARENT,
                    CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                    android.graphics.Color.BLACK,
                    Typeface.DEFAULT_BOLD
                )
            )
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
                .heightIn(max = 720.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("player_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.library_close_player)
                        )
                    }
                }

                // Video Surface
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = true
                            playerViewRef = this
                            applySubtitleStyle(this)
                        }
                    },
                    update = { view ->
                        playerViewRef = view
                        applySubtitleStyle(view)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .clip(RoundedCornerShape(16.dp))
                )

                // Separate .SRT Track & Style Controls
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Subtitles,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.player_subtitles_title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (discoveredSrts.isEmpty()) {
                            Text(
                                text = stringResource(R.string.player_no_srt_found),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = selectedSrtIndex == -1,
                                    onClick = {
                                        selectedSrtIndex = -1
                                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                            .buildUpon()
                                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                            .build()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    label = { Text(stringResource(R.string.sub_preset_none)) }
                                )
                                discoveredSrts.forEachIndexed { idx, srtFile ->
                                    FilterChip(
                                        selected = selectedSrtIndex == idx,
                                        onClick = {
                                            selectedSrtIndex = idx
                                            val textGroups = exoPlayer.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
                                            val builder = exoPlayer.trackSelectionParameters
                                                .buildUpon()
                                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                            textGroups.getOrNull(idx)?.let { grp ->
                                                builder.setOverrideForType(TrackSelectionOverride(grp.mediaTrackGroup, 0))
                                            }
                                            exoPlayer.trackSelectionParameters = builder.build()
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        label = { Text(srtFile.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    )
                                }
                            }
                        }

                        // Subtitle Font Size & Color Swatches
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(14f to "S", 18f to "M", 22f to "L", 28f to "XL").forEach { (sp, label) ->
                                    FilterChip(
                                        selected = subtitleTextSizeSp == sp,
                                        onClick = {
                                            subtitleTextSizeSp = sp
                                            applySubtitleStyle(playerViewRef)
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        label = { Text(label, style = MonoDataStyle) },
                                        modifier = Modifier.testTag("player_sub_size_$label")
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    Color.White,
                                    Color(0xFFFFEB3B),
                                    Color(0xFF00E5FF),
                                    Color(0xFF69F0AE)
                                ).forEach { swatch ->
                                    val argb = swatch.toArgb()
                                    val isChosen = subtitleColorArgb == argb
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(swatch)
                                            .clickable {
                                                subtitleColorArgb = argb
                                                applySubtitleStyle(playerViewRef)
                                            }
                                            .padding(2.dp)
                                    ) {
                                        if (isChosen) {
                                            Box(
                                                modifier = Modifier
                                                    .matchParentSize()
                                                    .clip(CircleShape)
                                                    .background(Color.Transparent)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Multi-Audio Track Switcher
                if (audioTracks.size > 1) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Audiotrack,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.player_audio_tracks_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                audioTracks.forEach { track ->
                                    FilterChip(
                                        selected = track.isSelected,
                                        onClick = {
                                            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                                .buildUpon()
                                                .setOverrideForType(
                                                    TrackSelectionOverride(
                                                        track.group.mediaTrackGroup,
                                                        track.trackIndex
                                                    )
                                                )
                                                .build()
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        label = { Text(track.label) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Chapters Navigator
                if (resolvedChapters.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Bookmarks,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.player_chapters_title, resolvedChapters.size),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                resolvedChapters.forEach { chapter ->
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            exoPlayer.seekTo((chapter.startSeconds * 1000.0).toLong())
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        label = {
                                            Text(
                                                text = "${formatChapterTime(chapter.startSeconds.toInt())} ${chapter.title}",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

fun findMatchingSrtFiles(mediaFile: File, explicitSrtPath: String? = null): List<File> {
    val results = linkedSetOf<File>()
    if (!explicitSrtPath.isNullOrBlank()) {
        val f = File(explicitSrtPath)
        if (f.exists() && f.isFile) results += f
    }
    val parent = mediaFile.parentFile ?: return results.toList()
    val baseName = mediaFile.nameWithoutExtension
    parent.listFiles()
        ?.filter { f ->
            f.isFile &&
                f.extension.equals("srt", ignoreCase = true) &&
                (f.nameWithoutExtension.equals(baseName, ignoreCase = true) ||
                    f.nameWithoutExtension.startsWith("$baseName.", ignoreCase = true))
        }
        ?.sortedBy { it.name }
        ?.forEach { results += it }
    return results.toList()
}

private fun extractSrtLanguageCode(filename: String): String {
    val parts = filename.removeSuffix(".srt").split('.')
    val candidate = parts.lastOrNull()?.lowercase(Locale.US).orEmpty()
    return if (candidate.length in 2..5) candidate else "und"
}

private fun discoverSidecarChapters(mediaFile: File): List<VideoChapter> {
    val parent = mediaFile.parentFile ?: return emptyList()
    val baseName = mediaFile.nameWithoutExtension
    val jsonFile = File(parent, "$baseName.info.json").takeIf { it.exists() }
        ?: File(parent, "$baseName.chapters.json").takeIf { it.exists() }
        ?: return emptyList()

    return runCatching {
        val raw = jsonFile.readText()
        val element = Json { ignoreUnknownKeys = true }.parseToJsonElement(raw)
        val arr = when (element) {
            is JsonArray -> element
            is JsonObject -> element["chapters"] as? JsonArray
            else -> null
        } ?: return emptyList()
        arr.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val title = (obj["title"] as? JsonPrimitive)?.content.orEmpty()
            if (title.isBlank()) return@mapNotNull null
            VideoChapter(
                title = title,
                startSeconds = (obj["start_time"] as? JsonPrimitive)?.doubleOrNull ?: 0.0,
                endSeconds = (obj["end_time"] as? JsonPrimitive)?.doubleOrNull ?: 0.0
            )
        }
    }.getOrDefault(emptyList())
}

private fun formatChapterTime(seconds: Int): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
