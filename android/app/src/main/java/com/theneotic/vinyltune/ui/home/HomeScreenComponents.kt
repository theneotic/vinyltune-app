package com.theneotic.vinyltune.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.theneotic.vinyltune.R
import com.theneotic.vinyltune.core.database.entity.PlaylistEntity
import com.theneotic.vinyltune.core.database.entity.SongEntity
import com.theneotic.vinyltune.core.database.entity.YouTubeAccountEntity
import com.theneotic.vinyltune.data.appicon.VinyltuneAppIcon
import com.theneotic.vinyltune.data.model.youTubeThumbnailFallback
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

internal val HomeFeedMaxWidth = 1_200.dp
internal val HomeSectionSpacing = 28.dp
internal val HomeCardExtraLarge = RoundedCornerShape(28.dp)
internal val HomeCardLarge = RoundedCornerShape(16.dp)
private const val SongStackSize = 4
private const val SpeedDialGridRows = 3
private const val SpeedDialGridColumns = 3
private const val SpeedDialItemsPerPage = SpeedDialGridRows * SpeedDialGridColumns

/**
 * Smooth polar morph between a circle (`progress = 0f`) and a 9-lobed scalloped
 * cookie shape (`progress = 1f`) matching the expressive brand/play/artist shapes
 * used across the home screen. Pure Compose path so it works cleanly on API 26–36.
 */
internal class ScallopMorphShape(
    private val progress: Float,
    private val lobes: Int = 9,
    private val depth: Float = 0.088f,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val clamped = progress.coerceIn(0f, 1f)
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val baseRadius = minOf(cx, cy)
        val path = Path()
        val steps = 120
        val amp = depth * clamped
        for (i in 0..steps) {
            val theta = (2.0 * PI * i) / steps
            val r = baseRadius * (1f - amp + amp * cos(lobes * theta).toFloat())
            val x = cx + r * cos(theta).toFloat()
            val y = cy + r * sin(theta).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

private val Cookie9Shape: Shape = ScallopMorphShape(progress = 1f, lobes = 9, depth = 0.088f)

internal fun formatTrackDuration(ms: Long): String {
    if (ms <= 0L) return ""
    val totalSec = ms / 1000L
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}

internal fun songSubtitle(song: SongEntity): String {
    val dur = formatTrackDuration(song.durationMs)
    return if (dur.isNotEmpty() && song.artistName.isNotBlank()) {
        "${song.artistName} • $dur"
    } else {
        song.artistName.ifBlank { song.albumTitle.orEmpty() }
    }
}

private val GOOGLE_WH_SIZE_REGEX = Regex("""=w\d+-h\d+(?:-[^/?#&]+)*""")
private val GOOGLE_S_SIZE_REGEX = Regex("""=s\d+(?:-[^/?#&]+)*""")
private val YT_IMG_THUMB_REGEX = Regex(
    """^(https?://(?:i\.ytimg\.com|img\.youtube\.com)/vi(?:_webp)?/[^/]+/)(?:default|mqdefault|hqdefault|sddefault)(\.(?:jpg|webp))(\?.*)?$""",
    RegexOption.IGNORE_CASE,
)

/**
 * Upgrades Google/YouTube Music/YouTube artwork URLs from tiny thumbnails
 * (e.g. `=w120-h120`, `=s120`, `hqdefault.jpg`) to crisp 1080p / `maxresdefault`.
 */
fun highResArtworkUrl(url: String?): String? {
    if (url.isNullOrBlank()) return url
    val trimmed = url.trim()
    if (trimmed.contains("googleusercontent.com", ignoreCase = true) ||
        trimmed.contains("ggpht.com", ignoreCase = true)
    ) {
        return when {
            GOOGLE_WH_SIZE_REGEX.containsMatchIn(trimmed) ->
                trimmed.replace(GOOGLE_WH_SIZE_REGEX, "=w1080-h1080-l90-rj")
            GOOGLE_S_SIZE_REGEX.containsMatchIn(trimmed) ->
                trimmed.replace(GOOGLE_S_SIZE_REGEX, "=s1080")
            else -> trimmed
        }
    }
    if (GOOGLE_WH_SIZE_REGEX.containsMatchIn(trimmed)) {
        return trimmed.replace(GOOGLE_WH_SIZE_REGEX, "=w1080-h1080-l90-rj")
    }
    if (GOOGLE_S_SIZE_REGEX.containsMatchIn(trimmed)) {
        return trimmed.replace(GOOGLE_S_SIZE_REGEX, "=s1080")
    }
    val ytMatch = YT_IMG_THUMB_REGEX.find(trimmed)
    if (ytMatch != null) {
        return "${ytMatch.groupValues[1]}maxresdefault${ytMatch.groupValues[2]}"
    }
    return trimmed
}

/**
 * Renders artwork at full display resolution using [highResArtworkUrl], with automatic
 * fallback to `hqdefault` if YouTube returns 404 for `maxresdefault`.
 */
@Composable
internal fun HighResArtworkImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val context = LocalContext.current
    val upgraded = remember(url) { highResArtworkUrl(url) }
    var activeUrl by remember(upgraded) { mutableStateOf(upgraded) }
    val imageRequest = remember(activeUrl) {
        ImageRequest.Builder(context)
            .data(activeUrl)
            .crossfade(true)
            .build()
    }
    AsyncImage(
        model = imageRequest,
        contentDescription = contentDescription,
        contentScale = contentScale,
        onError = {
            val current = activeUrl ?: return@AsyncImage
            val fallback = youTubeThumbnailFallback(current) ?: url?.takeIf { it != current }
            if (fallback != null) {
                activeUrl = fallback
            }
        },
        modifier = modifier,
    )
}

@Composable
internal fun HomeTopHeaderBar(
    isPlaying: Boolean,
    activeAccount: YouTubeAccountEntity?,
    activeIcon: VinyltuneAppIcon?,
    onOpenIconPack: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenAccountSync: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val morphProgress by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "brandBadgeMorph",
    )
    val badgeColor by animateColorAsState(
        targetValue = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
        animationSpec = tween(260),
        label = "brandBadgeColor",
    )
    val badgeShape = remember(morphProgress) { ScallopMorphShape(morphProgress) }
    val iconRes = remember(activeIcon) {
        try {
            val res = activeIcon?.heroDrawableResId ?: activeIcon?.iconDrawableResId ?: R.drawable.app_logo
            if (res != 0 && res != R.mipmap.ic_launcher) res else R.drawable.app_logo
        } catch (_: Exception) {
            R.drawable.app_logo
        }
    }
    var showAccountMenu by remember { mutableStateOf(false) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .semantics(mergeDescendants = true) { heading() }
                .clip(RoundedCornerShape(24.dp))
                .clickable(onClick = onOpenIconPack)
                .padding(end = 8.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(badgeShape)
                    .background(badgeColor),
            ) {
                Image(
                    painter = painterResource(id = iconRes),
                    contentDescription = activeIcon?.title ?: "Vinyltune",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape),
                )
            }
            Text(
                text = "Vinyltune",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TranslucentHeaderIconButton(onClick = onOpenSearch) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search",
                    modifier = Modifier.size(22.dp),
                )
            }
            Box {
                TranslucentHeaderIconButton(onClick = { showAccountMenu = true }) {
                    if (!activeAccount?.avatarUrl.isNullOrBlank()) {
                        HighResArtworkImage(
                            url = activeAccount?.avatarUrl,
                            contentDescription = "Account",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.CloudSync,
                            contentDescription = "Account & Sync",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                DropdownMenu(
                    expanded = showAccountMenu,
                    onDismissRequest = { showAccountMenu = false },
                    shape = RoundedCornerShape(22.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                    tonalElevation = 6.dp,
                    shadowElevation = 10.dp,
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    modifier = Modifier.widthIn(min = 228.dp),
                ) {
                    // Account header row
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showAccountMenu = false
                                onOpenAccountSync()
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                        ) {
                            if (!activeAccount?.avatarUrl.isNullOrBlank()) {
                                HighResArtworkImage(
                                    url = activeAccount?.avatarUrl,
                                    contentDescription = activeAccount?.name ?: "Account",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = activeAccount?.name?.takeIf { it.isNotBlank() } ?: "Guest listener",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = activeAccount?.email?.takeIf { it.isNotBlank() } ?: "Manage account",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
                    )

                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "History / Stats",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.AutoGraph,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = {
                            showAccountMenu = false
                            onOpenSettings()
                        },
                    )

                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Settings",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        onClick = {
                            showAccountMenu = false
                            onOpenSettings()
                        },
                    )
                }
            }
            TranslucentHeaderIconButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun TranslucentHeaderIconButton(
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    IconButton(
        onClick = onClick,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        modifier = Modifier.size(40.dp),
        content = content,
    )
}

@Composable
internal fun HomeCategoryChips(
    chips: List<String>,
    selectedChip: String?,
    onChipSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        chips.forEach { chip ->
            val checked = chip == selectedChip
            val containerColor by animateColorAsState(
                targetValue = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                animationSpec = tween(180),
                label = "chipContainer",
            )
            val contentColor by animateColorAsState(
                targetValue = if (checked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = tween(180),
                label = "chipContent",
            )
            val shapeRadius by animateDpAsState(
                targetValue = if (checked) 12.dp else 20.dp,
                animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
                label = "chipRadius",
            )
            Surface(
                onClick = { onChipSelected(chip) },
                color = containerColor,
                contentColor = contentColor,
                shape = RoundedCornerShape(shapeRadius),
            ) {
                Text(
                    text = chip,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (checked) FontWeight.Bold else FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
internal fun HomeSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    thumbnail: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    actionContent: (@Composable () -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
    ) {
        thumbnail?.invoke()
        Column(
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .semantics(mergeDescendants = true) { heading() }
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        ) {
            label?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        actionContent?.invoke()
        if (onClick != null) {
            FilledTonalIconButton(onClick = onClick) {
                Icon(
                    imageVector = Icons.Rounded.ArrowForward,
                    contentDescription = "See all",
                )
            }
        }
    }
}

@Composable
internal fun QuickPicksDisplayToggle(
    cardMode: Boolean,
    onToggle: () -> Unit,
) {
    FilledTonalIconButton(
        onClick = onToggle,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        Icon(
            imageVector = if (cardMode) Icons.Rounded.ViewAgenda else Icons.Rounded.ViewCarousel,
            contentDescription = if (cardMode) "Switch to stacked list" else "Switch to hero cards",
            modifier = Modifier.size(20.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun QuickPicksHeroCarousel(
    songs: List<SongEntity>,
    currentSongId: String?,
    isPlaying: Boolean,
    haptic: HapticFeedback,
    onSongClick: (SongEntity, Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val distinctSongs = remember(songs) { songs.distinctBy { it.songId } }
    if (distinctSongs.isEmpty()) return

    val pagerState = rememberPagerState(pageCount = { distinctSongs.size })

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val heroHeight = when {
            maxWidth >= 840.dp -> 380.dp
            maxWidth >= 600.dp -> 356.dp
            else -> 332.dp
        }
        val preferredWidth = (maxWidth - 48.dp)
            .coerceAtLeast(248.dp)
            .coerceAtMost(440.dp)
        val endPadding = (maxWidth - preferredWidth - 16.dp).coerceAtLeast(16.dp)

        HorizontalPager(
            state = pagerState,
            pageSize = PageSize.Fixed(preferredWidth),
            pageSpacing = 10.dp,
            contentPadding = PaddingValues(start = 16.dp, end = endPadding),
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight),
        ) { page ->
            val song = distinctSongs[page]
            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
            val focusFraction = (1f - abs(pageOffset).coerceIn(0f, 1f))
            val isActive = song.songId == currentSongId
            val isActivelyPlaying = isActive && isPlaying

            QuickPickHeroCard(
                song = song,
                focusFraction = focusFraction,
                isActive = isActive,
                isActivelyPlaying = isActivelyPlaying,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (isActive) onTogglePlayPause() else onSongClick(song, page)
                },
            )
        }
    }
}

@Composable
private fun QuickPickHeroCard(
    song: SongEntity,
    focusFraction: Float,
    isActive: Boolean,
    isActivelyPlaying: Boolean,
    onClick: () -> Unit,
) {
    val morphProgress by animateFloatAsState(
        targetValue = if (isActivelyPlaying) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "quickPickPlayMorph",
    )
    val playButtonColor by animateColorAsState(
        targetValue = if (isActive) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primary,
        animationSpec = tween(220),
        label = "quickPickPlayColor",
    )
    val playIconColor = if (isActive) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimary
    val playShape = remember(morphProgress) { ScallopMorphShape(morphProgress) }
    val cardScale = 0.94f + 0.06f * focusFraction

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleY = cardScale
                alpha = 0.82f + 0.18f * focusFraction
            }
            .clip(HomeCardExtraLarge)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .focusable()
            .clickable(onClick = onClick),
    ) {
        if (!song.coverUrl.isNullOrBlank()) {
            HighResArtworkImage(
                url = song.coverUrl,
                contentDescription = song.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Album,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(84.dp),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.50f to Color.Black.copy(alpha = 0.12f),
                        1f to Color.Black.copy(alpha = 0.88f),
                    ),
                ),
        )

        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 20.dp, end = 16.dp, bottom = 16.dp)
                .graphicsLayer {
                    alpha = ((focusFraction - 0.35f) / 0.65f).coerceIn(0f, 1f)
                },
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(bottom = 4.dp),
            ) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        lineHeight = 28.sp,
                    ),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = song.artistName,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(64.dp)
                    .clip(playShape)
                    .background(playButtonColor)
                    .clickable(
                        onClickLabel = if (isActivelyPlaying) "Pause" else "Play",
                        role = Role.Button,
                        onClick = onClick,
                    ),
            ) {
                Icon(
                    imageVector = if (isActivelyPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isActivelyPlaying) "Pause" else "Play",
                    tint = playIconColor,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}

@Composable
internal fun SongStackShelf(
    songs: List<SongEntity>,
    state: LazyListState,
    currentSongId: String?,
    isPlaying: Boolean,
    keyPrefix: String,
    haptic: HapticFeedback,
    onSongClick: (SongEntity, Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val distinctSongs = remember(songs) { songs.distinctBy { it.songId } }
    val stacks = remember(distinctSongs) { distinctSongs.chunked(SongStackSize) }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val stackWidth = if (maxWidth * 0.475f >= 320.dp) {
            maxWidth * 0.475f
        } else {
            (maxWidth - 56.dp).coerceAtLeast(264.dp)
        }

        LazyRow(
            state = state,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = state, snapPosition = SnapPosition.Start),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            itemsIndexed(
                items = stacks,
                key = { idx, stack -> "${keyPrefix}_stack_${idx}_${stack.first().songId}" },
                contentType = { _, _ -> "song_stack" },
            ) { stackIndex, stack ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = HomeCardExtraLarge,
                    modifier = Modifier.width(stackWidth),
                ) {
                    Column(modifier = Modifier.padding(vertical = 8.dp)) {
                        stack.forEachIndexed { rowIdx, song ->
                            val globalIndex = stackIndex * SongStackSize + rowIdx
                            val isActive = song.songId == currentSongId
                            HomeSongRow(
                                song = song,
                                isActive = isActive,
                                isPlaying = isPlaying && isActive,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (isActive) onTogglePlayPause() else onSongClick(song, globalIndex)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeSongRow(
    song: SongEntity,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
) {
    val rowBg by animateColorAsState(
        targetValue = if (isActive) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f) else Color.Transparent,
        animationSpec = tween(180),
        label = "homeSongRowBg",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(rowBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            if (!song.coverUrl.isNullOrBlank()) {
                HighResArtworkImage(
                    url = song.coverUrl,
                    contentDescription = song.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
            if (isActive) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.42f)),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = songSubtitle(song),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(32.dp),
        ) {
            val rowPlaying = isActive && isPlaying
            Icon(
                imageVector = if (rowPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (rowPlaying) "Pause" else "Play",
                tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun SpeedDialPagerSection(
    songs: List<SongEntity>,
    currentSongId: String?,
    isPlaying: Boolean,
    haptic: HapticFeedback,
    onSongClick: (SongEntity, Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val distinctSongs = remember(songs) { songs.distinctBy { it.songId }.take(26) }
    if (distinctSongs.isEmpty()) return

    val songIndexById = remember(distinctSongs) {
        distinctSongs.mapIndexed { idx, s -> s.songId to idx }.toMap()
    }
    val tiles: List<SongEntity?> = remember(distinctSongs) {
        buildList {
            addAll(distinctSongs)
            add(null) // trailing Random/Shuffle tile
        }
    }
    val tilePages = remember(tiles) { tiles.chunked(SpeedDialItemsPerPage) }
    val visibleGridRows = remember(tilePages) {
        if (tilePages.size == 1) {
            ((tilePages.first().size + SpeedDialGridColumns - 1) / SpeedDialGridColumns)
                .coerceIn(1, SpeedDialGridRows)
        } else {
            SpeedDialGridRows
        }
    }
    val pagerState = rememberPagerState(pageCount = { tilePages.size })

    LaunchedEffect(tilePages.size) {
        if (pagerState.currentPage > tilePages.lastIndex) {
            pagerState.scrollToPage(tilePages.lastIndex.coerceAtLeast(0))
        }
    }

    val selectedDotIndex by remember(pagerState, tilePages) {
        derivedStateOf {
            (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                .roundToInt()
                .coerceIn(0, (tilePages.size - 1).coerceAtLeast(0))
        }
    }
    val spacing = 10.dp

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = HomeCardExtraLarge,
        modifier = modifier
            .padding(horizontal = 12.dp)
            .fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(vertical = 12.dp)) {
            BoxWithConstraints(
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .fillMaxWidth(),
            ) {
                val tileSize = (maxWidth - spacing * (SpeedDialGridColumns - 1)) / SpeedDialGridColumns
                val gridHeight = (tileSize * visibleGridRows) + (spacing * (visibleGridRows - 1))

                HorizontalPager(
                    state = pagerState,
                    pageSize = PageSize.Fill,
                    pageSpacing = spacing,
                    key = { page ->
                        val first = tilePages.getOrNull(page)?.firstOrNull()?.songId
                        "sd_page_${page}_${first ?: "tail"}"
                    },
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(gridHeight),
                ) { page ->
                    val pageTiles = tilePages.getOrNull(page) ?: return@HorizontalPager
                    Column(
                        verticalArrangement = Arrangement.spacedBy(spacing),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        pageTiles.chunked(SpeedDialGridColumns).forEach { rowTiles ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(spacing),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                rowTiles.forEach { song ->
                                    if (song == null) {
                                        SpeedDialRandomTile(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                val idx = Random.nextInt(distinctSongs.size)
                                                onSongClick(distinctSongs[idx], idx)
                                            },
                                            modifier = Modifier.size(tileSize),
                                        )
                                    } else {
                                        val isActive = song.songId == currentSongId
                                        val songIdx = songIndexById[song.songId] ?: 0
                                        SpeedDialSquareTile(
                                            song = song,
                                            isActive = isActive,
                                            isPlaying = isPlaying,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                if (isActive) onTogglePlayPause() else onSongClick(song, songIdx)
                                            },
                                            modifier = Modifier.size(tileSize),
                                        )
                                    }
                                }
                                repeat(SpeedDialGridColumns - rowTiles.size) {
                                    Spacer(modifier = Modifier.size(tileSize))
                                }
                            }
                        }
                    }
                }
            }

            if (tilePages.size > 1) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    repeat(tilePages.size) { index ->
                        val isSelected = index == selectedDotIndex
                        val dotColor by animateColorAsState(
                            targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                            animationSpec = tween(200),
                            label = "speedDialDotColor",
                        )
                        val dotWidth by animateDpAsState(
                            targetValue = if (isSelected) 22.dp else 8.dp,
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                            label = "speedDialDotWidth",
                        )
                        Surface(
                            color = dotColor,
                            shape = CircleShape,
                            modifier = Modifier
                                .width(dotWidth)
                                .height(8.dp),
                        ) {}
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedDialSquareTile(
    song: SongEntity,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor by animateColorAsState(
        targetValue = if (isActive) MaterialTheme.colorScheme.inverseOnSurface else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = tween(200),
        label = "sdContainerColor",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (isActive) 3.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow),
        label = "sdBorderWidth",
    )
    val playingScale by animateFloatAsState(
        targetValue = if (isPlaying && isActive) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "sdScale",
    )
    val tileShape = if (isActive) HomeCardExtraLarge else HomeCardLarge

    Surface(
        color = containerColor,
        contentColor = Color.White,
        shape = tileShape,
        tonalElevation = if (isActive) 8.dp else 2.dp,
        border = if (borderWidth > 0.dp) BorderStroke(borderWidth, MaterialTheme.colorScheme.inverseOnSurface) else null,
        modifier = modifier
            .aspectRatio(1f)
            .scale(playingScale)
            .clip(tileShape)
            .focusable()
            .clickable(onClick = onClick),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (!song.coverUrl.isNullOrBlank()) {
                HighResArtworkImage(
                    url = song.coverUrl,
                    contentDescription = song.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(86.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.34f),
                                Color.Black.copy(alpha = 0.78f),
                            ),
                        ),
                    ),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 6.dp, bottom = 8.dp),
            ) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isActive && isPlaying) {
                    Icon(
                        imageVector = Icons.Rounded.Pause,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            if (song.isLiked) {
                Icon(
                    imageVector = Icons.Rounded.Bookmark,
                    contentDescription = "Saved",
                    tint = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun SpeedDialRandomTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = HomeCardLarge,
        modifier = modifier.aspectRatio(1f),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(6.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .background(
                        color = MaterialTheme.colorScheme.primary,
                        shape = Cookie9Shape,
                    ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                text = "Shuffle",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun KeepListeningShelf(
    songs: List<SongEntity>,
    currentSongId: String?,
    isPlaying: Boolean,
    haptic: HapticFeedback,
    onSongClick: (SongEntity, Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val distinctSongs = remember(songs) { songs.distinctBy { it.songId } }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val cardWidth = if (maxWidth >= 600.dp) 184.dp else 160.dp
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            itemsIndexed(
                items = distinctSongs,
                key = { idx, song -> "kl_${idx}_${song.songId}" },
                contentType = { _, _ -> "keep_listening_song" },
            ) { index, song ->
                val isActive = song.songId == currentSongId
                KeepListeningCard(
                    song = song,
                    isActive = isActive,
                    isPlaying = isPlaying,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (isActive) onTogglePlayPause() else onSongClick(song, index)
                    },
                    modifier = Modifier.width(cardWidth),
                )
            }
        }
    }
}

@Composable
private fun KeepListeningCard(
    song: SongEntity,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor by animateColorAsState(
        targetValue = if (isActive) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = tween(200),
        label = "klContainer",
    )
    val contentColor = if (isActive) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
    val subtitleColor = if (isActive) MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = HomeCardExtraLarge,
        modifier = modifier
            .clip(HomeCardExtraLarge)
            .focusable()
            .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Box {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(HomeCardLarge)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    if (!song.coverUrl.isNullOrBlank()) {
                        HighResArtworkImage(
                            url = song.coverUrl,
                            contentDescription = song.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(38.dp),
                        )
                    }
                }
                FilledIconButton(
                    onClick = onClick,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(38.dp),
                ) {
                    Icon(
                        imageVector = if (isActive && isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isActive && isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = songSubtitle(song),
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun AccountPlaylistsCard(
    playlists: List<PlaylistEntity>,
    activeAccount: YouTubeAccountEntity?,
    haptic: HapticFeedback,
    onAccountClick: () -> Unit,
    onPlaylistClick: (PlaylistEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val distinctPlaylists = remember(playlists) { playlists.distinctBy { it.playlistId } }
    if (distinctPlaylists.isEmpty()) return

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = HomeCardExtraLarge,
        modifier = modifier
            .padding(horizontal = 12.dp)
            .fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(top = 4.dp, bottom = 14.dp)) {
            HomeSectionHeader(
                label = "Your playlists",
                title = activeAccount?.name?.ifBlank { "Library" } ?: "Library",
                thumbnail = {
                    if (!activeAccount?.avatarUrl.isNullOrBlank()) {
                        HighResArtworkImage(
                            url = activeAccount?.avatarUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape),
                        )
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                },
                onClick = onAccountClick,
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
            ) {
                items(
                    items = distinctPlaylists,
                    key = { "pl_${it.playlistId}" },
                    contentType = { "account_playlist" },
                ) { pl ->
                    Column(
                        modifier = Modifier
                            .width(148.dp)
                            .clip(HomeCardLarge)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onPlaylistClick(pl)
                            }
                            .padding(bottom = 4.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(148.dp)
                                .clip(HomeCardLarge)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        ) {
                            if (!pl.coverUrl.isNullOrBlank()) {
                                HighResArtworkImage(
                                    url = pl.coverUrl,
                                    contentDescription = pl.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.QueueMusic,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(44.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = pl.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = pl.description?.takeIf { it.isNotBlank() } ?: "Playlist",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ArtistDiscoveryDecksShelf(
    shelves: List<Pair<String, List<SongEntity>>>,
    currentSongId: String?,
    isPlaying: Boolean,
    haptic: HapticFeedback,
    onSongClick: (List<SongEntity>, Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (shelves.isEmpty()) return
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val deckWidth = (maxWidth - 40.dp).coerceIn(308.dp, 460.dp)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            itemsIndexed(
                items = shelves,
                key = { idx, pair -> "artist_deck_${idx}_${pair.first}" },
                contentType = { _, _ -> "discovery_deck" },
            ) { _, (artistName, artistSongs) ->
                ArtistDiscoveryDeckCard(
                    artistName = artistName,
                    songs = artistSongs,
                    currentSongId = currentSongId,
                    isPlaying = isPlaying,
                    haptic = haptic,
                    onSongClick = { idx -> onSongClick(artistSongs, idx) },
                    onTogglePlayPause = onTogglePlayPause,
                    modifier = Modifier.width(deckWidth),
                )
            }
        }
    }
}

@Composable
private fun ArtistDiscoveryDeckCard(
    artistName: String,
    songs: List<SongEntity>,
    currentSongId: String?,
    isPlaying: Boolean,
    haptic: HapticFeedback,
    onSongClick: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val distinctSongs = remember(songs) { songs.distinctBy { it.songId }.take(4) }
    val itemRows = remember(distinctSongs) { distinctSongs.chunked(2) }
    val leadThumb = distinctSongs.firstOrNull { !it.coverUrl.isNullOrBlank() }?.coverUrl

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = HomeCardExtraLarge,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(top = 4.dp, bottom = 14.dp)) {
            HomeSectionHeader(
                label = "More from",
                title = artistName,
                thumbnail = {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(58.dp)
                            .clip(Cookie9Shape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                    ) {
                        if (!leadThumb.isNullOrBlank()) {
                            HighResArtworkImage(
                                url = leadThumb,
                                contentDescription = artistName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                },
                onClick = { onSongClick(0) },
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 14.dp),
            ) {
                itemRows.forEachIndexed { rIdx, rowSongs ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        rowSongs.forEachIndexed { cIdx, song ->
                            val flatIndex = rIdx * 2 + cIdx
                            val isActive = song.songId == currentSongId
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(HomeCardLarge)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (isActive) onTogglePlayPause() else onSongClick(flatIndex)
                                    }
                                    .padding(bottom = 2.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(HomeCardLarge)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                ) {
                                    if (!song.coverUrl.isNullOrBlank()) {
                                        HighResArtworkImage(
                                            url = song.coverUrl,
                                            contentDescription = song.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.MusicNote,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    if (isActive) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.Black.copy(alpha = 0.42f)),
                                        ) {
                                            Icon(
                                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(28.dp),
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = song.albumTitle?.takeIf { it.isNotBlank() } ?: song.artistName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (rowSongs.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlayAllTonalButton(
    onClick: () -> Unit,
) {
    FilledTonalButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = "Play all", maxLines = 1)
    }
}
