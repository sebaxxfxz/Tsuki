package com.example.tsuki.ui.screens

import android.app.Activity
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Abc
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tsuki.BuildConfig
import com.example.tsuki.R
import com.example.tsuki.data.local.AiContentFilter
import com.example.tsuki.data.local.AppThemeMode
import com.example.tsuki.data.local.AppearancePreferences
import com.example.tsuki.data.local.DarkModeSetting
import com.example.tsuki.data.local.PlayerPreferences
import com.example.tsuki.lyrics.GeminiKeyStore
import com.example.tsuki.playback.automix.AutoMixModelsState
import com.example.tsuki.ui.components.settings.ActionPreference
import com.example.tsuki.ui.components.settings.ListPreference
import com.example.tsuki.ui.components.settings.SliderPreference
import com.example.tsuki.ui.components.settings.TogglePreference
import com.example.tsuki.ui.viewmodels.SettingsUiState
import com.example.tsuki.ui.viewmodels.SettingsViewModel
import com.example.tsuki.util.AppLocale
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

internal class SettingsItem(
    val title: String,
    val subtitle: String? = null,
    val keywords: String = "",
    val searchOnly: Boolean = false,
    val content: @Composable () -> Unit
)

internal class SettingsSection(
    val category: SettingsCategory,
    val title: String,
    val items: List<SettingsItem>
)

internal class SettingsActions(
    val onPersonalization: () -> Unit,
    val onPlayerCustomization: () -> Unit,
    val onFolders: () -> Unit,
    val onSpotify: () -> Unit,
    val onDiscord: () -> Unit,
    val onStats: () -> Unit,
    val onLicenses: () -> Unit,
    val onClearCache: () -> Unit,
    val onClearHistory: () -> Unit,
    val onExport: () -> Unit,
    val onBackupFolder: () -> Unit,
    val onImport: () -> Unit
)

@Composable
private fun toggle(
    titleRes: Int,
    subtitleRes: Int,
    icon: ImageVector,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    searchOnly: Boolean = false
): SettingsItem {
    val title = stringResource(titleRes)
    val subtitle = stringResource(subtitleRes)
    return SettingsItem(title, subtitle, searchOnly = searchOnly) {
        TogglePreference(title = title, subtitle = subtitle, icon = icon, checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun choice(
    titleRes: Int,
    subtitle: String?,
    icon: ImageVector,
    selected: String,
    entries: List<Pair<String, String>>,
    keywords: String = "",
    searchOnly: Boolean = false,
    enabled: Boolean = true,
    onChange: (String) -> Unit
): SettingsItem {
    val title = stringResource(titleRes)
    return SettingsItem(title, subtitle, keywords, searchOnly) {
        ListPreference(title = title, subtitle = subtitle, icon = icon, selectedValue = selected, entries = entries, onValueChange = onChange, enabled = enabled)
    }
}

@Composable
private fun action(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    keywords: String = ""
): SettingsItem = SettingsItem(title, subtitle, keywords) {
    ActionPreference(title = title, subtitle = subtitle, icon = icon, onClick = onClick)
}

@Composable
private fun smartDownloadItems(viewModel: SettingsViewModel): List<SettingsItem> {
    val automation by viewModel.automation.collectAsStateWithLifecycle()
    return listOf(
        toggle(R.string.smart_dl_title, R.string.smart_dl_sub, Icons.Rounded.Download, automation.smartEnabled, { viewModel.setSmartDownloadsEnabled(it) }),
        choice(
            R.string.smart_dl_limit_title, stringResource(R.string.smart_dl_limit_sub), Icons.AutoMirrored.Rounded.QueueMusic,
            automation.smartMaxTracks.toString(), listOf("25", "50", "100").map { it to it }, enabled = automation.smartEnabled
        ) { viewModel.setSmartDownloadsMaxTracks(it.toInt()) },
        choice(
            R.string.smart_dl_space_title, stringResource(R.string.smart_dl_space_sub), Icons.Rounded.Storage,
            automation.smartMaxMb.toString(),
            listOf(stringResource(R.string.smart_dl_space_none) to "0", "250 MB" to "250", "500 MB" to "500", "1 GB" to "1024"),
            enabled = automation.smartEnabled
        ) { viewModel.setSmartDownloadsMaxMb(it.toInt()) },
        toggle(R.string.smart_dl_charging_title, R.string.smart_dl_charging_sub, Icons.Rounded.Speed, automation.smartRequiresCharging, { viewModel.setSmartDownloadsCharging(it) }, enabled = automation.smartEnabled)
    )
}

@Composable
private fun autoBackupItems(viewModel: SettingsViewModel, onPickFolder: () -> Unit): List<SettingsItem> {
    val automation by viewModel.automation.collectAsStateWithLifecycle()
    val running by viewModel.backupRunning.collectAsStateWithLifecycle()
    val folder = automation.backupFolderUri
    val folderName = remember(folder) {
        folder?.let { Uri.parse(it).lastPathSegment?.substringAfter(':')?.ifBlank { null } ?: it }
    }
    val lastDate = remember(automation.lastBackupAt) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(automation.lastBackupAt))
    }
    val nowTitle = stringResource(R.string.auto_backup_now_title)
    val nowSubtitle = when {
        running -> stringResource(R.string.auto_backup_running)
        automation.lastBackupAt == 0L -> stringResource(R.string.auto_backup_never)
        automation.lastBackupInternal && folder != null -> stringResource(R.string.auto_backup_last_fallback, lastDate)
        automation.lastBackupInternal -> stringResource(R.string.auto_backup_last_internal, lastDate)
        else -> stringResource(R.string.auto_backup_last, lastDate)
    }
    return listOf(
        toggle(R.string.auto_backup_title, R.string.auto_backup_sub, Icons.Rounded.Storage, automation.backupEnabled, { viewModel.setAutoBackupEnabled(it) }),
        choice(
            R.string.auto_backup_frequency_title, null, Icons.Rounded.Speed, automation.backupIntervalDays.toString(),
            listOf(stringResource(R.string.auto_backup_daily) to "1", stringResource(R.string.auto_backup_weekly) to "7"),
            enabled = automation.backupEnabled
        ) { viewModel.setAutoBackupDays(it.toInt()) },
        action(
            stringResource(R.string.auto_backup_folder_title),
            folderName ?: stringResource(R.string.auto_backup_folder_none),
            Icons.Rounded.FolderOpen,
            onPickFolder
        ),
        SettingsItem(nowTitle, nowSubtitle) {
            ActionPreference(title = nowTitle, subtitle = nowSubtitle, icon = Icons.Rounded.Upload, enabled = !running, onClick = viewModel::backupNow)
        }
    )
}

@Composable
private fun aiFilterItems(viewModel: SettingsViewModel): List<SettingsItem> {
    val config by viewModel.aiFilter.collectAsStateWithLifecycle()
    val hidden = config.hiddenArtists.sortedBy { AiContentFilter.artistName(it).lowercase() }
    val title = stringResource(R.string.ai_filter_artists_title)
    val subtitle = stringResource(R.string.ai_filter_artists_sub, hidden.size)
    return listOf(
        toggle(R.string.ai_filter_title, R.string.ai_filter_sub, Icons.Rounded.VisibilityOff, config.detectAi, { viewModel.setFilterAiMusic(it) }),
        SettingsItem(title, subtitle) {
            var showDialog by remember { mutableStateOf(false) }
            ActionPreference(title = title, subtitle = subtitle, icon = Icons.Rounded.VisibilityOff, onClick = { showDialog = true })
            if (showDialog) {
                var name by remember { mutableStateOf("") }
                AlertDialog(
                    onDismissRequest = { showDialog = false },
                    title = { Text(title) },
                    text = {
                        LazyColumn {
                            item {
                                OutlinedTextField(
                                    value = name,
                                    onValueChange = { name = it },
                                    label = { Text(stringResource(R.string.ai_filter_artist_name)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            items(hidden, key = { it }) { entry ->
                                val artist = AiContentFilter.artistName(entry)
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Text(artist, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { viewModel.unhideAiArtist(entry) }) {
                                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.ai_filter_unhide, artist))
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                viewModel.hideAiArtist(name)
                                name = ""
                            },
                            enabled = name.any { it.isLetterOrDigit() }
                        ) { Text(stringResource(R.string.ai_filter_add)) }
                    },
                    dismissButton = {
                        TextButton(onClick = { showDialog = false }) { Text(stringResource(R.string.common_close)) }
                    }
                )
            }
        }
    )
}

@Composable
private fun autoMixModels(viewModel: SettingsViewModel): SettingsItem {
    val models by viewModel.autoMixModelsState.collectAsStateWithLifecycle()
    val current = models
    val title = stringResource(R.string.set_automix_models_title)
    val subtitle = when (current) {
        AutoMixModelsState.NotDownloaded -> stringResource(R.string.set_automix_models_download)
        is AutoMixModelsState.Downloading ->
            stringResource(R.string.set_automix_models_downloading, (current.progress * 100).toInt())
        is AutoMixModelsState.Ready ->
            stringResource(R.string.set_automix_models_ready, current.totalBytes / 1_048_576f)
        is AutoMixModelsState.Error -> stringResource(R.string.set_automix_models_error, current.message)
    }
    val ready = current is AutoMixModelsState.Ready
    return SettingsItem(title, subtitle) {
        ActionPreference(
            title = title,
            subtitle = subtitle,
            icon = if (ready) Icons.Rounded.DeleteSweep else Icons.Rounded.Download,
            enabled = current !is AutoMixModelsState.Downloading,
            onClick = { if (ready) viewModel.deleteAutoMixModels() else viewModel.downloadAutoMixModels() }
        )
    }
}

private val lyricsTargetLanguages = listOf("es", "en", "pt", "fr", "de", "it", "ja", "ko", "zh-CN", "ru")

@Composable
private fun geminiKeyItem(): SettingsItem {
    val context = LocalContext.current
    val store = remember(context) { GeminiKeyStore(context) }
    val scope = rememberCoroutineScope()
    var configured by remember { mutableStateOf(false) }
    LaunchedEffect(store) { configured = store.read() != null }
    val title = stringResource(R.string.lyrics_translate_key_title)
    val subtitle = stringResource(if (configured) R.string.lyrics_translate_key_set else R.string.lyrics_translate_key_unset)
    val save: (String) -> Unit = { value ->
        scope.launch {
            if (!store.save(value)) {
                Toast.makeText(context, R.string.lyrics_translate_key_error, Toast.LENGTH_LONG).show()
            }
            configured = store.read() != null
        }
    }
    return SettingsItem(title, subtitle) {
        var showDialog by remember { mutableStateOf(false) }
        ActionPreference(title = title, subtitle = subtitle, icon = Icons.Rounded.Key, onClick = { showDialog = true })
        if (showDialog) {
            var value by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { showDialog = false },
                title = { Text(title) },
                text = {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        label = { Text(title) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            save(value)
                            showDialog = false
                        },
                        enabled = value.isNotBlank()
                    ) { Text(stringResource(R.string.common_save)) }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            if (configured) save("")
                            showDialog = false
                        }
                    ) { Text(stringResource(if (configured) R.string.common_delete else R.string.common_cancel)) }
                }
            )
        }
    }
}

@Composable
private fun slider(
    titleRes: Int,
    subtitleRes: Int,
    icon: ImageVector,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    format: (Float) -> String,
    onChange: (Float) -> Unit,
    enabled: Boolean = true
): SettingsItem {
    val title = stringResource(titleRes)
    val subtitle = stringResource(subtitleRes)
    return SettingsItem(title, subtitle) {
        SliderPreference(
            title = title,
            subtitle = subtitle,
            icon = icon,
            value = value,
            valueRange = range,
            valueFormatter = format,
            onValueChange = onChange,
            enabled = enabled
        )
    }
}

@Composable
internal fun settingsSections(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    audioCacheUsedMb: Long,
    excludedFoldersCount: Int,
    spotifySubtitle: String,
    discordSubtitle: String,
    actions: SettingsActions
): List<SettingsSection> {
    val context = LocalContext.current
    val crossfadeActive = state.crossfadeEnabled && !state.dataSaver
    val autoMixActive = state.autoMixEnabled && crossfadeActive

    val audio = listOf(
        SettingsSection(
            SettingsCategory.AUDIO,
            stringResource(R.string.set_subgroup_audio_stream),
            listOf(
                choice(
                    R.string.set_quality_title, stringResource(R.string.set_quality_sub), Icons.Rounded.HighQuality, state.audioQuality,
                    listOf(
                        stringResource(R.string.set_quality_auto) to PlayerPreferences.AUDIO_QUALITY_AUTO,
                        stringResource(R.string.set_quality_high) to PlayerPreferences.AUDIO_QUALITY_HIGH,
                        stringResource(R.string.set_quality_medium) to PlayerPreferences.AUDIO_QUALITY_MEDIUM,
                        stringResource(R.string.set_quality_low) to PlayerPreferences.AUDIO_QUALITY_LOW
                    ),
                    enabled = !state.dataSaver
                ) { viewModel.setAudioQuality(it) },
                toggle(R.string.set_datasaver_title, R.string.set_datasaver_sub, Icons.Rounded.DataSaverOn, state.dataSaver, { viewModel.setDataSaver(it) })
            )
        ),
        SettingsSection(
            SettingsCategory.AUDIO,
            stringResource(R.string.set_subgroup_transitions),
            listOf(
                toggle(R.string.player_crossfade, R.string.player_crossfade_sub, Icons.AutoMirrored.Rounded.MergeType, state.crossfadeEnabled, { viewModel.setCrossfadeEnabled(it) }, enabled = !state.dataSaver),
                slider(
                    R.string.set_crossfade_duration_title, R.string.set_crossfade_duration_sub, Icons.Rounded.LinearScale,
                    state.crossfadeDuration,
                    PlayerPreferences.CROSSFADE_MIN_DURATION..PlayerPreferences.CROSSFADE_MAX_DURATION,
                    { String.format(Locale.US, "%.1f s", it) },
                    { viewModel.setCrossfadeDuration(it) },
                    enabled = crossfadeActive
                ),
                toggle(R.string.set_automix_title, R.string.set_automix_sub, Icons.Rounded.GraphicEq, state.autoMixEnabled && state.crossfadeEnabled, { viewModel.setAutoMixEnabled(it) }, enabled = !state.dataSaver),
                autoMixModels(viewModel),
                choice(
                    R.string.set_automix_perf_title, stringResource(R.string.set_automix_perf_sub), Icons.Rounded.Speed, state.autoMixThreads.toString(),
                    listOf(
                        stringResource(R.string.set_automix_perf_efficient) to PlayerPreferences.AUTOMIX_THREADS_EFFICIENT.toString(),
                        stringResource(R.string.set_automix_perf_balanced) to PlayerPreferences.AUTOMIX_THREADS_BALANCED.toString(),
                        stringResource(R.string.set_automix_perf_performance) to PlayerPreferences.AUTOMIX_THREADS_PERFORMANCE.toString()
                    ),
                    enabled = autoMixActive
                ) { viewModel.setAutoMixThreads(it.toInt()) },
                toggle(R.string.set_gapless_title, R.string.set_gapless_sub, Icons.AutoMirrored.Rounded.MergeType, state.crossfadeGapless, { viewModel.setCrossfadeGapless(it) }, enabled = crossfadeActive)
            )
        )
    )

    val playback = listOf(
        SettingsSection(
            SettingsCategory.PLAYBACK,
            stringResource(R.string.set_subgroup_playback_behavior),
            listOf(
                toggle(R.string.set_autoqueue_title, R.string.set_autoqueue_sub, Icons.AutoMirrored.Rounded.QueueMusic, state.autoQueueEnabled, { viewModel.setAutoQueueEnabled(it) }),
                toggle(R.string.set_musiconly_title, R.string.set_musiconly_sub, Icons.Rounded.MusicNote, state.musicOnly, { viewModel.setMusicOnly(it) })
            ) + aiFilterItems(viewModel)
        ),
        SettingsSection(
            SettingsCategory.PLAYBACK,
            stringResource(R.string.set_subgroup_controls),
            listOf(
                toggle(R.string.set_seekextra_title, R.string.set_seekextra_sub, Icons.Rounded.FastForward, state.seekExtraSeconds, { viewModel.setSeekExtraSeconds(it) }),
                toggle(R.string.set_volume_key_skip_title, R.string.set_volume_key_skip_sub, Icons.AutoMirrored.Rounded.VolumeUp, state.volumeKeyTrackSkip, { viewModel.setVolumeKeyTrackSkip(it) }),
                toggle(R.string.set_private_title, R.string.set_private_sub, Icons.Rounded.VisibilityOff, state.privateMode, { viewModel.setPrivateMode(it) })
            )
        )
    )

    val video = listOf(
        SettingsSection(
            SettingsCategory.VIDEO,
            stringResource(R.string.set_subgroup_video),
            listOf(
                choice(
                    R.string.set_video_resolution_title, stringResource(R.string.set_video_resolution_sub), Icons.Rounded.HighQuality, state.defaultVideoQuality,
                    listOf(stringResource(R.string.set_video_quality_auto) to PlayerPreferences.VIDEO_QUALITY_AUTO, "2160p (4K)" to "2160p", "1440p (2K)" to "1440p", "1080p (FHD)" to "1080p", "720p (HD)" to "720p") +
                        listOf("480p", "360p", "240p", "144p").map { it to it }
                ) { viewModel.setDefaultVideoQuality(it) },
                choice(
                    R.string.set_video_audio_lang_title, stringResource(R.string.set_video_audio_lang_sub), Icons.Rounded.Translate, state.preferredVideoAudioLanguage,
                    listOf(
                        stringResource(R.string.set_video_audio_lang_original) to PlayerPreferences.VIDEO_AUDIO_LANG_ORIGINAL,
                        stringResource(R.string.set_video_audio_lang_device) to PlayerPreferences.VIDEO_AUDIO_LANG_DEVICE,
                        "Español (Latinoamérica)" to "es-419",
                        "Español (España)" to "es-es",
                        "English" to "en",
                        "Português (Brasil)" to "pt-br",
                        "Français" to "fr",
                        "Deutsch" to "de",
                        "日本語" to "ja",
                        "한국어" to "ko"
                    )
                ) { viewModel.setPreferredVideoAudioLanguage(it) }
            )
        )
    )

    val refreshTitle = stringResource(R.string.set_refresh_rate_title)
    val appearance = listOf(
        SettingsSection(
            SettingsCategory.APPEARANCE,
            stringResource(R.string.set_subgroup_theme_colors),
            listOf(
                choice(
                    R.string.set_dark_title, stringResource(R.string.set_dark_sub), Icons.Rounded.DarkMode, state.darkModeSetting.name,
                    listOf(
                        stringResource(R.string.lang_app_system) to "SYSTEM",
                        stringResource(R.string.set_theme_light) to "LIGHT",
                        stringResource(R.string.set_theme_dark) to "DARK"
                    )
                ) { viewModel.setDarkMode(it) },
                toggle(R.string.set_pureblack_title, R.string.set_pureblack_sub, Icons.Rounded.Contrast, state.pureBlack, { viewModel.setPureBlack(it) }, enabled = state.darkModeSetting != DarkModeSetting.LIGHT),
                choice(
                    R.string.set_theme_palette_title, stringResource(R.string.set_theme_palette_sub), Icons.Rounded.Palette,
                    if (state.accentColor == AppearancePreferences.ACCENT_AUTO) state.appThemeMode.name else state.accentColor,
                    listOf(
                        stringResource(R.string.set_dyn_wallpaper) to "SYSTEM",
                        stringResource(R.string.set_dyn_artwork) to "ARTWORK"
                    ) + AppearancePreferences.ACCENT_CHOICES.filter { it.second != AppearancePreferences.ACCENT_AUTO }
                ) { value ->
                    if (value == "SYSTEM" || value == "ARTWORK") {
                        viewModel.setAccentColor(AppearancePreferences.ACCENT_AUTO)
                        viewModel.setAppThemeMode(if (value == "ARTWORK") AppThemeMode.ARTWORK else AppThemeMode.SYSTEM)
                    } else {
                        viewModel.setAccentColor(value)
                    }
                }
            )
        ),
        SettingsSection(
            SettingsCategory.APPEARANCE,
            stringResource(R.string.set_subgroup_layout_style),
            listOf(
                action(
                    stringResource(R.string.set_personal_title), stringResource(R.string.set_personal_sub),
                    Icons.Rounded.Tune, actions.onPersonalization,
                    keywords = "shorts intereses canales suscripciones newpipe brain"
                ),
                action(
                    stringResource(R.string.tsuki_player_custom_title), stringResource(R.string.tsuki_player_custom_sub),
                    Icons.Rounded.MusicNote, actions.onPlayerCustomization,
                    keywords = "caratula inmersiva volumen botones esquinas animada ondulada wavy preset utilidades"
                ),
                slider(
                    R.string.set_corners_title, R.string.set_corners_sub, Icons.Rounded.LinearScale, state.thumbCornerDp,
                    AppearancePreferences.THUMB_CORNER_MIN..AppearancePreferences.THUMB_CORNER_MAX,
                    { String.format(Locale.US, "%.0f dp", it) },
                    { viewModel.setThumbCornerDp(it) }
                ),
                choice(
                    R.string.set_bar_title, stringResource(R.string.set_bar_sub), Icons.Rounded.LinearScale, state.progressBarStyle.name,
                    listOf(
                        stringResource(R.string.set_bar_standard) to "STANDARD",
                        stringResource(R.string.set_bar_wavy) to "WAVY",
                        stringResource(R.string.set_bar_thick) to "THICK",
                        stringResource(R.string.set_bar_minimal) to "MINIMAL"
                    ),
                    searchOnly = true
                ) { viewModel.setProgressBarStyle(it) },
                choice(
                    R.string.tsuki_now_playing_style_title, stringResource(R.string.tsuki_now_playing_style_sub), Icons.Rounded.MusicNote, state.nowPlayingStyle.name,
                    listOf(
                        stringResource(R.string.tsuki_player_style_modern) to "MODERN",
                        stringResource(R.string.tsuki_player_style_canvas) to "CANVAS",
                        stringResource(R.string.tsuki_player_style_aod) to "AOD"
                    ),
                    searchOnly = true
                ) { viewModel.setNowPlayingStyle(it) },
                choice(
                    R.string.tsuki_player_bg_style_title, stringResource(R.string.tsuki_player_bg_style_sub), Icons.Rounded.Palette, state.playerBackgroundStyle.name,
                    listOf(
                        stringResource(R.string.tsuki_player_bg_mesh) to "MESH",
                        stringResource(R.string.tsuki_player_bg_blur) to "BLUR",
                        stringResource(R.string.tsuki_player_bg_gradient) to "GRADIENT",
                        stringResource(R.string.tsuki_player_bg_amoled) to "AMOLED"
                    ),
                    searchOnly = true
                ) { viewModel.setPlayerBackgroundStyle(it) }
            )
        ),
        SettingsSection(
            SettingsCategory.APPEARANCE,
            stringResource(R.string.set_subgroup_motion),
            listOf(
                toggle(R.string.tsuki_player_art_transition_title, R.string.tsuki_player_art_transition_sub, Icons.Rounded.Animation, state.playerCustomization.artworkTransitionEnabled, { viewModel.setPlayerArtworkTransitionEnabled(it) }, searchOnly = true),
                SettingsItem(refreshTitle) {
                    SettingsRefreshRateItems(context = context, state = state, viewModel = viewModel)
                }
            )
        )
    )

    val lyrics = listOf(
        SettingsSection(
            SettingsCategory.LYRICS,
            stringResource(R.string.set_subgroup_lyrics_provider),
            listOf(
                choice(
                    R.string.set_provider_title, stringResource(R.string.set_provider_sub, state.preferredLyricsProvider), Icons.Rounded.Lyrics,
                    state.preferredLyricsProvider, state.availableLyricsProviders.map { it to it }
                ) { viewModel.setPreferredLyricsProvider(it) }
            )
        ),
        SettingsSection(
            SettingsCategory.LYRICS,
            stringResource(R.string.set_subgroup_lyrics_display),
            listOf(
                slider(
                    R.string.set_karaoke_size_title, R.string.set_karaoke_size_sub, Icons.Rounded.Lyrics, state.lyricsTextSize.toFloat(),
                    PlayerPreferences.LYRICS_TEXT_SIZE_MIN.toFloat()..PlayerPreferences.LYRICS_TEXT_SIZE_MAX.toFloat(),
                    { "${it.toInt()} sp" },
                    { viewModel.setLyricsTextSize(it.toInt()) }
                ),
                slider(
                    R.string.set_lyrics_sync_title, R.string.set_lyrics_sync_sub, Icons.Rounded.Speed, state.lyricsSyncOffsetMs.toFloat(),
                    PlayerPreferences.LYRICS_SYNC_OFFSET_MIN.toFloat()..PlayerPreferences.LYRICS_SYNC_OFFSET_MAX.toFloat(),
                    { "%+d ms".format(it.toInt()) },
                    { viewModel.setLyricsSyncOffsetMs(it.toInt()) }
                ),
                toggle(R.string.set_blur_title, R.string.set_blur_sub, Icons.Rounded.BlurOn, state.lyricsLineBlur, { viewModel.setLyricsLineBlur(it) })
            )
        ),
        SettingsSection(
            SettingsCategory.LYRICS,
            stringResource(R.string.lyrics_translate_section),
            listOf(
                toggle(R.string.lyrics_romanize_title, R.string.lyrics_romanize_sub, Icons.Rounded.Abc, state.lyricsRomanization, { viewModel.setLyricsRomanization(it) }),
                toggle(R.string.lyrics_translate_title, R.string.lyrics_translate_sub, Icons.Rounded.Translate, state.lyricsTranslation, { viewModel.setLyricsTranslation(it) }),
                choice(
                    R.string.lyrics_translate_target_title, null, Icons.Rounded.Language, state.lyricsTargetLanguage,
                    listOf(stringResource(R.string.lyrics_translate_target_auto) to PlayerPreferences.LYRICS_TARGET_LANG_AUTO) +
                        lyricsTargetLanguages.map { tag -> Locale.forLanguageTag(tag).let { it.getDisplayName(it) }.replaceFirstChar { it.uppercase() } to tag }
                ) { viewModel.setLyricsTargetLanguage(it) },
                choice(
                    R.string.lyrics_translate_provider_title, stringResource(R.string.lyrics_translate_provider_sub), Icons.Rounded.Public,
                    state.lyricsTranslationProvider,
                    listOf(
                        stringResource(R.string.lyrics_translate_provider_google) to PlayerPreferences.LYRICS_TRANSLATION_GOOGLE,
                        "Gemini" to PlayerPreferences.LYRICS_TRANSLATION_GEMINI
                    )
                ) { viewModel.setLyricsTranslationProvider(it) },
                geminiKeyItem()
            )
        )
    )

    val services = buildList {
        add(
            action(
                stringResource(R.string.set_integration_spotify_title), spotifySubtitle, Icons.Rounded.MusicNote, actions.onSpotify,
                keywords = stringResource(R.string.set_import_pl_title) + " " + stringResource(R.string.set_import_pl_sub) + " spotify"
            )
        )
        if (BuildConfig.ENABLE_DISCORD) {
            add(
                action(
                    stringResource(R.string.set_integration_discord_title), discordSubtitle, Icons.Rounded.Forum, actions.onDiscord,
                    keywords = "discord rich presence"
                )
            )
        }
    }
    val accounts = listOf(
        SettingsSection(
            SettingsCategory.ACCOUNTS,
            stringResource(R.string.set_subgroup_ytm_sync),
            listOf(
                toggle(R.string.set_sync_yt_title, R.string.set_sync_yt_sub, Icons.Rounded.Public, state.syncLikedEnabled, { viewModel.setSyncLikedEnabled(it) }),
                toggle(R.string.set_sync_pl_title, R.string.set_sync_pl_sub, Icons.AutoMirrored.Rounded.QueueMusic, state.syncPlaylistsEnabled, { viewModel.setSyncPlaylistsEnabled(it) }),
                toggle(R.string.set_sync_hist_title, R.string.set_sync_hist_sub, Icons.Rounded.Insights, state.syncHistoryEnabled, { viewModel.setSyncHistoryEnabled(it) })
            )
        ),
        SettingsSection(SettingsCategory.ACCOUNTS, stringResource(R.string.set_subgroup_connected_services), services)
    )

    val storage = listOf(
        SettingsSection(
            SettingsCategory.STORAGE,
            stringResource(R.string.set_subgroup_cache_history),
            listOf(
                choice(
                    R.string.set_cache_title, cacheSubtitle(state.cacheSizeMb, audioCacheUsedMb), Icons.Rounded.Storage, state.cacheSizeMb.toString(),
                    listOf("128 MB" to "128", "256 MB" to "256", "512 MB" to "512", "1 GB" to "1024", "2 GB" to "2048", stringResource(R.string.set_cache_unlimited) to "-1")
                ) { viewModel.setCacheSizeMb(it.toIntOrNull() ?: PlayerPreferences.CACHE_SIZE_DEFAULT_MB) },
                action(stringResource(R.string.set_folders_title), stringResource(R.string.set_folders_sub, excludedFoldersCount), Icons.Rounded.FolderOff, actions.onFolders),
                action(stringResource(R.string.set_clear_cache_title), stringResource(R.string.set_clear_cache_sub), Icons.Rounded.DeleteSweep, actions.onClearCache),
                action(stringResource(R.string.set_clear_history_title), stringResource(R.string.set_clear_history_sub), Icons.Rounded.DeleteSweep, actions.onClearHistory)
            )
        ),
        SettingsSection(
            SettingsCategory.STORAGE,
            stringResource(R.string.smart_dl_group),
            smartDownloadItems(viewModel)
        ),
        SettingsSection(
            SettingsCategory.STORAGE,
            stringResource(R.string.set_group_backup),
            listOf(
                action(stringResource(R.string.set_export_title), stringResource(R.string.set_export_sub), Icons.Rounded.Upload, actions.onExport),
                action(stringResource(R.string.set_import_title), stringResource(R.string.set_import_sub), Icons.Rounded.Download, actions.onImport)
            ) + autoBackupItems(viewModel, actions.onBackupFolder)
        )
    )

    val general = listOf(
        SettingsSection(
            SettingsCategory.GENERAL,
            stringResource(R.string.set_group_region),
            listOf(
                choice(
                    R.string.lang_app_title, null, Icons.Rounded.Public,
                    state.appLocaleTag.ifEmpty { AppLocale.readStored(context) },
                    listOf(
                        stringResource(R.string.lang_app_system) to "",
                        stringResource(R.string.lang_app_spanish) to AppLocale.SPANISH,
                        stringResource(R.string.lang_app_english) to AppLocale.ENGLISH
                    )
                ) {
                    viewModel.setAppLocale(it)
                    (context as? Activity)?.let { activity -> AppLocale.applyAndRecreate(activity, it) }
                },
                choice(
                    R.string.set_content_lang_title, null, Icons.Rounded.Language, state.contentLanguageTag,
                    listOf(
                        "Español" to "es",
                        "Español (Latinoamérica)" to "es-419",
                        "English" to "en",
                        "Português" to "pt",
                        "Français" to "fr",
                        "Deutsch" to "de",
                        "Italiano" to "it",
                        "日本語" to "ja",
                        "한국어" to "ko"
                    )
                ) { viewModel.setContentLanguage(it) },
                choice(
                    R.string.set_country_title, null, Icons.Rounded.Public, state.contentCountry,
                    listOf(
                        "España (ES)" to "ES",
                        "México (MX)" to "MX",
                        "Estados Unidos (US)" to "US",
                        "Argentina (AR)" to "AR",
                        "Colombia (CO)" to "CO",
                        "Chile (CL)" to "CL",
                        "Perú (PE)" to "PE",
                        "Reino Unido (GB)" to "GB",
                        "Brasil (BR)" to "BR",
                        "Portugal (PT)" to "PT",
                        "Francia (FR)" to "FR",
                        "Alemania (DE)" to "DE",
                        "Italia (IT)" to "IT",
                        "Japón (JP)" to "JP",
                        "Corea del Sur (KR)" to "KR"
                    )
                ) { viewModel.setContentCountry(it) }
            )
        ),
        SettingsSection(
            SettingsCategory.GENERAL,
            stringResource(R.string.set_subgroup_tools_features),
            listOf(
                action(stringResource(R.string.set_tool_stats), stringResource(R.string.set_tool_stats_sub), Icons.Rounded.Insights, actions.onStats),
                action(
                    stringResource(R.string.set_tool_licenses), stringResource(R.string.set_tool_licenses_sub), Icons.Rounded.Description, actions.onLicenses,
                    keywords = "licencias open source aboutlibraries apache mit gpl"
                )
            )
        )
    )

    return audio + playback + video + appearance + lyrics + accounts + storage + general
}
