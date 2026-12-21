package com.theneotic.vinyltune.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.theneotic.vinyltune.ui.theme.*
import kotlin.math.roundToInt

private enum class StudioSection(val label: String) {
    PRESETS("Presets"),
    COLORS("Colors & Font"),
    PLAYER("Player & Blur"),
    LAYOUT("Layout & Modules"),
    LYRICS("Lyrics UI"),
    FEATURES("Features & Providers"),
    AOD("AOD & Motion")
}

@Composable
fun AppearanceStudioScreen(
    appearance: VinyltuneAppearance,
    onAppearanceChanged: (VinyltuneAppearance) -> Unit,
    onOpenIconPack: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activeSection by remember { mutableStateOf(StudioSection.PRESETS) }
    var hexInput by remember(appearance.customColorHex) {
        mutableStateOf(appearance.customColorHex ?: "")
    }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonText by remember { mutableStateOf("") }

    val fontPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onAppearanceChanged(
                appearance.copy(
                    appFontStyle = AppFontStyle.CUSTOM_TTF,
                    customFontUri = it.toString()
                )
            )
            Toast.makeText(context, "Custom font selected", Toast.LENGTH_SHORT).show()
        }
    }

    val effectiveAccent = remember(appearance) {
        appearance.customColorHex?.let {
            runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull()
        } ?: appearance.accentPalette.primaryColor
    }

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
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Spacer(Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Appearance & UI/UX Studio",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        "Build and customize every layer of Vinyltune",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = { onAppearanceChanged(VinyltuneAppearance()) }) {
                    Text("Reset")
                }
            }
        }

        // Live Interactive App Mockup Preview
        LiveAppearancePreviewCard(
            appearance = appearance,
            accent = effectiveAccent,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )

        // Section Selector Pills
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

        // Studio Scroll Content
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AnimatedContent(targetState = activeSection, label = "studioSection") { section ->
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (section) {
                        StudioSection.PRESETS -> {
                            StudioGroupCard("One-Tap Starter Themes") {
                                UiStylePreset.entries.forEach { preset ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { onAppearanceChanged(appearance.applyPreset(preset)) }
                                            .padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(preset.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                            Text(preset.subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                                    }
                                }
                            }

                            StudioGroupCard("Share, Backup & Import Custom Build") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val json = appearance.exportJson()
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("Vinyltune UI Preset", json))
                                            Toast.makeText(context, "UI preset JSON copied to clipboard", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Copy JSON", fontSize = 12.sp)
                                    }
                                    Button(
                                        onClick = { showImportDialog = true },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Import JSON", fontSize = 12.sp)
                                    }
                                }
                            }
                        }

                        StudioSection.COLORS -> {
                            StudioGroupCard("Base Design Language") {
                                FlowChipGroup(
                                    items = BaseDesignLanguage.entries,
                                    selected = appearance.baseDesignLanguage,
                                    labelOf = { it.displayName },
                                    onSelect = { lang ->
                                        onAppearanceChanged(
                                            appearance.copy(
                                                baseDesignLanguage = lang,
                                                liquidGlassEnabled = lang == BaseDesignLanguage.FROSTED_GLASS,
                                                reduceDynamicBlur = lang == BaseDesignLanguage.FLAT_MINIMAL
                                            )
                                        )
                                    }
                                )
                                Text(
                                    appearance.baseDesignLanguage.subtitle,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            StudioGroupCard("Surface Theme Mode") {
                                FlowChipGroup(
                                    items = ThemeMode.entries,
                                    selected = appearance.themeMode,
                                    labelOf = { it.displayName },
                                    onSelect = { onAppearanceChanged(appearance.copy(themeMode = it)) }
                                )
                                if (appearance.themeMode == ThemeMode.SCHEDULED) {
                                    StudioSliderRow(
                                        label = "Dark Mode Starts (${appearance.darkStartHour}:00)",
                                        value = appearance.darkStartHour.toFloat(),
                                        range = 0f..23f,
                                        onValueChange = { onAppearanceChanged(appearance.copy(darkStartHour = it.roundToInt())) }
                                    )
                                    StudioSliderRow(
                                        label = "Dark Mode Ends (${appearance.darkEndHour}:00)",
                                        value = appearance.darkEndHour.toFloat(),
                                        range = 0f..23f,
                                        onValueChange = { onAppearanceChanged(appearance.copy(darkEndHour = it.roundToInt())) }
                                    )
                                }
                            }

                            StudioGroupCard("Accent Color & Custom Picker") {
                                StudioSwitchRow(
                                    title = "Dynamic Album Cover Colors",
                                    subtitle = "Extract CIE-L*a*b* tonal accents from current artwork",
                                    checked = appearance.dynamicAlbumColorsEnabled,
                                    onCheckedChange = { onAppearanceChanged(appearance.copy(dynamicAlbumColorsEnabled = it)) }
                                )
                                Spacer(Modifier.height(8.dp))
                                Text("Preset Accent Swatches", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AccentPalette.entries.forEach { pal ->
                                        val isSelected = appearance.customColorHex == null && appearance.accentPalette == pal
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(pal.primaryColor)
                                                .border(
                                                    width = if (isSelected) 3.dp else 1.dp,
                                                    color = if (isSelected) MaterialTheme.colorScheme.onBackground else Color.White.copy(alpha = 0.25f),
                                                    shape = CircleShape
                                                )
                                                .clickable {
                                                    hexInput = ""
                                                    onAppearanceChanged(
                                                        appearance.copy(accentPalette = pal, customColorHex = null)
                                                    )
                                                }
                                        )
                                    }
                                }

                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                Text("Custom HSL / Hex Color Builder", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                val hsv = remember(effectiveAccent) {
                                    FloatArray(3).also { android.graphics.Color.colorToHSV(effectiveAccent.toArgb(), it) }
                                }
                                var hue by remember(effectiveAccent) { mutableFloatStateOf(hsv[0]) }
                                var sat by remember(effectiveAccent) { mutableFloatStateOf(hsv[1]) }
                                var valV by remember(effectiveAccent) { mutableFloatStateOf(hsv[2]) }
                                StudioSliderRow(
                                    label = "Hue (${hue.roundToInt()}°)",
                                    value = hue,
                                    range = 0f..360f,
                                    onValueChange = {
                                        hue = it
                                        val cInt = android.graphics.Color.HSVToColor(floatArrayOf(hue, sat.coerceAtLeast(0.15f), valV.coerceAtLeast(0.35f)))
                                        val hex = String.format("#%06X", 0xFFFFFF and cInt)
                                        hexInput = hex
                                        onAppearanceChanged(appearance.copy(customColorHex = hex, dynamicAlbumColorsEnabled = false))
                                    }
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = hexInput,
                                        onValueChange = { hexInput = it },
                                        label = { Text("Hex (e.g. #FA2D48)") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(onClick = {
                                        val clean = if (hexInput.startsWith("#")) hexInput.trim() else "#${hexInput.trim()}"
                                        if (runCatching { android.graphics.Color.parseColor(clean) }.isSuccess) {
                                            onAppearanceChanged(appearance.copy(customColorHex = clean, dynamicAlbumColorsEnabled = false))
                                        } else {
                                            Toast.makeText(context, "Invalid hex color", Toast.LENGTH_SHORT).show()
                                        }
                                    }) {
                                        Text("Apply")
                                    }
                                }
                            }

                            StudioGroupCard("Typography & App Icons") {
                                FlowChipGroup(
                                    items = AppFontStyle.entries,
                                    selected = appearance.appFontStyle,
                                    labelOf = { it.displayName },
                                    onSelect = {
                                        if (it == AppFontStyle.CUSTOM_TTF) {
                                            fontPickerLauncher.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "*/*"))
                                        } else {
                                            onAppearanceChanged(appearance.copy(appFontStyle = it))
                                        }
                                    }
                                )
                                StudioSliderRow(
                                    label = "UI Typography Scale (${String.format("%.2fx", appearance.uiScale)})",
                                    value = appearance.uiScale,
                                    range = 0.85f..1.20f,
                                    onValueChange = { onAppearanceChanged(appearance.copy(uiScale = it)) }
                                )
                                OutlinedButton(onClick = onOpenIconPack, modifier = Modifier.fillMaxWidth()) {
                                    Icon(Icons.Rounded.Apps, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Customize Launcher App Icon Pack")
                                }
                            }
                        }

                        StudioSection.PLAYER -> {
                            StudioGroupCard("Player Design Architecture") {
                                PlayerDesignStyle.entries.forEach { style ->
                                    val selected = appearance.playerDesignStyle == style
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else Color.Transparent)
                                            .clickable { onAppearanceChanged(appearance.copy(playerDesignStyle = style)) }
                                            .padding(horizontal = 10.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(selected = selected, onClick = { onAppearanceChanged(appearance.copy(playerDesignStyle = style)) })
                                        Spacer(Modifier.width(6.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(style.displayName, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                            Text(style.subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }

                            StudioGroupCard("Vinyl Platter & Artwork Frame") {
                                FlowChipGroup(
                                    items = VinylDiscStyle.entries,
                                    selected = appearance.vinylDiscStyle,
                                    labelOf = { it.displayName },
                                    onSelect = { onAppearanceChanged(appearance.copy(vinylDiscStyle = it)) }
                                )
                                Spacer(Modifier.height(6.dp))
                                FlowChipGroup(
                                    items = ArtworkCornerShape.entries,
                                    selected = appearance.artworkShape,
                                    labelOf = { it.displayName },
                                    onSelect = {
                                        val r = when (it) {
                                            ArtworkCornerShape.SHARP -> 2
                                            ArtworkCornerShape.ROUNDED -> 10
                                            ArtworkCornerShape.SQUIRCLE -> 16
                                            ArtworkCornerShape.VINYL_DISC -> 32
                                        }
                                        onAppearanceChanged(appearance.copy(artworkShape = it, customCornerRadiusDp = r))
                                    }
                                )
                                StudioSliderRow(
                                    label = "Custom Cover Corner Radius (${appearance.customCornerRadiusDp}dp)",
                                    value = appearance.customCornerRadiusDp.toFloat(),
                                    range = 0f..32f,
                                    onValueChange = { onAppearanceChanged(appearance.copy(customCornerRadiusDp = it.roundToInt())) }
                                )
                                StudioSwitchRow("Show Moving Tonearm", "Classic stylus animation on turntable", appearance.showTonearm) {
                                    onAppearanceChanged(appearance.copy(showTonearm = it))
                                }
                                StudioSwitchRow("Show RPM / Speed Badge", "33⅓ / 45 RPM speed badge in player", appearance.showRpmIndicator) {
                                    onAppearanceChanged(appearance.copy(showRpmIndicator = it))
                                }
                                StudioSwitchRow("Full-Bleed Artwork Surface", "Extend album cover edge-to-edge", appearance.fullBleedArtwork) {
                                    onAppearanceChanged(appearance.copy(fullBleedArtwork = it))
                                }
                            }

                            StudioGroupCard("Atmosphere, Mesh Shader & Scrubber") {
                                FlowChipGroup(
                                    items = BackdropShaderStyle.entries,
                                    selected = appearance.backdropShaderStyle,
                                    labelOf = { it.displayName },
                                    onSelect = { onAppearanceChanged(appearance.copy(backdropShaderStyle = it)) }
                                )
                                StudioSliderRow(
                                    label = "Glass Blur Intensity (${(appearance.blurStrength * 100).roundToInt()}%)",
                                    value = appearance.blurStrength,
                                    range = 0f..1f,
                                    onValueChange = { onAppearanceChanged(appearance.copy(blurStrength = it)) }
                                )
                                StudioSliderRow(
                                    label = "Mesh Saturation Boost (${String.format("%.2fx", appearance.meshSaturationBoost)})",
                                    value = appearance.meshSaturationBoost,
                                    range = 0.6f..1.8f,
                                    onValueChange = { onAppearanceChanged(appearance.copy(meshSaturationBoost = it)) }
                                )
                                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                FlowChipGroup(
                                    items = ScrubberStyle.entries,
                                    selected = appearance.scrubberStyle,
                                    labelOf = { it.displayName },
                                    onSelect = {
                                        onAppearanceChanged(
                                            appearance.copy(
                                                scrubberStyle = it,
                                                wavySeekbarEnabled = it == ScrubberStyle.WAVY_TURNTABLE || it == ScrubberStyle.SQUIGGLY_WAVE || it == ScrubberStyle.GLOWING_WAVEFORM
                                            )
                                        )
                                    }
                                )
                                StudioSwitchRow("Automix BPM Pulse on Scrubber", "Animate beat-locked pulse during DJ blends", appearance.scrubberBeatPulse) {
                                    onAppearanceChanged(appearance.copy(scrubberBeatPulse = it))
                                }
                            }
                        }

                        StudioSection.LAYOUT -> {
                            StudioGroupCard("Navigation Bar Style & Visible Tabs") {
                                FlowChipGroup(
                                    items = NavBarStyle.entries,
                                    selected = appearance.navBarStyle,
                                    labelOf = { it.displayName },
                                    onSelect = { onAppearanceChanged(appearance.copy(navBarStyle = it)) }
                                )
                                Spacer(Modifier.height(6.dp))
                                Text("Choose & Order Navigation Tabs", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                CustomNavTab.entries.forEach { tab ->
                                    val enabled = tab in appearance.visibleNavTabs
                                    val idx = appearance.visibleNavTabs.indexOf(tab)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = enabled,
                                            onCheckedChange = { check ->
                                                val current = appearance.visibleNavTabs.toMutableList()
                                                if (check && tab !in current) current.add(tab)
                                                else if (!check && current.size > 1) current.remove(tab)
                                                onAppearanceChanged(appearance.copy(visibleNavTabs = current))
                                            }
                                        )
                                        Text(tab.label, modifier = Modifier.weight(1f), fontSize = 13.sp)
                                        if (enabled) {
                                            IconButton(
                                                onClick = {
                                                    if (idx > 0) {
                                                        val list = appearance.visibleNavTabs.toMutableList()
                                                        list[idx] = list[idx - 1].also { list[idx - 1] = list[idx] }
                                                        onAppearanceChanged(appearance.copy(visibleNavTabs = list))
                                                    }
                                                },
                                                enabled = idx > 0
                                            ) {
                                                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move up")
                                            }
                                            IconButton(
                                                onClick = {
                                                    if (idx in 0 until appearance.visibleNavTabs.size - 1) {
                                                        val list = appearance.visibleNavTabs.toMutableList()
                                                        list[idx] = list[idx + 1].also { list[idx + 1] = list[idx] }
                                                        onAppearanceChanged(appearance.copy(visibleNavTabs = list))
                                                    }
                                                },
                                                enabled = idx in 0 until appearance.visibleNavTabs.size - 1
                                            ) {
                                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move down")
                                            }
                                        }
                                    }
                                }
                            }

                            StudioGroupCard("MiniPlayer & Library Grid") {
                                FlowChipGroup(
                                    items = MiniPlayerStyle.entries,
                                    selected = appearance.miniPlayerStyle,
                                    labelOf = { it.displayName },
                                    onSelect = { onAppearanceChanged(appearance.copy(miniPlayerStyle = it)) }
                                )
                                StudioSwitchRow("MiniPlayer Radial Glow", "Soft artwork halo behind floating miniplayer", appearance.miniPlayerGlowEnabled) {
                                    onAppearanceChanged(appearance.copy(miniPlayerGlowEnabled = it))
                                }
                                StudioSwitchRow("Swipe MiniPlayer to Skip", "Horizontal swipe changes tracks", appearance.swipeToSkipEnabled) {
                                    onAppearanceChanged(appearance.copy(swipeToSkipEnabled = it))
                                }
                                StudioSliderRow(
                                    label = "Library Album Grid Columns (${appearance.libraryGridColumns})",
                                    value = appearance.libraryGridColumns.toFloat(),
                                    range = 1f..4f,
                                    onValueChange = { onAppearanceChanged(appearance.copy(libraryGridColumns = it.roundToInt())) }
                                )
                                StudioSwitchRow("Pinch-to-Zoom Library Grid", "Pinch gesture resizes grid columns", appearance.libraryGridPinchEnabled) {
                                    onAppearanceChanged(appearance.copy(libraryGridPinchEnabled = it))
                                }
                                Text("Library Default View", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                FlowChipGroup(
                                    items = LibraryDefaultView.entries,
                                    selected = appearance.libraryDefaultView,
                                    labelOf = { it.displayName },
                                    onSelect = { onAppearanceChanged(appearance.copy(libraryDefaultView = it)) }
                                )
                                Text("Home Grid Density", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                FlowChipGroup(
                                    items = HomeGridDensity.entries,
                                    selected = appearance.homeGridDensity,
                                    labelOf = { it.displayName },
                                    onSelect = { onAppearanceChanged(appearance.copy(homeGridDensity = it)) }
                                )
                            }

                            StudioGroupCard("Player Swipe Gestures") {
                                Text("Swipe Left", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                FlowChipGroup(SwipeAction.entries, appearance.swipeLeftAction, { it.displayName }) {
                                    onAppearanceChanged(appearance.copy(swipeLeftAction = it))
                                }
                                Text("Swipe Right", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                FlowChipGroup(SwipeAction.entries, appearance.swipeRightAction, { it.displayName }) {
                                    onAppearanceChanged(appearance.copy(swipeRightAction = it))
                                }
                                Text("Swipe Up", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                FlowChipGroup(SwipeAction.entries, appearance.swipeUpAction, { it.displayName }) {
                                    onAppearanceChanged(appearance.copy(swipeUpAction = it))
                                }
                                Text("Swipe Down", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                FlowChipGroup(SwipeAction.entries, appearance.swipeDownAction, { it.displayName }) {
                                    onAppearanceChanged(appearance.copy(swipeDownAction = it))
                                }
                            }

                            StudioGroupCard("Home Screen Sections (What Should Be Shown)") {
                                StudioSwitchRow("Quick Picks / Speed Dial", null, appearance.showHomeQuickPicks) {
                                    onAppearanceChanged(appearance.copy(showHomeQuickPicks = it))
                                }
                                StudioSwitchRow("Recent Plays & History Shelf", null, appearance.showHomeRecentPlays) {
                                    onAppearanceChanged(appearance.copy(showHomeRecentPlays = it))
                                }
                                StudioSwitchRow("Animated Canvas Top Picks", null, appearance.showHomeTopPicksCanvas) {
                                    onAppearanceChanged(appearance.copy(showHomeTopPicksCanvas = it))
                                }
                                StudioSwitchRow("Moods & Genre Discovery Tiles", null, appearance.showHomeMoodsGenres) {
                                    onAppearanceChanged(appearance.copy(showHomeMoodsGenres = it))
                                }
                                StudioSwitchRow("Listening Replay Insights Card", null, appearance.showHomeInsightsCard) {
                                    onAppearanceChanged(appearance.copy(showHomeInsightsCard = it))
                                }
                                StudioSwitchRow("Podcasts & Episodes Shelf", null, appearance.showHomePodcasts) {
                                    onAppearanceChanged(appearance.copy(showHomePodcasts = it))
                                }
                            }

                            StudioGroupCard("Player Controls & Badges Visibility") {
                                StudioSwitchRow("Show Hardware / Media Volume Bar", null, appearance.showVolumeBar) {
                                    onAppearanceChanged(appearance.copy(showVolumeBar = it))
                                }
                                StudioSwitchRow("Show Nerd Stats & Lossless Pill", "Real-time codec, bit depth & kHz badge", appearance.showNerdStatsBadge) {
                                    onAppearanceChanged(appearance.copy(showNerdStatsBadge = it))
                                }
                                StudioSwitchRow("Show Automix / Best Part Pill", null, appearance.showBestPartBadge) {
                                    onAppearanceChanged(appearance.copy(showBestPartBadge = it))
                                }
                                StudioSwitchRow("Show Listen Together Jam Button", null, appearance.showListenTogetherButton) {
                                    onAppearanceChanged(appearance.copy(showListenTogetherButton = it))
                                }
                                StudioSwitchRow("Show Cast / Device Connect Button", null, appearance.showCastButton) {
                                    onAppearanceChanged(appearance.copy(showCastButton = it))
                                }
                                StudioSwitchRow("Show Lyrics & Queue Shortcuts", null, appearance.showLyricsButton && appearance.showQueueButton) {
                                    onAppearanceChanged(appearance.copy(showLyricsButton = it, showQueueButton = it))
                                }
                                StudioSwitchRow("Hide System Status Bar in Player", null, appearance.hideStatusBarInPlayer) {
                                    onAppearanceChanged(appearance.copy(hideStatusBarInPlayer = it))
                                }
                                StudioSwitchRow("Block Screenshots (FLAG_SECURE)", "Prevent screen captures across app", appearance.blockScreenshots) {
                                    onAppearanceChanged(appearance.copy(blockScreenshots = it))
                                }
                            }
                        }

                        StudioSection.LYRICS -> {
                            StudioGroupCard("Synchronized Lyrics Stage Style") {
                                FlowChipGroup(
                                    items = LyricsVisualStyle.entries,
                                    selected = appearance.lyricsVisualStyle,
                                    labelOf = { it.displayName },
                                    onSelect = { onAppearanceChanged(appearance.copy(lyricsVisualStyle = it)) }
                                )
                                StudioSliderRow(
                                    label = "Lyrics Font Size Scale (${String.format("%.2fx", appearance.lyricsFontScale)})",
                                    value = appearance.lyricsFontScale,
                                    range = 0.75f..1.60f,
                                    onValueChange = { onAppearanceChanged(appearance.copy(lyricsFontScale = it)) }
                                )
                                StudioSliderRow(
                                    label = "Line Spacing (${appearance.lyricsLineSpacingDp}dp)",
                                    value = appearance.lyricsLineSpacingDp.toFloat(),
                                    range = 4f..32f,
                                    onValueChange = { onAppearanceChanged(appearance.copy(lyricsLineSpacingDp = it.roundToInt())) }
                                )
                                StudioSwitchRow("Blur Inactive Lyric Lines", "Apple Music-style depth-of-field blur", appearance.lyricsBlurInactive) {
                                    onAppearanceChanged(appearance.copy(lyricsBlurInactive = it))
                                }
                                StudioSwitchRow("Include Brand Mark on Lyric Share Cards", null, appearance.lyricsCardShowLogo) {
                                    onAppearanceChanged(appearance.copy(lyricsCardShowLogo = it))
                                }
                                StudioSwitchRow("Auto-Translate Non-Native Lyrics", null, appearance.lyricsAutoTranslate) {
                                    onAppearanceChanged(appearance.copy(lyricsAutoTranslate = it))
                                }
                                StudioSwitchRow("Auto-Romanize CJK / Cyrillic Script", "Show Pinyin, Romaji & Hangul automatically", appearance.lyricsAutoRomanize) {
                                    onAppearanceChanged(appearance.copy(lyricsAutoRomanize = it))
                                }
                                Text("Lyrics Overlay Position", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                FlowChipGroup(LyricsOverlayPosition.entries, appearance.lyricsOverlayPosition, { it.displayName }) {
                                    onAppearanceChanged(appearance.copy(lyricsOverlayPosition = it))
                                }
                            }
                        }

                        StudioSection.FEATURES -> {
                            StudioGroupCard("Feature Toggles (Pick What You Want)") {
                                StudioSwitchRow("Automix DJ Transitions (Beta)", "Beat-matching & tempo stretch crossfade", appearance.enableAutomix) {
                                    onAppearanceChanged(appearance.copy(enableAutomix = it))
                                }
                                StudioSwitchRow("Gapless Crossfade (0–12s)", null, appearance.enableCrossfade) {
                                    onAppearanceChanged(appearance.copy(enableCrossfade = it))
                                }
                                StudioSwitchRow("Equalizer & Spatial DSP", null, appearance.enableEqualizer) {
                                    onAppearanceChanged(appearance.copy(enableEqualizer = it))
                                }
                                StudioSwitchRow("Spotify Account & Importer", null, appearance.enableSpotifyIntegration) {
                                    onAppearanceChanged(appearance.copy(enableSpotifyIntegration = it))
                                }
                                StudioSwitchRow("Discord Rich Presence", null, appearance.enableDiscordRpc) {
                                    onAppearanceChanged(appearance.copy(enableDiscordRpc = it))
                                }
                                StudioSwitchRow("Listen Together (Sync Rooms)", null, appearance.enableListenTogether) {
                                    onAppearanceChanged(appearance.copy(enableListenTogether = it))
                                }
                                StudioSwitchRow("Google Cast", null, appearance.enableGoogleCast) {
                                    onAppearanceChanged(appearance.copy(enableGoogleCast = it))
                                }
                                StudioSwitchRow("FCast Receiver", null, appearance.enableFCast) {
                                    onAppearanceChanged(appearance.copy(enableFCast = it))
                                }
                                StudioSwitchRow("DLNA / Sonos Renderers", null, appearance.enableDlna) {
                                    onAppearanceChanged(appearance.copy(enableDlna = it))
                                }
                                StudioSwitchRow("AI Lyrics Translation", null, appearance.enableAiTranslation) {
                                    onAppearanceChanged(appearance.copy(enableAiTranslation = it))
                                }
                                StudioSwitchRow("Music Recognition (Shazam)", null, appearance.enableMusicRecognition) {
                                    onAppearanceChanged(appearance.copy(enableMusicRecognition = it))
                                }
                                StudioSwitchRow("Stats & Replay Dashboard", null, appearance.enableStatsDashboard) {
                                    onAppearanceChanged(appearance.copy(enableStatsDashboard = it))
                                }
                            }

                            StudioGroupCard("Lyrics Providers Priority (11 Sources)") {
                                DEFAULT_LYRICS_PROVIDER_ORDER.forEach { provider ->
                                    val enabled = provider in appearance.enabledLyricsProviders
                                    val idx = appearance.enabledLyricsProviders.indexOf(provider)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = enabled,
                                            onCheckedChange = { check ->
                                                val list = appearance.enabledLyricsProviders.toMutableList()
                                                if (check && provider !in list) list.add(provider)
                                                else if (!check && list.size > 1) list.remove(provider)
                                                onAppearanceChanged(appearance.copy(enabledLyricsProviders = list))
                                            }
                                        )
                                        Text(
                                            provider.replace("_", " "),
                                            fontSize = 12.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (enabled) {
                                            IconButton(
                                                onClick = {
                                                    if (idx > 0) {
                                                        val list = appearance.enabledLyricsProviders.toMutableList()
                                                        list[idx] = list[idx - 1].also { list[idx - 1] = list[idx] }
                                                        onAppearanceChanged(appearance.copy(enabledLyricsProviders = list))
                                                    }
                                                },
                                                enabled = idx > 0
                                            ) {
                                                Icon(Icons.Rounded.KeyboardArrowUp, "Move up")
                                            }
                                            IconButton(
                                                onClick = {
                                                    if (idx in 0 until appearance.enabledLyricsProviders.size - 1) {
                                                        val list = appearance.enabledLyricsProviders.toMutableList()
                                                        list[idx] = list[idx + 1].also { list[idx + 1] = list[idx] }
                                                        onAppearanceChanged(appearance.copy(enabledLyricsProviders = list))
                                                    }
                                                },
                                                enabled = idx in 0 until appearance.enabledLyricsProviders.size - 1
                                            ) {
                                                Icon(Icons.Rounded.KeyboardArrowDown, "Move down")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        StudioSection.AOD -> {
                            StudioGroupCard("Always-On Display (AOD) Turntable Studio") {
                                StudioSwitchRow("Enable Always-On Turntable Mode", null, appearance.aodEnabled) {
                                    onAppearanceChanged(appearance.copy(aodEnabled = it))
                                }
                                FlowChipGroup(
                                    items = AodClockStyle.entries,
                                    selected = appearance.aodClockStyle,
                                    labelOf = { it.displayName },
                                    onSelect = { onAppearanceChanged(appearance.copy(aodClockStyle = it)) }
                                )
                                StudioSliderRow(
                                    label = "AOD Ambient Brightness (${(appearance.aodBrightness * 100).roundToInt()}%)",
                                    value = appearance.aodBrightness,
                                    range = 0.10f..1.0f,
                                    onValueChange = { onAppearanceChanged(appearance.copy(aodBrightness = it)) }
                                )
                                StudioSwitchRow("Show Battery Percentage", null, appearance.aodShowBattery) {
                                    onAppearanceChanged(appearance.copy(aodShowBattery = it))
                                }
                                StudioSwitchRow("Live Lyric Ticker on AOD", null, appearance.aodShowLyricTicker) {
                                    onAppearanceChanged(appearance.copy(aodShowLyricTicker = it))
                                }
                                StudioSwitchRow("Burn-in Pixel Shift Protection", null, appearance.aodPixelShift) {
                                    onAppearanceChanged(appearance.copy(aodPixelShift = it))
                                }
                                StudioSwitchRow("Proximity Sensor Pocket Blackout", null, appearance.aodProximityBlackout) {
                                    onAppearanceChanged(appearance.copy(aodProximityBlackout = it))
                                }
                                StudioSwitchRow("Shake-to-Unlock AOD", null, appearance.aodShakeToUnlock) {
                                    onAppearanceChanged(appearance.copy(aodShakeToUnlock = it))
                                }
                                StudioSwitchRow("Auto-Launch AOD on Screen Off", null, appearance.aodAutoStartScreenOff) {
                                    onAppearanceChanged(appearance.copy(aodAutoStartScreenOff = it))
                                }
                            }

                            StudioGroupCard("Shaders, Haptics & Refresh Rate") {
                                StudioSwitchRow("Liquid Glass & Refraction Shaders", "AGSL lens pill and specular borders", appearance.liquidGlassEnabled) {
                                    onAppearanceChanged(appearance.copy(liquidGlassEnabled = it))
                                }
                                if (appearance.liquidGlassEnabled) {
                                    StudioSliderRow(
                                        label = "Glass Blur Intensity (${(appearance.blurStrength * 100).roundToInt()}%)",
                                        value = appearance.blurStrength,
                                        range = 0f..1f,
                                        onValueChange = { onAppearanceChanged(appearance.copy(blurStrength = it)) }
                                    )
                                }
                                StudioSwitchRow("120Hz High Frame-Rate Animations", null, appearance.highRefreshRate120Hz) {
                                    onAppearanceChanged(appearance.copy(highRefreshRate120Hz = it))
                                }
                                StudioSwitchRow("Precision Tactile Haptics", "Detents, phrase ticks & spring taps", appearance.hapticsEnabled) {
                                    onAppearanceChanged(appearance.copy(hapticsEnabled = it))
                                }
                                StudioSwitchRow("iOS Held Blur Context Menus", "Frosted pop-out song action sheets", appearance.iosHeldContextMenus) {
                                    onAppearanceChanged(appearance.copy(iosHeldContextMenus = it))
                                }
                                StudioSwitchRow("Reduce Dynamic Blur", "Lower GPU load on older devices", appearance.reduceDynamicBlur) {
                                    onAppearanceChanged(appearance.copy(reduceDynamicBlur = it))
                                }
                                StudioSwitchRow("Reduce Motion & Animations", "Instant settles and static backdrops", appearance.reduceAnimation) {
                                    onAppearanceChanged(appearance.copy(reduceAnimation = it))
                                }
                                StudioSwitchRow("Sync Accent Theme to Glance Widgets", null, appearance.syncGlanceWidgetTheme) {
                                    onAppearanceChanged(appearance.copy(syncGlanceWidgetTheme = it))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(40.dp))
        }
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Appearance JSON") },
            text = {
                OutlinedTextField(
                    value = importJsonText,
                    onValueChange = { importJsonText = it },
                    label = { Text("Paste exported Vinyltune preset JSON") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val parsed = VinyltuneAppearance.fromJson(importJsonText)
                    if (parsed != null) {
                        onAppearanceChanged(parsed)
                        showImportDialog = false
                        Toast.makeText(context, "Custom UI preset applied!", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Invalid preset JSON format", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LiveAppearancePreviewCard(
    appearance: VinyltuneAppearance,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val bgTop = when (appearance.backdropShaderStyle) {
        BackdropShaderStyle.PURE_BLACK_STATIC -> Color.Black
        BackdropShaderStyle.MESH_ORBITING_4NODE -> accent.copy(alpha = 0.28f)
        BackdropShaderStyle.CHROMATIC_WASH_15 -> accent.copy(alpha = 0.18f)
        BackdropShaderStyle.BLURRED_COVER_GLASS -> accent.copy(alpha = 0.22f)
        BackdropShaderStyle.SOLID_DYNAMIC -> accent.copy(alpha = 0.32f)
        BackdropShaderStyle.MOTION_CANVAS_BACKDROP -> accent.copy(alpha = 0.26f)
        BackdropShaderStyle.STATIC_USER_IMAGE -> accent.copy(alpha = 0.15f)
        BackdropShaderStyle.PARTICLE_AMBIENT -> accent.copy(alpha = 0.24f)
        BackdropShaderStyle.GRADIENT_DUAL_STOP -> accent.copy(alpha = 0.30f)
        BackdropShaderStyle.GLOW_ORBIT_6NODE -> accent.copy(alpha = 0.34f)
    }
    val baseSurface = if (appearance.themeMode == ThemeMode.LIGHT) Color(0xFFF5F5F7) else Color(0xFF0A0B0E)
    val contentOnPreview = if (appearance.themeMode == ThemeMode.LIGHT) Color.Black else Color.White

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(146.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(bgTop, baseSurface)))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: artwork / turntable miniature
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(appearance.customCornerRadiusDp.dp))
                    .background(accent.copy(alpha = 0.22f))
                    .border(1.5.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(appearance.customCornerRadiusDp.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when (appearance.playerDesignStyle) {
                        PlayerDesignStyle.VINYL_TURNTABLE -> Icons.Rounded.Album
                        PlayerDesignStyle.CLASSIC_COVER -> Icons.Rounded.LibraryMusic
                        PlayerDesignStyle.MOTION_CANVAS -> Icons.Rounded.MotionPhotosAuto
                        PlayerDesignStyle.COMPACT_MINI_CARD -> Icons.Rounded.ViewCompact
                        PlayerDesignStyle.AUDIOPHILE_SIGNAL -> Icons.Rounded.GraphicEq
                        PlayerDesignStyle.LYRICS_FOCUS -> Icons.Rounded.Lyrics
                        PlayerDesignStyle.QUEUE_FIRST -> Icons.Rounded.QueueMusic
                        PlayerDesignStyle.MINIMALIST_TEXT -> Icons.Rounded.TextFields
                        PlayerDesignStyle.WAVEFORM_STAGE -> Icons.Rounded.Equalizer
                        PlayerDesignStyle.LANDSCAPE_SPLIT -> Icons.Rounded.Splitscreen
                        PlayerDesignStyle.APPLE_SLEEVE -> Icons.Rounded.MusicNote
        PlayerDesignStyle.AT_V11_EDITORIAL -> Icons.Rounded.AutoAwesomeMosaic
        PlayerDesignStyle.AT_V9_MORPH_DECK -> Icons.Rounded.RoundedCorner
        PlayerDesignStyle.BC_DEFAULT_MESH -> Icons.Rounded.BlurOn
        PlayerDesignStyle.ML_MODERN_EXPRESSIVE -> Icons.Rounded.DashboardCustomize
                    },
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            // Right: track info + live scrubber + nav preview
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${appearance.playerDesignStyle.displayName} • ${appearance.scrubberStyle.displayName}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Hi-Fi Studio Preview",
                    fontSize = (15f * appearance.uiScale).sp,
                    fontWeight = FontWeight.Bold,
                    color = contentOnPreview,
                    fontFamily = when (appearance.appFontStyle) {
                        AppFontStyle.SERIF_EDITORIAL -> FontFamily.Serif
                        AppFontStyle.MONOSPACE_TECH -> FontFamily.Monospace
                        else -> FontFamily.SansSerif
                    }
                )
                // Mini Scrubber representation
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (appearance.scrubberStyle == ScrubberStyle.HAIRLINE_SPRING_THIN) 7.dp else 10.dp)
                ) {
                    val midY = size.height / 2f
                    drawLine(contentOnPreview.copy(alpha = 0.2f), Offset(0f, midY), Offset(size.width, midY), strokeWidth = 4f)
                    drawLine(accent, Offset(0f, midY), Offset(size.width * 0.62f, midY), strokeWidth = 5f)
                }
                // Mini Nav Pills
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    appearance.visibleNavTabs.take(5).forEachIndexed { idx, tab ->
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (idx == 0) accent.copy(alpha = 0.25f)
                                    else contentOnPreview.copy(alpha = 0.08f)
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                tab.label,
                                fontSize = 9.sp,
                                color = if (idx == 0) accent else contentOnPreview.copy(alpha = 0.7f),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioGroupCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(2.dp))
            content()
        }
    }
}

@Composable
private fun StudioSwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            if (subtitle != null) {
                Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun StudioSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Slider(value = value, onValueChange = onValueChange, valueRange = range)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> FlowChipGroup(
    items: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEach { item ->
            FilterChip(
                selected = item == selected,
                onClick = { onSelect(item) },
                label = { Text(labelOf(item), fontSize = 11.sp) }
            )
        }
    }
}
