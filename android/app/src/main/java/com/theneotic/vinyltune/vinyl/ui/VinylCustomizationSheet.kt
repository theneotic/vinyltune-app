package com.theneotic.vinyltune.vinyl.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.theneotic.vinyltune.vinyl.model.CounterweightStyle
import com.theneotic.vinyltune.vinyl.model.PlatterStyle
import com.theneotic.vinyltune.vinyl.model.PlinthStyle
import com.theneotic.vinyltune.vinyl.model.StylusEffect
import com.theneotic.vinyltune.vinyl.model.TonearmStyle
import com.theneotic.vinyltune.vinyl.model.VinylPressing
import com.theneotic.vinyltune.vinyl.palette.VinylPaletteColors
import com.theneotic.vinyltune.vinyl.theme.VinylModeManager

/**
 * Live-preview **Vinyl Studio** customizer sheet matching the uploaded concept mockup:
 * - Interactive rotating turntable preview at top
 * - Deck / Platter / Pressing / Tonearm / Counterweight / Stylus FX selectors
 * - Share & Import `vinyltune://deck?...` presets
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VinylCustomizationSheet(
    palette: VinylPaletteColors = VinylPaletteColors(),
    title: String = "The Creator",
    artist: String = "Vinyltune Studio",
    artworkBitmap: Bitmap? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val savedDeck by VinylModeManager.deck.collectAsState()
    val experience by VinylModeManager.experience.collectAsState()
    var draft by remember(savedDeck) { mutableStateOf(savedDeck) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF14110F),
        contentColor = Color.White,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "VINYL STUDIO",
                        color = Color(0xFFF0D4A8),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp,
                    )
                    Text(
                        text = "PREVIEW • ${draft.plinthStyle.displayName.uppercase()}",
                        color = Color(0xFFB39B77),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color(0xFFB8B0A6))
                }
            }

            Spacer(Modifier.height(8.dp))

            CustomVinylTurntable(
                config = draft,
                palette = palette,
                isPlaying = true,
                progress = 0.34f,
                title = title,
                artist = artist,
                artworkBitmap = artworkBitmap,
                audioEnergy = 0.48f,
                graphicsTier = experience.graphicsTier,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(14.dp))

            StudioChipSection("DECK STYLE") {
                PlinthStyle.entries.forEach { style ->
                    StudioChip(
                        label = style.displayName,
                        selected = draft.plinthStyle == style,
                        accent = Color(0xFFD4A35A),
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        draft = draft.copy(plinthStyle = style)
                    }
                }
            }

            StudioChipSection("PLATTER") {
                PlatterStyle.entries.forEach { style ->
                    StudioChip(
                        label = style.displayName,
                        selected = draft.platterStyle == style,
                        accent = Color(0xFF90CAF9),
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        draft = draft.copy(platterStyle = style)
                    }
                }
            }

            StudioChipSection("PRESSING TYPE") {
                VinylPressing.entries.forEach { pressing ->
                    StudioChip(
                        label = pressing.displayName,
                        selected = draft.vinylPressing == pressing,
                        accent = palette.glow,
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        draft = draft.copy(vinylPressing = pressing)
                    }
                }
            }

            StudioChipSection("TONEARM") {
                TonearmStyle.entries.forEach { arm ->
                    StudioChip(
                        label = arm.displayName,
                        selected = draft.tonearmStyle == arm,
                        accent = Color(0xFFE0D2B8),
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        draft = draft.copy(tonearmStyle = arm)
                    }
                }
            }

            StudioChipSection("COUNTERWEIGHT") {
                CounterweightStyle.entries.forEach { weight ->
                    StudioChip(
                        label = weight.displayName,
                        selected = draft.counterweightStyle == weight,
                        accent = Color(0xFFFFD54F),
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        draft = draft.copy(counterweightStyle = weight)
                    }
                }
            }

            StudioChipSection("STYLUS EFFECT") {
                StylusEffect.entries.forEach { fx ->
                    StudioChip(
                        label = "${fx.iconGlyph} ${fx.displayName}",
                        selected = draft.stylusEffect == fx,
                        accent = Color(0xFFFF8A65),
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        draft = draft.copy(stylusEffect = fx)
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Dead-Wax Artist Signature", color = Color(0xFFE6DFD5), fontSize = 13.sp)
                Switch(
                    checked = draft.enableDeadWaxSignature,
                    onCheckedChange = { draft = draft.copy(enableDeadWaxSignature = it) },
                    colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFFD4A35A)),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Play-Count Patina Wear", color = Color(0xFFE6DFD5), fontSize = 13.sp)
                Switch(
                    checked = draft.enablePatina,
                    onCheckedChange = { draft = draft.copy(enablePatina = it) },
                    colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFFD4A35A)),
                )
            }

            Spacer(Modifier.height(14.dp))

            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    VinylModeManager.updateDeck(draft)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFD4A35A),
                    contentColor = Color(0xFF1A1208),
                ),
            ) {
                Text("APPLY CUSTOM THEME", fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val shareUri = draft.toShareUri()
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareUri)
                        }
                        context.startActivity(Intent.createChooser(send, "Share Vinyl Deck Preset"))
                    },
                    modifier = Modifier.weight(1f).height(42.dp),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFFE6C28B))
                    Spacer(Modifier.width(6.dp))
                    Text("Share Preset", fontSize = 12.sp, color = Color(0xFFE6C28B), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clip = cm?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                        if (VinylModeManager.importDeckUri(clip)) {
                            draft = VinylModeManager.deck.value
                            Toast.makeText(context, "Deck preset imported!", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Copy a vinyltune://deck link first", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.weight(1f).height(42.dp),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFFD8D0C6))
                    Spacer(Modifier.width(6.dp))
                    Text("Import Link", fontSize = 12.sp, color = Color(0xFFD8D0C6), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun StudioChipSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(
            text = title,
            color = Color(0xFF9E9488),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun StudioChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.22f) else Color(0xFF211D1A))
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accent else Color(0x28FFFFFF),
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else Color(0xFFB8AEA2),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}
