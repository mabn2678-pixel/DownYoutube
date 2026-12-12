package com.mohamed.mediaforge.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Environment
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mohamed.mediaforge.R
import com.mohamed.mediaforge.core.adblock.BuiltInFilterList
import com.mohamed.mediaforge.domain.model.EngineUpdateState
import com.mohamed.mediaforge.ui.locale.labelResId
import com.mohamed.mediaforge.ui.theme.AppLanguage
import com.mohamed.mediaforge.ui.theme.ArabicFontOption
import com.mohamed.mediaforge.ui.theme.ColorPalette
import com.mohamed.mediaforge.ui.theme.EmeraldLightPrimary
import com.mohamed.mediaforge.ui.theme.EmeraldLightSecondary
import com.mohamed.mediaforge.ui.theme.FontScaleOption
import com.mohamed.mediaforge.ui.theme.IndigoLightPrimary
import com.mohamed.mediaforge.ui.theme.IndigoLightSecondary
import com.mohamed.mediaforge.ui.theme.MonoDataStyle
import com.mohamed.mediaforge.ui.theme.RoseLightPrimary
import com.mohamed.mediaforge.ui.theme.RoseLightSecondary
import com.mohamed.mediaforge.ui.theme.SaveFolderOption
import com.mohamed.mediaforge.ui.theme.ThemeMode
import com.mohamed.mediaforge.ui.theme.ThemeSettings
import com.mohamed.mediaforge.ui.viewmodel.AdblockViewModel
import com.mohamed.mediaforge.ui.viewmodel.ForgeViewModel
import com.mohamed.mediaforge.ui.viewmodel.ThemeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsAndStudioScreen(
    forgeViewModel: ForgeViewModel,
    themeViewModel: ThemeViewModel,
    themeSettings: ThemeSettings,
    onOpenCookieManager: () -> Unit = {},
    onOpenLocalLibrary: () -> Unit = {},
    adblockViewModel: AdblockViewModel = hiltViewModel(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val updateState by forgeViewModel.engineUpdateState.collectAsStateWithLifecycle()
    val engineHealth by forgeViewModel.engineHealth.collectAsStateWithLifecycle()
    val adblockSettings by adblockViewModel.adblockSettings.collectAsStateWithLifecycle()
    val adblockStatus by adblockViewModel.adblockStatus.collectAsStateWithLifecycle()

    var cookiesDraft by remember(themeSettings.cookiesFilePath) { mutableStateOf(themeSettings.cookiesFilePath) }
    var customFolderDraft by remember(themeSettings.customFolderSubpath) { mutableStateOf(themeSettings.customFolderSubpath) }
    var customRulesDraft by remember(adblockSettings.customRules) { mutableStateOf(adblockSettings.customRules) }

    var subtitleFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var selectedSubtitleFile by remember { mutableStateOf<File?>(null) }
    var cleanedTranscript by remember { mutableStateOf("") }

    val copiedMsg = stringResource(R.string.studio_srt_copied)
    val rulesSavedMsg = stringResource(R.string.adblock_rules_saved)

    fun scanSubtitleFiles() {
        scope.launch {
            val found = withContext(Dispatchers.IO) {
                val roots = listOfNotNull(
                    context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                    context.getExternalFilesDir(Environment.DIRECTORY_MOVIES),
                    context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
                )
                roots.flatMap { root ->
                    root.walkTopDown()
                        .filter { it.isFile && (it.extension.equals("srt", true) || it.extension.equals("lrc", true)) }
                        .toList()
                }.sortedByDescending { it.lastModified() }.take(20)
            }
            subtitleFiles = found
            if (selectedSubtitleFile == null && found.isNotEmpty()) {
                selectedSubtitleFile = found.first()
            }
        }
    }

    LaunchedEffect(Unit) { scanSubtitleFiles() }

    LaunchedEffect(selectedSubtitleFile) {
        val file = selectedSubtitleFile
        cleanedTranscript = if (file != null && file.exists()) {
            withContext(Dispatchers.IO) { extractCleanSubtitleText(file) }
        } else {
            ""
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.studio_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.studio_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onOpenCookieManager,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("studio_open_cookie_manager_button")
                        ) {
                            Icon(imageVector = Icons.Filled.Cookie, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.cookies_manager_short_label),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        FilledTonalButton(
                            onClick = onOpenLocalLibrary,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("studio_open_local_library_button")
                        ) {
                            Icon(imageVector = Icons.Filled.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.local_library_short_label),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 0. Rust AdBlock Shield (brave/adblock-rust JNI)
            item {
                val formattedLastUpdated = remember(adblockStatus.lastUpdatedEpochMs, adblockSettings.lastUpdatedEpochMs) {
                    val ts = maxOf(adblockStatus.lastUpdatedEpochMs, adblockSettings.lastUpdatedEpochMs)
                    if (ts <= 0L) null
                    else SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(ts))
                }
                val ruleCount = maxOf(adblockStatus.activeRuleCount, adblockSettings.activeRuleCount)

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(
                                        text = stringResource(R.string.adblock_section_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = stringResource(R.string.adblock_section_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = adblockSettings.globalEnabled,
                                onCheckedChange = { adblockViewModel.setGlobalEnabled(it) },
                                modifier = Modifier.testTag("settings_adblock_global_switch")
                            )
                        }

                        // Stats Banner: active rules count + Native Rust badge + last updated timestamp
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.adblock_rules_count, ruleCount),
                                        style = MonoDataStyle,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = if (adblockStatus.isNativeRustActive) "Rust JNI" else "Kotlin Shield",
                                            style = MonoDataStyle,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = if (formattedLastUpdated != null) {
                                        stringResource(R.string.adblock_last_updated, formattedLastUpdated)
                                    } else {
                                        stringResource(R.string.adblock_never_updated)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Update Filters Now button
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                adblockViewModel.updateFiltersNow()
                            },
                            enabled = !adblockStatus.isUpdating,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_adblock_update_now_button")
                        ) {
                            if (adblockStatus.isUpdating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.adblock_updating))
                            } else {
                                Icon(imageVector = Icons.Filled.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.adblock_update_now),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (!adblockStatus.lastError.isNullOrBlank()) {
                            Text(
                                text = adblockStatus.lastError.orEmpty(),
                                style = MonoDataStyle,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        // 5 Built-In Filter Lists Switches
                        Text(
                            text = stringResource(R.string.adblock_lists_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            BuiltInFilterList.entries.forEach { filterList ->
                                val enabled = filterList.id in adblockSettings.enabledListIds
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = filterList.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Switch(
                                        checked = enabled,
                                        onCheckedChange = { adblockViewModel.toggleFilterList(filterList.id, it) },
                                        modifier = Modifier.testTag("settings_adblock_list_${filterList.id}")
                                    )
                                }
                            }
                        }

                        // Custom Filter Rules Input
                        Text(
                            text = stringResource(R.string.adblock_custom_rules_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedTextField(
                            value = customRulesDraft,
                            onValueChange = { customRulesDraft = it },
                            placeholder = { Text(stringResource(R.string.adblock_custom_rules_hint)) },
                            minLines = 3,
                            maxLines = 6,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_adblock_custom_rules_input")
                        )
                        FilledTonalButton(
                            onClick = {
                                adblockViewModel.saveCustomRules(customRulesDraft)
                                scope.launch { snackbarHostState.showSnackbar(rulesSavedMsg) }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_adblock_save_rules_button")
                        ) {
                            Text(
                                text = stringResource(R.string.adblock_save_rules),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // 1. Real Downloaded Subtitles Workbench (.srt / .lrc)
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Subtitles,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.studio_srt_workbench_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            OutlinedButton(
                                onClick = { scanSubtitleFiles() },
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("studio_scan_srt_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.studio_srt_refresh))
                            }
                        }

                        if (subtitleFiles.isEmpty()) {
                            Text(
                                text = stringResource(R.string.studio_srt_workbench_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                subtitleFiles.forEach { file ->
                                    FilterChip(
                                        selected = selectedSubtitleFile?.absolutePath == file.absolutePath,
                                        onClick = { selectedSubtitleFile = file },
                                        shape = RoundedCornerShape(14.dp),
                                        label = {
                                            Text(
                                                text = file.name,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                }
                            }
                            if (cleanedTranscript.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                ) {
                                    Text(
                                        text = cleanedTranscript.take(480),
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Subtitle Transcript", cleanedTranscript))
                                        scope.launch { snackbarHostState.showSnackbar(copiedMsg) }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.testTag("studio_copy_srt_button")
                                ) {
                                    Icon(imageVector = Icons.Filled.ContentCopy, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.studio_srt_copy_text))
                                }
                            }
                        }
                    }
                }
            }

            // 2. yt-dlp Core Update (NIGHTLY), AV01 Toggle, Cookies Path & Default Folder
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.studio_engine_card_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = engineHealth.ytDlpVersion,
                                style = MonoDataStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                forgeViewModel.updateYtDlpNightly()
                            },
                            enabled = updateState !is EngineUpdateState.Updating,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("studio_update_nightly_button")
                        ) {
                            if (updateState is EngineUpdateState.Updating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.studio_updating_nightly))
                            } else {
                                Icon(imageVector = Icons.Filled.SystemUpdate, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = when (val st = updateState) {
                                        is EngineUpdateState.Updated -> stringResource(R.string.studio_updated_nightly, st.version)
                                        is EngineUpdateState.AlreadyUpToDate -> stringResource(R.string.studio_up_to_date_nightly, st.version)
                                        else -> stringResource(R.string.studio_update_nightly)
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (updateState is EngineUpdateState.Failed) {
                            Text(
                                text = (updateState as EngineUpdateState.Failed).message,
                                style = MonoDataStyle,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        // AV01 Codec Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.studio_allow_av01_title),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(R.string.studio_allow_av01_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = themeSettings.allowAv01,
                                onCheckedChange = { themeViewModel.setAllowAv01(it) },
                                modifier = Modifier.testTag("studio_allow_av01_switch")
                            )
                        }

                        // Default Save Folder
                        Text(
                            text = stringResource(R.string.folder_section_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SaveFolderOption.entries.forEach { folder ->
                                FilterChip(
                                    selected = themeSettings.defaultSaveFolder == folder,
                                    onClick = { themeViewModel.setDefaultSaveFolder(folder) },
                                    shape = RoundedCornerShape(14.dp),
                                    label = { Text(stringResource(folder.labelResId())) }
                                )
                            }
                        }

                        if (themeSettings.defaultSaveFolder == SaveFolderOption.CUSTOM) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = customFolderDraft,
                                    onValueChange = { customFolderDraft = it },
                                    label = { Text(stringResource(R.string.studio_custom_folder_title)) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                FilledTonalButton(
                                    onClick = { themeViewModel.setCustomFolderSubpath(customFolderDraft) },
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text(stringResource(R.string.studio_save_path))
                                }
                            }
                        }

                        // Max Concurrent Downloads (1-3)
                        Text(
                            text = stringResource(R.string.studio_concurrency_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(1, 2, 3).forEach { count ->
                                FilterChip(
                                    selected = themeSettings.maxConcurrentDownloads == count,
                                    onClick = { themeViewModel.setMaxConcurrentDownloads(count) },
                                    shape = RoundedCornerShape(14.dp),
                                    label = { Text(stringResource(R.string.studio_concurrency_option, count)) },
                                    modifier = Modifier.testTag("studio_concurrency_$count")
                                )
                            }
                        }

                        // Cookies Manager & File Path
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = cookiesDraft,
                                onValueChange = { cookiesDraft = it },
                                label = { Text(stringResource(R.string.studio_cookies_title)) },
                                placeholder = { Text(stringResource(R.string.studio_cookies_hint)) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("studio_cookies_input")
                            )
                            FilledTonalButton(
                                onClick = { themeViewModel.setCookiesFilePath(cookiesDraft) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.testTag("studio_save_cookies_button")
                            ) {
                                Text(stringResource(R.string.studio_save_path))
                            }
                        }
                    }
                }
            }

            // 3. Appearance Mode & 3 Palettes Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.studio_theme_mode_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                ThemeMode.SYSTEM to R.string.studio_mode_system,
                                ThemeMode.LIGHT to R.string.studio_mode_light,
                                ThemeMode.DARK to R.string.studio_mode_dark,
                                ThemeMode.AMOLED to R.string.studio_mode_amoled
                            ).forEach { (mode, resId) ->
                                FilterChip(
                                    selected = themeSettings.themeMode == mode,
                                    onClick = { themeViewModel.setThemeMode(mode) },
                                    shape = RoundedCornerShape(14.dp),
                                    label = { Text(stringResource(resId)) },
                                    modifier = Modifier.testTag("studio_mode_${mode.name.lowercase()}")
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.studio_palette_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        listOf(
                            Triple(ColorPalette.ROSE_LAVENDER, R.string.studio_palette_rose, RoseLightPrimary to RoseLightSecondary),
                            Triple(ColorPalette.MIDNIGHT_INDIGO, R.string.studio_palette_indigo, IndigoLightPrimary to IndigoLightSecondary),
                            Triple(ColorPalette.DEEP_EMERALD, R.string.studio_palette_emerald, EmeraldLightPrimary to EmeraldLightSecondary)
                        ).forEach { (palette, titleRes, swatch) ->
                            val selected = themeSettings.colorPalette == palette
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { themeViewModel.setColorPalette(palette) }
                                    .testTag("studio_palette_${palette.name.lowercase()}"),
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(swatch.first)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(swatch.second)
                                        )
                                    }
                                    Text(
                                        text = stringResource(titleRes),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Instant Language, Arabic Font Pairing & Dynamic Font Scale Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.studio_language_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.studio_language_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                AppLanguage.ARABIC to "العربية (RTL)",
                                AppLanguage.ENGLISH to "English (LTR)",
                                AppLanguage.GERMAN to "Deutsch (LTR)"
                            ).forEach { (lang, label) ->
                                FilterChip(
                                    selected = themeSettings.language == lang,
                                    onClick = { themeViewModel.setLanguage(lang) },
                                    shape = RoundedCornerShape(14.dp),
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("studio_lang_${lang.code}")
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.studio_arabic_font_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = themeSettings.arabicFontOption == ArabicFontOption.CAIRO_TAJAWAL,
                                onClick = { themeViewModel.setArabicFont(ArabicFontOption.CAIRO_TAJAWAL) },
                                shape = RoundedCornerShape(14.dp),
                                label = { Text(stringResource(R.string.studio_font_cairo_tajawal)) }
                            )
                            FilterChip(
                                selected = themeSettings.arabicFontOption == ArabicFontOption.IBM_PLEX_ARABIC,
                                onClick = { themeViewModel.setArabicFont(ArabicFontOption.IBM_PLEX_ARABIC) },
                                shape = RoundedCornerShape(14.dp),
                                label = { Text(stringResource(R.string.studio_font_ibm_plex)) }
                            )
                        }

                        Text(
                            text = stringResource(R.string.studio_font_scale_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FontScaleOption.entries.forEach { scale ->
                                FilterChip(
                                    selected = themeSettings.fontScaleOption == scale,
                                    onClick = { themeViewModel.setFontScale(scale) },
                                    shape = RoundedCornerShape(14.dp),
                                    label = { Text(scale.label) }
                                )
                            }
                        }

                        // Live Specimen Preview
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.studio_specimen_heading),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.studio_specimen_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "1440p • 60fps • 320kbps • aria2c -x 16 • 142.8 MB",
                                    style = MonoDataStyle,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(12.dp)
        )
    }
}

private fun extractCleanSubtitleText(file: File): String {
    val lines = runCatching { file.readLines() }.getOrElse { return "" }
    val timestampRegex = Regex("""^\d{2}:\d{2}:\d{2}[,.]\d{3}\s*-->\s*\d{2}:\d{2}:\d{2}[,.]\d{3}.*$""")
    val lrcTagRegex = Regex("""\[\d{2}:\d{2}(\.\d{2,3})?]""")
    val indexRegex = Regex("""^\d+$""")
    val htmlTagRegex = Regex("""<[^>]+>""")

    return lines.mapNotNull { raw ->
        val trimmed = raw.trim()
        when {
            trimmed.isEmpty() -> null
            indexRegex.matches(trimmed) -> null
            timestampRegex.matches(trimmed) -> null
            else -> trimmed.replace(lrcTagRegex, "").replace(htmlTagRegex, "").trim().ifBlank { null }
        }
    }.distinct().joinToString(" ")
}
