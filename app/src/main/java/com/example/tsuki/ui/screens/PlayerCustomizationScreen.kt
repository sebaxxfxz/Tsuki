package com.example.tsuki.ui.screens

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Height
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SmartButton
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewStream
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.tsuki.R
import com.example.tsuki.ui.components.settings.PreferenceIcon
import com.example.tsuki.ui.components.settings.SliderPreference
import com.example.tsuki.ui.components.settings.TogglePreference
import com.example.tsuki.ui.components.settings.settingsSegment
import com.example.tsuki.ui.player.ImmersiveHeroHeight
import com.example.tsuki.ui.player.MiniPlayerMinimizedMode
import com.example.tsuki.ui.player.MiniPlayerStyle
import com.example.tsuki.ui.player.PlayerArtworkStyle
import com.example.tsuki.ui.player.PlayerBackdropIntensity
import com.example.tsuki.ui.player.PlayerBackgroundStyle
import com.example.tsuki.ui.player.PlayerBottomLayout
import com.example.tsuki.ui.player.PlayerControlsStyle
import com.example.tsuki.ui.player.PlayerCustomizationConfig
import com.example.tsuki.ui.player.PlayerCustomizationPreset
import com.example.tsuki.ui.player.PlayerTitleAlignment
import com.example.tsuki.ui.player.presetSpec
import com.example.tsuki.ui.viewmodels.SettingsUiState
import com.example.tsuki.ui.viewmodels.SettingsViewModel
import java.util.Locale

private enum class PlayerCustomSection(@StringRes val labelRes: Int, val icon: ImageVector) {
    ARTWORK(R.string.tsuki_player_custom_section_artwork, Icons.Rounded.Album),
    BACKDROP(R.string.tsuki_player_custom_section_backdrop, Icons.Rounded.Palette),
    CONTROLS(R.string.tsuki_player_custom_section_controls, Icons.Rounded.Tune),
    MINI(R.string.tsuki_player_custom_section_mini, Icons.Rounded.ViewStream)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerCustomizationScreen(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var section by rememberSaveable { mutableStateOf(PlayerCustomSection.ARTWORK) }
    val pinPreview = LocalConfiguration.current.screenHeightDp >= 600
    val header: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PlayerCustomHero(state = state, onPresetClick = { viewModel.applyPlayerCustomizationPreset(it) })
            PlayerSectionSelector(selected = section, onSelect = { section = it })
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.tsuki_player_custom_title),
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.common_back)
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.resetPlayerCustomization() }, shapes = IconButtonDefaults.shapes()) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = stringResource(R.string.tsuki_player_custom_reset)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .padding(horizontal = 16.dp)
        ) {
            if (pinPreview) header()
            val fadeSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
            AnimatedContent(
                targetState = section,
                transitionSpec = { fadeIn(fadeSpec) togetherWith fadeOut(fadeSpec) },
                label = "playerCustomSection",
                modifier = Modifier.weight(1f)
            ) { current ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = 12.dp,
                        bottom = innerPadding.calculateBottomPadding() + 120.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!pinPreview) item(key = "header") { header() }
                    item(key = "options") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.extraLarge)
                                .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
                            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
                        ) {
                            when (current) {
                                PlayerCustomSection.ARTWORK -> ArtworkOptions(state.playerCustomization, viewModel)
                                PlayerCustomSection.BACKDROP -> BackdropOptions(state.playerCustomization, viewModel)
                                PlayerCustomSection.CONTROLS -> ControlsOptions(state, viewModel)
                                PlayerCustomSection.MINI -> MiniPlayerOptions(state.playerCustomization, viewModel)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerCustomHero(
    state: SettingsUiState,
    onPresetClick: (PlayerCustomizationPreset) -> Unit
) {
    val presets = listOf(
        PlayerCustomizationPreset.TSUKI to R.string.tsuki_player_preset_tsuki,
        PlayerCustomizationPreset.IMMERSIVE to R.string.tsuki_player_preset_immersive,
        PlayerCustomizationPreset.APPLE to R.string.tsuki_player_preset_apple,
        PlayerCustomizationPreset.AMOLED to R.string.tsuki_player_preset_amoled
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val previewLabel = stringResource(R.string.tsuki_player_custom_preview)
            PlayerLivePreviewCard(
                custom = state.playerCustomization,
                progressBarStyle = state.progressBarStyle,
                modifier = Modifier.clearAndSetSemantics { contentDescription = previewLabel }
            )
            Column(
                modifier = Modifier.weight(1f).selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { (preset, labelRes) ->
                    val spec = presetSpec(preset)
                    ToggleButton(
                        checked = state.playerCustomization == spec.first && state.progressBarStyle == spec.second,
                        onCheckedChange = { onPresetClick(preset) },
                        shapes = ToggleButtonDefaults.shapesFor(ButtonDefaults.MinHeight),
                        colors = ToggleButtonDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .semantics { role = Role.RadioButton }
                    ) {
                        Text(text = stringResource(labelRes), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerSectionSelector(
    selected: PlayerCustomSection,
    onSelect: (PlayerCustomSection) -> Unit
) {
    val sections = PlayerCustomSection.entries
    Row(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        sections.forEachIndexed { index, section ->
            val isSelected = section == selected
            val label = stringResource(section.labelRes)
            val weight by animateFloatAsState(
                targetValue = if (isSelected) 2.8f else 1f,
                animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                label = "playerSectionWeight"
            )
            ToggleButton(
                checked = isSelected,
                onCheckedChange = { onSelect(section) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    sections.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier
                    .weight(weight)
                    .heightIn(min = 48.dp)
                    .semantics { role = Role.RadioButton }
            ) {
                Icon(
                    imageVector = section.icon,
                    contentDescription = label.takeUnless { isSelected },
                    modifier = Modifier.size(20.dp)
                )
                if (isSelected) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = label,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChoicePreference(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selectedValue: String,
    entries: List<Pair<String, String>>,
    onValueChange: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .settingsSegment()
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            PreferenceIcon(icon = icon)
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            entries.forEach { (label, value) ->
                ToggleButton(
                    checked = value == selectedValue,
                    onCheckedChange = { if (value != selectedValue) onValueChange(value) },
                    shapes = ToggleButtonDefaults.shapesFor(ButtonDefaults.MinHeight),
                    colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                    modifier = Modifier.semantics { role = Role.RadioButton }
                ) {
                    Text(text = label)
                }
            }
        }
    }
}

@Composable
private fun ArtworkOptions(custom: PlayerCustomizationConfig, viewModel: SettingsViewModel) {
    Row(
        modifier = Modifier
            .settingsSegment()
            .fillMaxWidth()
            .padding(16.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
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

    if (custom.artworkStyle == PlayerArtworkStyle.SQUARE) {
        SliderPreference(
            title = stringResource(R.string.tsuki_player_artwork_corner_title),
            subtitle = stringResource(R.string.tsuki_player_artwork_corner_sub),
            value = custom.artworkCornerDp,
            onValueChange = { viewModel.setPlayerArtworkCornerDp(it) },
            valueRange = PlayerCustomizationConfig.MIN_ARTWORK_CORNER_DP..PlayerCustomizationConfig.MAX_ARTWORK_CORNER_DP,
            valueFormatter = { String.format(Locale.US, "%.0f dp", it) }
        )
    }

    if (custom.artworkStyle == PlayerArtworkStyle.IMMERSIVE) {
        ChoicePreference(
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

    if (custom.artworkTransitionEnabled) {
        TogglePreference(
            title = stringResource(R.string.tsuki_player_mini_art_transition_title),
            subtitle = stringResource(R.string.tsuki_player_mini_art_transition_sub),
            icon = Icons.Rounded.Animation,
            checked = custom.artworkTransitionMiniPlayer,
            onCheckedChange = { viewModel.setPlayerMiniArtworkTransitionEnabled(it) }
        )
    }
}

@Composable
private fun BackdropOptions(custom: PlayerCustomizationConfig, viewModel: SettingsViewModel) {
    ChoicePreference(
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

    if (custom.backgroundStyle != PlayerBackgroundStyle.AMOLED) {
        ChoicePreference(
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

    if (
        custom.backgroundStyle == PlayerBackgroundStyle.MESH ||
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

    ChoicePreference(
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

@Composable
private fun ControlsOptions(state: SettingsUiState, viewModel: SettingsViewModel) {
    val custom = state.playerCustomization
    ChoicePreference(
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
    ChoicePreference(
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
    ChoicePreference(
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
    ChoicePreference(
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
    TogglePreference(
        title = stringResource(R.string.tsuki_player_utility_row_title),
        subtitle = stringResource(R.string.tsuki_player_utility_row_sub),
        icon = Icons.Rounded.ViewStream,
        checked = custom.showUtilityRow,
        onCheckedChange = { viewModel.setPlayerShowUtilityRow(it) }
    )
}

@Composable
private fun MiniPlayerOptions(custom: PlayerCustomizationConfig, viewModel: SettingsViewModel) {
    ChoicePreference(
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
    ChoicePreference(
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
}
