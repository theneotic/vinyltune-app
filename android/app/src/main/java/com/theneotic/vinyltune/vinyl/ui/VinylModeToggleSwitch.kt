package com.theneotic.vinyltune.vinyl.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.theneotic.vinyltune.vinyl.model.ExperienceConfig
import com.theneotic.vinyltune.vinyl.model.ExperiencePreset
import com.theneotic.vinyltune.vinyl.model.SurfaceStyle
import com.theneotic.vinyltune.vinyl.model.VinylGraphicsTier
import com.theneotic.vinyltune.vinyl.theme.VinylModeManager

/**
 * Compact hardware-styled toggle switch:
 * - Tap: toggles `playerStyle` between Modern (Liquid Glass) and Vinyl Deck instantly.
 * - Long-press: opens the full Experience Mode bottom sheet (presets + per-surface overrides).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VinylModeToggleSwitch(
    modifier: Modifier = Modifier,
    onOpenStudio: (() -> Unit)? = null,
    compact: Boolean = false,
) {
    val experience by VinylModeManager.experience.collectAsState()
    val isVinyl = experience.playerStyle == SurfaceStyle.VINYL
    val haptic = LocalHapticFeedback.current
    var showSheet by remember { mutableStateOf(false) }

    val thumbOffset by animateDpAsState(
        targetValue = if (isVinyl) 20.dp else 2.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "vinylToggleThumb",
    )
    val trackColor by animateColorAsState(
        targetValue = if (isVinyl) Color(0xFF8C3B22) else Color(0x33FFFFFF),
        label = "vinylToggleTrack",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isVinyl) Color(0xFFFF8C5A) else Color(0x44FFFFFF),
        label = "vinylToggleBorder",
    )

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0x66161412))
            .border(1.dp, borderColor.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
            .combinedClickable(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    VinylModeManager.togglePlayerStyle()
                },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    showSheet = true
                },
            )
            .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        if (!compact) {
            Text(
                text = if (isVinyl) "VINYL" else "GLASS",
                color = if (isVinyl) Color(0xFFFFD3B8) else Color(0xFFDDE3EA),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
            )
        }
        Box(
            modifier = Modifier
                .width(42.dp)
                .height(22.dp)
                .clip(CircleShape)
                .background(trackColor),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(
                        if (isVinyl) {
                            Brush.radialGradient(listOf(Color(0xFFFFD27D), Color(0xFFB56E22)))
                        } else {
                            Brush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0xFFB8C2CE)))
                        }
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (isVinyl) {
                    Icon(
                        imageVector = Icons.Rounded.Album,
                        contentDescription = null,
                        tint = Color(0xFF2B180A),
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
    }

    if (showSheet) {
        ExperienceModeSheet(
            onDismiss = { showSheet = false },
            onOpenStudio = onOpenStudio?.let { open ->
                {
                    showSheet = false
                    open()
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExperienceModeSheet(
    onDismiss: () -> Unit,
    onOpenStudio: (() -> Unit)? = null,
) {
    val current by VinylModeManager.experience.collectAsState()
    var draft by remember(current) { mutableStateOf(current) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF141312),
        contentColor = Color.White,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "EXPERIENCE MODE",
                        color = Color(0xFFE6C28B),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp,
                    )
                    Text(
                        text = "Switch surfaces live — zero audio interruption",
                        color = Color(0xFF9C9892),
                        fontSize = 12.sp,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color(0xFFB5B0A8))
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            val presets = listOf(
                ExperiencePreset.MODERN to Color(0xFF4FC3F7),
                ExperiencePreset.HYBRID_DECK to Color(0xFFE6C28B),
                ExperiencePreset.FULL_VINYL to Color(0xFFFF7A45),
                ExperiencePreset.CUSTOM to Color(0xFFB39DDB),
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                presets.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEach { (preset, accent) ->
                            val selected = draft.preset == preset
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) accent.copy(alpha = 0.14f) else Color(0xFF1F1D1B))
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) accent else Color(0x28FFFFFF),
                                        shape = RoundedCornerShape(14.dp),
                                    )
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        draft = if (preset == ExperiencePreset.CUSTOM) {
                                            draft.copy(preset = ExperiencePreset.CUSTOM)
                                        } else {
                                            ExperienceConfig.fromPreset(preset).copy(
                                                graphicsTier = draft.graphicsTier,
                                                enableLandscapeDualDeck = draft.enableLandscapeDualDeck,
                                            )
                                        }
                                    }
                                    .padding(12.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = preset.displayName.uppercase(),
                                        color = if (selected) accent else Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (selected) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(accent),
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(5.dp))
                                Text(
                                    text = preset.description,
                                    color = Color(0xFFA8A39C),
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = Color(0x1FFFFFFF))
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "PER-SURFACE STYLE",
                color = Color(0xFF9C9892),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
            )
            Spacer(modifier = Modifier.height(8.dp))

            SurfaceStyleRow("Now Playing Deck", draft.playerStyle) {
                draft = draft.copy(preset = ExperiencePreset.CUSTOM, playerStyle = it)
            }
            SurfaceStyleRow("Mini-Player", draft.miniPlayerStyle) {
                draft = draft.copy(preset = ExperiencePreset.CUSTOM, miniPlayerStyle = it)
            }
            SurfaceStyleRow("Home & Library Crates", draft.homeAndLibraryStyle) {
                draft = draft.copy(preset = ExperiencePreset.CUSTOM, homeAndLibraryStyle = it)
            }
            SurfaceStyleRow("Lock-Screen AOD", draft.aodStyle) {
                draft = draft.copy(preset = ExperiencePreset.CUSTOM, aodStyle = it)
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = Color(0x1FFFFFFF))
            Spacer(modifier = Modifier.height(8.dp))

            ToggleOptionRow(
                title = "Analog Vinyl Audio Warmth",
                subtitle = "Optional tube saturation & speed-coupled crackle DSP",
                checked = draft.enableVinylAnalogDsp,
                onCheckedChange = { draft = draft.copy(enableVinylAnalogDsp = it) },
            )
            ToggleOptionRow(
                title = "1000x Pro AGSL Shaders",
                subtitle = "Gyro bowtie sheen, liquid slosh & stylus refraction (API 33+)",
                checked = draft.graphicsTier == VinylGraphicsTier.PRO_AGSL_1000X,
                onCheckedChange = {
                    draft = draft.copy(
                        graphicsTier = if (it) VinylGraphicsTier.PRO_AGSL_1000X else VinylGraphicsTier.CLASSIC_2D
                    )
                },
            )
            ToggleOptionRow(
                title = "Landscape Dual-Deck DJ",
                subtitle = "Show twin turntables & crossfader when rotating sideways",
                checked = draft.enableLandscapeDualDeck,
                onCheckedChange = { draft = draft.copy(enableLandscapeDualDeck = it) },
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (onOpenStudio != null) {
                    Button(
                        onClick = {
                            VinylModeManager.updateExperience(draft)
                            onOpenStudio()
                        },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF262320),
                            contentColor = Color(0xFFE6C28B),
                        ),
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Vinyl Studio", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        VinylModeManager.updateExperience(draft)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFD4A35A),
                        contentColor = Color(0xFF1A1208),
                    ),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Apply Mode", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SurfaceStyleRow(
    label: String,
    value: SurfaceStyle,
    onChange: (SurfaceStyle) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color(0xFFE6E2DC), fontSize = 13.sp)
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xFF22201E))
                .padding(2.dp),
        ) {
            listOf(SurfaceStyle.MODERN to "Glass", SurfaceStyle.VINYL to "Vinyl").forEach { (style, text) ->
                val active = value == style
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (active) {
                                if (style == SurfaceStyle.VINYL) Color(0xFFB3532F) else Color(0xFF2A6F8E)
                            } else Color.Transparent
                        )
                        .clickable { onChange(style) }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = text,
                        color = if (active) Color.White else Color(0xFF9E9A94),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun ToggleOptionRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = Color(0xFF918D87), fontSize = 11.sp, lineHeight = 14.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF1A1208),
                checkedTrackColor = Color(0xFFD4A35A),
                uncheckedThumbColor = Color(0xFF9C9892),
                uncheckedTrackColor = Color(0xFF2B2825),
            ),
        )
    }
}
