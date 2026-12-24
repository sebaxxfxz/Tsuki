package com.example.tsuki.ui.screens

import com.example.tsuki.ui.components.settings.settingsSegment
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.SwapVert
import com.example.tsuki.ui.player.MiniPlayerMinimizedMode
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Height
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SmartButton
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewStream
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.tsuki.R
import com.example.tsuki.data.local.ProgressBarStyle
import com.example.tsuki.ui.components.settings.ListPreference
import com.example.tsuki.ui.components.settings.SettingsGroup
import com.example.tsuki.ui.components.settings.SliderPreference
import com.example.tsuki.ui.components.settings.TogglePreference
import com.example.tsuki.ui.player.ImmersiveHeroHeight
import com.example.tsuki.ui.player.MiniPlayerStyle
import com.example.tsuki.ui.player.NowPlayingStyle
import com.example.tsuki.ui.player.PlayerArtworkStyle
import com.example.tsuki.ui.player.PlayerBackdropIntensity
import com.example.tsuki.ui.player.PlayerBackgroundStyle
import com.example.tsuki.ui.player.PlayerBackgroundV9
import com.example.tsuki.ui.player.PlayerBottomLayout
import com.example.tsuki.ui.player.PlayerControlsStyle
import com.example.tsuki.ui.player.PlayerCustomizationConfig
import com.example.tsuki.ui.player.PlayerCustomizationPreset
import com.example.tsuki.ui.player.PlayerTitleAlignment
import com.example.tsuki.ui.player.presetSpec
import com.example.tsuki.ui.theme.PlayerBackdropPalette
import com.example.tsuki.ui.theme.PlayerColorManager
import com.example.tsuki.ui.viewmodels.SettingsUiState
import com.example.tsuki.ui.viewmodels.SettingsViewModel
import java.util.Locale
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerCustomizationScreen(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val custom = state.playerCustomization

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.tsuki_player_custom_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = null
                        )
                    }
                },
                actions = {
                    TextButton(onClick = { viewModel.resetPlayerCustomization() }) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = stringResource(R.string.tsuki_player_custom_reset))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                modifier = Modifier.statusBarsPadding()
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                PlayerLivePreviewCard(
                    custom = custom,
                    progressBarStyle = state.progressBarStyle
                )
            }

            item {
                val presetLabels = listOf(
                    PlayerCustomizationPreset.TSUKI to stringResource(R.string.tsuki_player_preset_tsuki),
                    PlayerCustomizationPreset.IMMERSIVE to stringResource(R.string.tsuki_player_preset_immersive),
                    PlayerCustomizationPreset.APPLE to stringResource(R.string.tsuki_player_preset_apple),
                    PlayerCustomizationPreset.AMOLED to stringResource(R.string.tsuki_player_preset_amoled)
                )
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    items(presetLabels, key = { it.first.name }) { (preset, label) ->
                        val spec = presetSpec(preset)
                        val selected = custom == spec.first && state.progressBarStyle == spec.second
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.applyPlayerCustomizationPreset(preset) },
                            label = { Text(text = label) }
                        )
                    }
                }
            }

            item {
                SettingsGroup(
                    title = stringResource(R.string.tsuki_player_custom_section_artwork),
                    icon = Icons.Rounded.CropSquare
                ) {
                    Row(
                        modifier = Modifier
                            .settingsSegment()
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ArtworkStyleOptionCard(
                            title = stringResource(R.string.tsuki_player_artwork_square),
                            icon = Icons.Rounded.CropSquare,
                            selected = custom.artworkStyle == PlayerArtworkStyle.SQUARE,
                            onClick = { viewModel.setPlayerArtworkStyle(PlayerArtworkStyle.SQUARE.id) },
                            modifier = Modifier.weight(1f)
                        )
                        ArtworkStyleOptionCard(
                            title = stringResource(R.string.tsuki_player_artwork_immersive),
                            icon = Icons.Rounded.Fullscreen,
                            selected = custom.artworkStyle == PlayerArtworkStyle.IMMERSIVE,
                            onClick = { viewModel.setPlayerArtworkStyle(PlayerArtworkStyle.IMMERSIVE.id) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    AnimatedVisibility(visible = custom.artworkStyle == PlayerArtworkStyle.SQUARE) {
                        SliderPreference(
                            title = stringResource(R.string.tsuki_player_artwork_corner_title),
                            subtitle = stringResource(R.string.tsuki_player_artwork_corner_sub),
                            value = custom.artworkCornerDp,
                            onValueChange = { viewModel.setPlayerArtworkCornerDp(it) },
                            valueRange = PlayerCustomizationConfig.MIN_ARTWORK_CORNER_DP..PlayerCustomizationConfig.MAX_ARTWORK_CORNER_DP,
                            valueFormatter = { String.format(Locale.US, "%.0f dp", it) }
                        )
                    }

                    AnimatedVisibility(visible = custom.artworkStyle == PlayerArtworkStyle.IMMERSIVE) {
                        ListPreference(
                            title = stringResource(R.string.tsuki_player_hero_height_title),
                            subtitle = stringResource(R.string.tsuki_player_hero_height_sub),
                            icon = Icons.Rounded.Height,
                            selectedValue = custom.immersiveHeroHeight.name,
                            entries = listOf(
                                stringResource(R.string.tsuki_player_hero_compact) to ImmersiveHeroHeight.COMPACT.id,
                                stringResource(R.string.tsuki_player_hero_medium) to ImmersiveHeroHeight.MEDIUM.id,
                                stringResource(R.string.tsuki_player_hero_tall) to ImmersiveHeroHeight.TALL.id
                            ),
                            onValueChange = { viewModel.setImmersiveHeroHeight(it) }
                        )
                    }

                    TogglePreference(
                        title = stringResource(R.string.tsuki_player_animated_artwork_title),
                        subtitle = stringResource(R.string.tsuki_player_animated_artwork_sub),
                        icon = Icons.Rounded.AutoAwesome,
                        checked = custom.animatedArtworkEnabled,
                        onCheckedChange = { viewModel.setPlayerAnimatedArtworkEnabled(it) }
                    )

                    TogglePreference(
                        title = stringResource(R.string.tsuki_player_art_transition_title),
                        subtitle = stringResource(R.string.tsuki_player_art_transition_sub),
                        icon = Icons.Rounded.Animation,
                        checked = custom.artworkTransitionEnabled,
                        onCheckedChange = { viewModel.setPlayerArtworkTransitionEnabled(it) }
                    )

                    AnimatedVisibility(visible = custom.artworkTransitionEnabled) {
                        TogglePreference(
                            title = stringResource(R.string.tsuki_player_mini_art_transition_title),
                            subtitle = stringResource(R.string.tsuki_player_mini_art_transition_sub),
                            icon = Icons.Rounded.Animation,
                            checked = custom.artworkTransitionMiniPlayer,
                            onCheckedChange = { viewModel.setPlayerMiniArtworkTransitionEnabled(it) }
                        )
                    }
                }
            }

            item {
                SettingsGroup(
                    title = stringResource(R.string.tsuki_player_custom_section_backdrop),
                    icon = Icons.Rounded.Palette
                ) {
                    ListPreference(
                        title = stringResource(R.string.tsuki_player_bg_style_title),
                        subtitle = stringResource(R.string.tsuki_player_bg_style_sub),
                        icon = Icons.Rounded.Palette,
                        selectedValue = custom.backgroundStyle.name,
                        entries = listOf(
                            stringResource(R.string.tsuki_player_bg_mesh) to "MESH",
                            stringResource(R.string.tsuki_player_bg_blur) to "BLUR",
                            stringResource(R.string.tsuki_player_bg_gradient) to "GRADIENT",
                            stringResource(R.string.tsuki_player_bg_amoled) to "AMOLED"
                        ),
                        onValueChange = { viewModel.setPlayerBackgroundStyle(it) }
                    )

                    AnimatedVisibility(visible = custom.backgroundStyle != PlayerBackgroundStyle.AMOLED) {
                        ListPreference(
                            title = stringResource(R.string.tsuki_player_bg_intensity_title),
                            subtitle = stringResource(R.string.tsuki_player_bg_intensity_sub),
                            icon = Icons.Rounded.Tune,
                            selectedValue = custom.backdropIntensity.name,
                            entries = listOf(
                                stringResource(R.string.tsuki_player_bg_subtle) to PlayerBackdropIntensity.SUBTLE.id,
                                stringResource(R.string.tsuki_player_bg_normal) to PlayerBackdropIntensity.NORMAL.id,
                                stringResource(R.string.tsuki_player_bg_vibrant) to PlayerBackdropIntensity.VIBRANT.id
                            ),
                            onValueChange = { viewModel.setPlayerBackdropIntensity(it) }
                        )
                    }

                    AnimatedVisibility(
                        visible = custom.backgroundStyle == PlayerBackgroundStyle.MESH ||
                            custom.backgroundStyle == PlayerBackgroundStyle.BLUR
                    ) {
                        TogglePreference(
                            title = stringResource(R.string.tsuki_player_bg_motion_title),
                            subtitle = stringResource(R.string.tsuki_player_bg_motion_sub),
                            icon = Icons.Rounded.Animation,
                            checked = custom.backgroundMotionEnabled,
                            onCheckedChange = { viewModel.setPlayerBackgroundMotionEnabled(it) }
                        )
                    }

                    ListPreference(
                        title = stringResource(R.string.tsuki_now_playing_style_title),
                        subtitle = stringResource(R.string.tsuki_now_playing_style_sub),
                        icon = Icons.Rounded.MusicNote,
                        selectedValue = custom.nowPlayingStyle.name,
                        entries = listOf(
                            stringResource(R.string.tsuki_player_style_modern) to "MODERN",
                            stringResource(R.string.tsuki_player_style_canvas) to "CANVAS",
                            stringResource(R.string.tsuki_player_style_aod) to "AOD"
                        ),
                        onValueChange = { viewModel.setNowPlayingStyle(it) }
                    )
                }
            }

            item {
                SettingsGroup(
                    title = stringResource(R.string.tsuki_player_custom_section_controls),
                    icon = Icons.Rounded.LinearScale
                ) {
                    ListPreference(
                        title = stringResource(R.string.tsuki_player_controls_style_title),
                        subtitle = stringResource(R.string.tsuki_player_controls_style_sub),
                        icon = Icons.Rounded.SmartButton,
                        selectedValue = custom.controlsStyle.name,
                        entries = listOf(
                            stringResource(R.string.tsuki_player_controls_pill) to PlayerControlsStyle.PILL.id,
                            stringResource(R.string.tsuki_player_controls_circular) to PlayerControlsStyle.CIRCULAR.id,
                            stringResource(R.string.tsuki_player_controls_glass) to PlayerControlsStyle.GLASS.id
                        ),
                        onValueChange = { viewModel.setPlayerControlsStyle(it) }
                    )
                    ListPreference(
                        title = stringResource(R.string.set_bar_title),
                        subtitle = stringResource(R.string.set_bar_sub),
                        icon = Icons.Rounded.LinearScale,
                        selectedValue = state.progressBarStyle.name,
                        entries = listOf(
                            stringResource(R.string.set_bar_standard) to "STANDARD",
                            stringResource(R.string.set_bar_wavy) to "WAVY",
                            stringResource(R.string.set_bar_thick) to "THICK",
                            stringResource(R.string.set_bar_minimal) to "MINIMAL"
                        ),
                        onValueChange = { viewModel.setProgressBarStyle(it) }
                    )
                    ListPreference(
                        title = stringResource(R.string.tsuki_player_title_align_title),
                        subtitle = stringResource(R.string.tsuki_player_title_align_sub),
                        icon = Icons.AutoMirrored.Rounded.FormatAlignLeft,
                        selectedValue = custom.titleAlignment.name,
                        entries = listOf(
                            stringResource(R.string.tsuki_player_title_align_start) to PlayerTitleAlignment.START.id,
                            stringResource(R.string.tsuki_player_title_align_center) to PlayerTitleAlignment.CENTER.id
                        ),
                        onValueChange = { viewModel.setPlayerTitleAlignment(it) }
                    )
                    TogglePreference(
                        title = stringResource(R.string.tsuki_player_volume_slider_title),
                        subtitle = stringResource(R.string.tsuki_player_volume_slider_sub),
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        checked = custom.showVolumeSlider,
                        onCheckedChange = { viewModel.setPlayerShowVolumeSlider(it) }
                    )
                    ListPreference(
                        title = stringResource(R.string.tsuki_player_bottom_layout_title),
                        subtitle = stringResource(R.string.tsuki_player_bottom_layout_sub),
                        icon = Icons.Rounded.ViewStream,
                        selectedValue = custom.bottomLayout.name,
                        entries = listOf(
                            stringResource(R.string.tsuki_player_bottom_compact) to PlayerBottomLayout.COMPACT_ONE_ROW.id,
                            stringResource(R.string.tsuki_player_bottom_full) to PlayerBottomLayout.FULL_TWO_ROWS.id
                        ),
                        onValueChange = { viewModel.setPlayerBottomLayout(it) }
                    )
                    ListPreference(
                        title = stringResource(R.string.tsuki_mini_player_style_title),
                        subtitle = stringResource(R.string.tsuki_mini_player_style_sub),
                        icon = Icons.Rounded.ViewStream,
                        selectedValue = custom.miniPlayerStyle.name,
                        entries = listOf(
                            stringResource(R.string.tsuki_mini_player_pill) to MiniPlayerStyle.FLOATING_PILL.id,
                            stringResource(R.string.tsuki_mini_player_tint) to MiniPlayerStyle.ARTWORK_TINT.id,
                            stringResource(R.string.tsuki_mini_player_compact) to MiniPlayerStyle.COMPACT_DOCK.id
                        ),
                        onValueChange = { viewModel.setMiniPlayerStyle(it) }
                    )
                    ListPreference(
                        title = stringResource(R.string.tsuki_mini_player_min_mode_title),
                        subtitle = stringResource(R.string.tsuki_mini_player_min_mode_sub),
                        icon = Icons.Rounded.Album,
                        selectedValue = custom.miniPlayerMinimizedMode.name,
                        entries = listOf(
                            stringResource(R.string.tsuki_mini_player_min_nav_disc) to MiniPlayerMinimizedMode.NAV_BAR_DISC.id,
                            stringResource(R.string.tsuki_mini_player_min_corner) to MiniPlayerMinimizedMode.CORNER_BUBBLE.id
                        ),
                        onValueChange = { viewModel.setMiniPlayerMinimizedMode(it) }
                    )
                    TogglePreference(
                        title = stringResource(R.string.tsuki_mini_player_auto_min_title),
                        subtitle = stringResource(R.string.tsuki_mini_player_auto_min_sub),
                        icon = Icons.Rounded.SwapVert,
                        checked = custom.miniPlayerAutoMinimizeOnScroll,
                        onCheckedChange = { viewModel.setMiniPlayerAutoMinimizeOnScroll(it) }
                    )
                    TogglePreference(
                        title = stringResource(R.string.tsuki_player_utility_row_title),
                        subtitle = stringResource(R.string.tsuki_player_utility_row_sub),
                        icon = Icons.Rounded.ViewStream,
                        checked = custom.showUtilityRow,
                        onCheckedChange = { viewModel.setPlayerShowUtilityRow(it) }
                    )
                }
            }
        }
    }
}

