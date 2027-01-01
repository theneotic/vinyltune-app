package com.theneotic.vinyltune.ui.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MotionPhotosAuto
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.theneotic.vinyltune.ui.theme.*
import kotlin.math.roundToInt

private enum class StudioSection(val label: String) {
    THEME("Theme"),
    PLAYER("Player"),
    LAYOUT("Layout"),
    DISPLAY("Display")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceStudioScreen(
    appearance: VinyltuneAppearance,
    onAppearanceChanged: (VinyltuneAppearance) -> Unit,
    onOpenIconPack: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var activeSection by remember { mutableStateOf(StudioSection.THEME) }
    val effectiveAccent = MaterialTheme.colorScheme.primary

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (onBack != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(
                    "Appearance",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { onAppearanceChanged(VinyltuneAppearance()) }) {
                    Text("Reset", fontSize = 13.sp)
                }
            }
        }

        // Compact live theme preview
        CompactPreviewCard(
            appearance = appearance,
            accent = effectiveAccent,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )

        // 4 Clean Section Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StudioSection.entries.forEach { sec ->
                FilterChip(
                    selected = activeSection == sec,
                    onClick = { activeSection = sec },
                    label = { Text(sec.label, fontSize = 12.sp, fontWeight = FontWeight.Medium) }
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AnimatedContent(
                targetState = activeSection,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "studio_tab"
            ) { section ->
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (section) {
                        StudioSection.THEME -> {
                            CompactCard("Presets") {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    UiStylePreset.entries.forEach { preset ->
                                        FilterChip(
                                            selected = false,
                                            onClick = { onAppearanceChanged(appearance.applyPreset(preset)) },
                                            label = { Text(preset.title, fontSize = 12.sp) }
                                        )
                                    }
                                }
                            }

                            CompactCard("Theme Mode") {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ThemeMode.entries.forEach { mode ->
                                        FilterChip(
                                            selected = appearance.themeMode == mode,
                                            onClick = { onAppearanceChanged(appearance.copy(themeMode = mode)) },
                                            label = { Text(mode.displayName, fontSize = 12.sp) }
                                        )
                                    }
                                }
                            }

                            CompactCard("Color & Dynamic Sync") {
                                CompactSwitch(
                                    title = "Sync theme with playing song",
                                    checked = appearance.dynamicAlbumColorsEnabled
                                ) {
                                    onAppearanceChanged(appearance.copy(dynamicAlbumColorsEnabled = it))
                                }
                                Spacer(Modifier.height(6.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AccentPalette.entries.forEach { palette ->
                                        val isSelected = !appearance.dynamicAlbumColorsEnabled &&
                                            appearance.customColorHex == null &&
                                            appearance.accentPalette == palette
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(palette.primaryColor)
                                                .border(
                                                    width = if (isSelected) 2.5.dp else 1.dp,
                                                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.2f),
                                                    shape = CircleShape
                                                )
                                                .clickable {
                                                    onAppearanceChanged(
                                                        appearance.copy(
                                                            accentPalette = palette,
                                                            customColorHex = null,
                                                            dynamicAlbumColorsEnabled = false
                                                        )
                                                    )
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isSelected) {
                                                Icon(Icons.Rounded.Check, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        StudioSection.PLAYER -> {
                            CompactCard("Player Style") {
                                PlayerDesignStyle.entries.forEach { style ->
                                    val selected = appearance.playerDesignStyle == style
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                                else Color.Transparent
                                            )
                                            .clickable { onAppearanceChanged(appearance.copy(playerDesignStyle = style)) }
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = selected,
                                            onClick = { onAppearanceChanged(appearance.copy(playerDesignStyle = style)) }
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(style.displayName, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                            Text(
                                                style.subtitle,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            CompactCard("Mini-Player") {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    MiniPlayerStyle.entries.forEach { style ->
                                        FilterChip(
                                            selected = appearance.miniPlayerStyle == style,
                                            onClick = { onAppearanceChanged(appearance.copy(miniPlayerStyle = style)) },
                                            label = { Text(style.displayName, fontSize = 12.sp) }
                                        )
                                    }
                                }
                                CompactSwitch("Inner accent glow", appearance.miniPlayerGlowEnabled) {
                                    onAppearanceChanged(appearance.copy(miniPlayerGlowEnabled = it))
                                }
                            }

                            CompactCard("Lyrics & Scrubber") {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ScrubberStyle.entries.forEach { s ->
                                        FilterChip(
                                            selected = appearance.scrubberStyle == s,
                                            onClick = { onAppearanceChanged(appearance.copy(scrubberStyle = s)) },
                                            label = { Text(s.displayName, fontSize = 12.sp) }
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    LyricsVisualStyle.entries.forEach { l ->
                                        FilterChip(
                                            selected = appearance.lyricsVisualStyle == l,
                                            onClick = { onAppearanceChanged(appearance.copy(lyricsVisualStyle = l)) },
                                            label = { Text(l.displayName, fontSize = 12.sp) }
                                        )
                                    }
                                }
                            }
                        }

                        StudioSection.LAYOUT -> {
                            CompactCard("Navigation Bar") {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    NavBarStyle.entries.forEach { nav ->
                                        FilterChip(
                                            selected = appearance.navBarStyle == nav,
                                            onClick = { onAppearanceChanged(appearance.copy(navBarStyle = nav)) },
                                            label = { Text(nav.displayName, fontSize = 12.sp) }
                                        )
                                    }
                                }
                            }

                            CompactCard("Home Sections") {
                                CompactSwitch("Quick Picks", appearance.showHomeQuickPicks) {
                                    onAppearanceChanged(appearance.copy(showHomeQuickPicks = it))
                                }
                                CompactSwitch("Mood & Genre Chips", appearance.showHomeMoodsGenres) {
                                    onAppearanceChanged(appearance.copy(showHomeMoodsGenres = it))
                                }
                                CompactSwitch("Recent Plays", appearance.showHomeRecentPlays) {
                                    onAppearanceChanged(appearance.copy(showHomeRecentPlays = it))
                                }
                                CompactSwitch("Top Picks", appearance.showHomeTopPicksCanvas) {
                                    onAppearanceChanged(appearance.copy(showHomeTopPicksCanvas = it))
                                }
                            }

                            CompactCard("Player Controls") {
                                CompactSwitch("Volume Bar", appearance.showVolumeBar) {
                                    onAppearanceChanged(appearance.copy(showVolumeBar = it))
                                }
                                CompactSwitch("Animated Canvas Art", appearance.animatedCanvasEnabled) {
                                    onAppearanceChanged(appearance.copy(animatedCanvasEnabled = it))
                                }
                            }
                        }

                        StudioSection.DISPLAY -> {
                            CompactCard("Typography & Icons") {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    AppFontStyle.entries.forEach { font ->
                                        FilterChip(
                                            selected = appearance.appFontStyle == font,
                                            onClick = { onAppearanceChanged(appearance.copy(appFontStyle = font)) },
                                            label = { Text(font.displayName, fontSize = 12.sp) }
                                        )
                                    }
                                }
                                TextButton(onClick = onOpenIconPack, modifier = Modifier.padding(top = 4.dp)) {
                                    Text("App Icon & Packs", fontSize = 13.sp)
                                }
                            }

                            CompactCard("Glass & Motion") {
                                CompactSwitch("Liquid Glass Effect", appearance.liquidGlassEnabled) {
                                    onAppearanceChanged(appearance.copy(liquidGlassEnabled = it))
                                }
                                Text(
                                    text = "Blur Intensity: ${(appearance.blurStrength * 100).roundToInt()}%",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                                Slider(
                                    value = appearance.blurStrength,
                                    onValueChange = { onAppearanceChanged(appearance.copy(blurStrength = it)) },
                                    valueRange = 0f..1f
                                )
                                CompactSwitch("Reduce Animations", appearance.reduceAnimation) {
                                    onAppearanceChanged(appearance.copy(reduceAnimation = it))
                                }
                                CompactSwitch("Always-On Display", appearance.aodEnabled) {
                                    onAppearanceChanged(appearance.copy(aodEnabled = it))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun CompactPreviewCard(
    appearance: VinyltuneAppearance,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when (appearance.playerDesignStyle) {
                        PlayerDesignStyle.VINYL_TURNTABLE -> Icons.Rounded.Album
                        PlayerDesignStyle.CLASSIC_COVER -> Icons.Rounded.LibraryMusic
                        PlayerDesignStyle.MOTION_CANVAS -> Icons.Rounded.MotionPhotosAuto
                        PlayerDesignStyle.LYRICS_FOCUS -> Icons.Rounded.Lyrics
                        PlayerDesignStyle.QUEUE_FIRST -> Icons.AutoMirrored.Rounded.QueueMusic
                        PlayerDesignStyle.APPLE_SLEEVE -> Icons.Rounded.MusicNote
                        PlayerDesignStyle.BC_DEFAULT_MESH -> Icons.Rounded.BlurOn
                    },
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = appearance.playerDesignStyle.displayName,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (appearance.dynamicAlbumColorsEnabled) {
                        "Dynamic song colors • ${appearance.themeMode.displayName}"
                    } else {
                        "${appearance.accentPalette.displayName} • ${appearance.themeMode.displayName}"
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CompactCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun CompactSwitch(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
