package com.example.tsuki.ui.screens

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

@Composable
private fun ArtworkStyleOptionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val border = if (selected) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = border
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PlayerLivePreviewCard(
    custom: PlayerCustomizationConfig,
    progressBarStyle: ProgressBarStyle
) {
    val liveColors by PlayerColorManager.currentColors.collectAsStateWithLifecycle()
    val hasLiveColors = liveColors != PlayerColorManager.Default
    val previewPalette = if (hasLiveColors) {
        liveColors.backdrop
    } else {
        PlayerBackdropPalette(
            primary = Color(0xFF7B4DFF),
            secondary = Color(0xFFE0568F),
            tertiary = Color(0xFFFF9E64),
            quaternary = Color(0xFF1A1628)
        )
    }
    val previewAccent = if (hasLiveColors) liveColors.accent else Color(0xFFD9C6FF)
    val previewCorner by animateDpAsState(
        targetValue = (custom.artworkCornerDp * 0.45f).dp,
        animationSpec = tween(220),
        label = "previewCorner"
    )
    val previewBarHeight by animateDpAsState(
        targetValue = when (progressBarStyle) {
            ProgressBarStyle.THICK -> 6.dp
            ProgressBarStyle.MINIMAL -> 1.5.dp
            ProgressBarStyle.WAVY -> 3.5.dp
            ProgressBarStyle.STANDARD -> 3.dp
        },
        animationSpec = tween(200),
        label = "previewBar"
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.tsuki_player_custom_preview),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(
            modifier = Modifier
                .width(196.dp)
                .aspectRatio(0.54f),
            shape = RoundedCornerShape(26.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            tonalElevation = 4.dp
        ) {
            if (custom.nowPlayingStyle == NowPlayingStyle.AOD) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "12:45",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Light),
                            color = Color.White
                        )
                        Text(
                            text = "TSuki Player",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.68f)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(previewAccent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    PlayerBackgroundV9(
                        dominantColor = previewPalette.primary,
                        accentColor = previewAccent,
                        backdropPalette = previewPalette,
                        style = custom.backgroundStyle,
                        isPlaying = true,
                        intensity = custom.backdropIntensity,
                        motionEnabled = custom.backgroundMotionEnabled,
                        modifier = Modifier.fillMaxSize()
                    )

                    val showImmersive = custom.artworkStyle == PlayerArtworkStyle.IMMERSIVE &&
                        custom.nowPlayingStyle != NowPlayingStyle.CANVAS

                    if (showImmersive) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(custom.immersiveHeroHeight.fraction)
                                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                .drawWithContent {
                                    drawContent()
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            0.0f to Color.Black,
                                            0.55f to Color.Black,
                                            0.84f to Color.Black.copy(alpha = 0.28f),
                                            1.0f to Color.Transparent
                                        ),
                                        blendMode = BlendMode.DstIn
                                    )
                                }
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            previewPalette.tertiary,
                                            previewPalette.secondary,
                                            previewPalette.primary
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.45f),
                                modifier = Modifier.size(44.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .width(34.dp)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.45f))
                        )

                        if (!showImmersive) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.76f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(previewCorner))
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(
                                                previewPalette.tertiary,
                                                previewPalette.secondary,
                                                previewPalette.primary
                                            )
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.7f),
                                    modifier = Modifier.size(34.dp)
                                )
                                if (custom.animatedArtworkEnabled) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(12.dp)
                                    )
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = if (custom.titleAlignment == PlayerTitleAlignment.CENTER) {
                                    Alignment.CenterHorizontally
                                } else {
                                    Alignment.Start
                                },
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.68f)
                                        .height(8.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.90f))
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.45f)
                                        .height(6.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.56f))
                                )
                            }

                            if (progressBarStyle == ProgressBarStyle.WAVY) {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                ) {
                                    val midY = size.height / 2f
                                    val activeEnd = size.width * 0.62f
                                    val path = Path().apply {
                                        moveTo(0f, midY)
                                        var x = 0f
                                        while (x <= activeEnd) {
                                            val y = midY + sin(x * 0.18f) * 2.4.dp.toPx()
                                            lineTo(x, y)
                                            x += 2f
                                        }
                                    }
                                    drawPath(
                                        path = path,
                                        color = previewAccent,
                                        style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                    drawLine(
                                        color = Color.White.copy(alpha = 0.24f),
                                        start = androidx.compose.ui.geometry.Offset(activeEnd, midY),
                                        end = androidx.compose.ui.geometry.Offset(size.width, midY),
                                        strokeWidth = 2.4.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(previewBarHeight)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.24f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.62f)
                                            .fillMaxHeight()
                                            .clip(CircleShape)
                                            .background(previewAccent)
                                    )
                                }
                            }

                            when (custom.controlsStyle) {
                                PlayerControlsStyle.CIRCULAR -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SkipPrevious,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.88f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(previewAccent),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                tint = Color.Black,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.SkipNext,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.88f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                PlayerControlsStyle.GLASS -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(26.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.14f))
                                                .border(0.8.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SkipPrevious,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1.2f)
                                                .height(26.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(previewAccent.copy(alpha = 0.35f))
                                                .border(0.8.dp, previewAccent.copy(alpha = 0.75f), RoundedCornerShape(10.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(26.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.14f))
                                                .border(0.8.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SkipNext,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }

                                PlayerControlsStyle.PILL -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(26.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SkipPrevious,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1.2f)
                                                .height(26.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(previewAccent),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                tint = Color.Black,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(26.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SkipNext,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(visible = custom.showVolumeSlider) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.65f),
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(2.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.25f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(0.72f)
                                                .fillMaxHeight()
                                                .clip(CircleShape)
                                                .background(previewAccent)
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(visible = custom.showUtilityRow || custom.bottomLayout == PlayerBottomLayout.COMPACT_ONE_ROW) {
                                val tileShape = when (custom.controlsStyle) {
                                    PlayerControlsStyle.CIRCULAR -> CircleShape
                                    PlayerControlsStyle.GLASS -> RoundedCornerShape(4.dp)
                                    PlayerControlsStyle.PILL -> CircleShape
                                }
                                val tileBorder = if (custom.controlsStyle == PlayerControlsStyle.GLASS) {
                                    Modifier.border(0.6.dp, Color.White.copy(alpha = 0.35f), tileShape)
                                } else Modifier
                                val tileBg = if (custom.controlsStyle == PlayerControlsStyle.GLASS) {
                                    Color.White.copy(alpha = 0.16f)
                                } else {
                                    Color.White.copy(alpha = 0.38f)
                                }

                                if (custom.bottomLayout == PlayerBottomLayout.COMPACT_ONE_ROW) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(width = if (custom.controlsStyle == PlayerControlsStyle.CIRCULAR) 8.dp else 12.dp, height = 8.dp)
                                                .clip(tileShape)
                                                .background(tileBg)
                                                .then(tileBorder)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(width = 24.dp, height = 8.dp)
                                                .clip(tileShape)
                                                .background(tileBg)
                                                .then(tileBorder)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(width = if (custom.controlsStyle == PlayerControlsStyle.CIRCULAR) 8.dp else 12.dp, height = 8.dp)
                                                .clip(tileShape)
                                                .background(tileBg)
                                                .then(tileBorder)
                                        )
                                    }
                                } else {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        repeat(if (custom.showUtilityRow) 2 else 1) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = if (custom.controlsStyle == PlayerControlsStyle.CIRCULAR) {
                                                    Arrangement.SpaceEvenly
                                                } else {
                                                    Arrangement.spacedBy(4.dp)
                                                },
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                repeat(4) {
                                                    Box(
                                                        modifier = if (custom.controlsStyle == PlayerControlsStyle.CIRCULAR) {
                                                            Modifier
                                                                .size(8.dp)
                                                                .clip(tileShape)
                                                                .background(tileBg)
                                                        } else {
                                                            Modifier
                                                                .weight(1f)
                                                                .height(8.dp)
                                                                .clip(tileShape)
                                                                .background(tileBg)
                                                                .then(tileBorder)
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
            }
        }
    }
}
