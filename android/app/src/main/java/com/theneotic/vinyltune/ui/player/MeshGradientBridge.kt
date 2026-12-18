package com.theneotic.vinyltune.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.theneotic.vinyltune.ui.component.MESH_CYCLE_MILLIS as COMP_MESH_CYCLE_MILLIS
import com.theneotic.vinyltune.ui.component.MeshGradientBackground as CompMeshGradientBackground
import com.theneotic.vinyltune.ui.component.MeshPalette as CompMeshPalette
import com.theneotic.vinyltune.ui.component.WelcomeMeshPalettes as CompWelcomeMeshPalettes
import com.theneotic.vinyltune.ui.component.artworkMeshColors as compArtworkMeshColors
import com.theneotic.vinyltune.ui.component.cyclingMeshPalette as compCyclingMeshPalette
import com.theneotic.vinyltune.ui.component.rememberArtworkColors as compRememberArtworkColors

typealias MeshPalette = CompMeshPalette

const val MESH_CYCLE_MILLIS = COMP_MESH_CYCLE_MILLIS
val WelcomeMeshPalettes = CompWelcomeMeshPalettes

@Composable
fun cyclingMeshPalette(
    palettes: List<MeshPalette> = WelcomeMeshPalettes,
    stepMillis: Int = MESH_CYCLE_MILLIS,
    running: Boolean = true,
): MeshPalette = compCyclingMeshPalette(palettes = palettes, stepMillis = stepMillis, running = running)

@Composable
fun cyclingMeshPalette(index: Int): MeshPalette =
    WelcomeMeshPalettes[index.coerceAtLeast(0) % WelcomeMeshPalettes.size]

@Composable
fun rememberArtworkColors(artworkUrl: String?, canvasFrame: ImageBitmap? = null): MeshPalette =
    compRememberArtworkColors(imageUrl = artworkUrl, canvasFrame = canvasFrame)

fun artworkMeshColors(bitmap: ImageBitmap): List<Color> = compArtworkMeshColors(bitmap)

@Composable
fun MeshGradientBackground(
    palette: MeshPalette,
    modifier: Modifier = Modifier,
    trackKey: Any? = null,
    driftMillis: Int = 8_000,
    continuous: Boolean = false,
    blurRadius: Dp = 64.dp,
    animated: Boolean = true,
) = CompMeshGradientBackground(
    palette = palette,
    modifier = modifier,
    trackKey = trackKey,
    driftMillis = if (animated) driftMillis else 0,
    continuous = continuous && animated,
    blurRadius = blurRadius,
)
