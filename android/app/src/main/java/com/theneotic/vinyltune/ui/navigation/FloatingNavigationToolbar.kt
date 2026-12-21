package com.theneotic.vinyltune.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.theneotic.vinyltune.ui.theme.*

enum class AppTab(val title: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    EXPLORE("Explore", Icons.Rounded.Explore),
    SEARCH("Search", Icons.Rounded.Search),
    LIBRARY("Library", Icons.Rounded.LibraryMusic),
    STATS("Replay", Icons.Rounded.AutoGraph)
}

private fun CustomNavTab.toAppTab(): AppTab = when (this) {
    CustomNavTab.HOME -> AppTab.HOME
    CustomNavTab.EXPLORE -> AppTab.EXPLORE
    CustomNavTab.SEARCH -> AppTab.SEARCH
    CustomNavTab.LIBRARY -> AppTab.LIBRARY
    CustomNavTab.STATS -> AppTab.STATS
}

@Composable
fun FloatingNavigationToolbar(
    currentTab: AppTab,
    onTabSelected: (AppTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val appearance = LocalAppearance.current
    val primaryColor = MaterialTheme.colorScheme.primary

    val tabsToShow = remember(appearance.visibleNavTabs, appearance.enableStatsDashboard) {
        appearance.visibleNavTabs
            .map { it.toAppTab() }
            .filter { appearance.enableStatsDashboard || it != AppTab.STATS }
            .ifEmpty { listOf(AppTab.HOME, AppTab.EXPLORE, AppTab.LIBRARY) }
    }

    val isLight = appearance.themeMode == ThemeMode.LIGHT
    val isGlass = appearance.navBarStyle == NavBarStyle.LIQUID_GLASS_PILL && appearance.liquidGlassEnabled
    val isCompact = appearance.navBarStyle == NavBarStyle.COMPACT_EDGE
    val isSplit = appearance.navBarStyle == NavBarStyle.AT_APPLE_MUSIC_SPLIT
    val isConnected = appearance.navBarStyle == NavBarStyle.AT_CONNECTED_MORPH

    val barBgColors = when {
        isGlass -> listOf(
            MaterialTheme.colorScheme.surface.copy(alpha = if (isLight) 0.74f else 0.58f),
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isLight) 0.62f else 0.46f)
        )
        isLight -> listOf(
            MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.90f)
        )
        appearance.themeMode == ThemeMode.OLED_BLACK -> listOf(
            MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
            PureBlack
        )
        else -> listOf(
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f),
            MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
        )
    }

    val specularBorderBrush = remember(isGlass, isLight) {
        if (isGlass) {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (isLight) 0.72f else 0.36f),
                    Color.White.copy(alpha = if (isLight) 0.18f else 0.08f),
                    Color.White.copy(alpha = if (isLight) 0.42f else 0.20f),
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (isLight) 0.4f else 0.16f),
                    Color.White.copy(alpha = 0.06f),
                )
            )
        }
    }

    val containerShape = when {
        isCompact -> RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        isConnected -> RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 28.dp, bottomEnd = 28.dp)
        else -> CircleShape
    }
    val horizontalPad = if (isCompact) 0.dp else if (isConnected) 12.dp else 12.dp
    val verticalPad = if (isCompact) 0.dp else if (isConnected) 4.dp else 8.dp
    val barBorderColor = if (isGlass) {
        Color.White.copy(alpha = if (isLight) 0.55f else 0.22f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = if (isLight) 0.5f else 0.4f)
    }

    val mainTabs = if (isSplit) tabsToShow.filter { it != AppTab.SEARCH } else tabsToShow
    val showSplitSearch = isSplit && tabsToShow.contains(AppTab.SEARCH)
    val selectedIndex = mainTabs.indexOf(currentTab).coerceAtLeast(0)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad, vertical = verticalPad),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (showSplitSearch) 10.dp else 0.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .clip(containerShape)
                .background(Brush.verticalGradient(colors = barBgColors))
                .border(
                    width = if (isGlass) 0.75.dp else 1.dp,
                    brush = if (isGlass) specularBorderBrush else Brush.linearGradient(listOf(barBorderColor, barBorderColor)),
                    shape = containerShape
                )
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            if (isGlass && mainTabs.isNotEmpty()) {
                val slotWidth = maxWidth / mainTabs.size
                val indicatorOffset by androidx.compose.animation.core.animateDpAsState(
                    targetValue = slotWidth * selectedIndex,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 380f),
                    label = "liquidGlassPillOffset"
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = indicatorOffset)
                        .width(slotWidth)
                        .height(52.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (isLight) 0.65f else 0.18f),
                                    primaryColor.copy(alpha = if (isLight) 0.14f else 0.20f),
                                )
                            )
                        )
                        .border(
                            width = 0.6.dp,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (isLight) 0.85f else 0.42f),
                                    primaryColor.copy(alpha = 0.35f),
                                )
                            ),
                            shape = CircleShape
                        )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                mainTabs.forEach { tab ->
                    val isSelected = tab == currentTab

                    val iconScale by animateFloatAsState(
                        targetValue = if (isSelected && !appearance.reduceAnimation) 1.10f else 1.0f,
                        animationSpec = spring(
                            dampingRatio = if (isGlass) 0.72f else Spring.DampingRatioMediumBouncy,
                            stiffness = if (isGlass) 320f else Spring.StiffnessMedium
                        ),
                        label = "tabScale"
                    )

                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        label = "tabColor"
                    )

                    val pillBackground by animateColorAsState(
                        targetValue = when {
                            isGlass -> Color.Transparent // handled by sliding Liquid Glass pill above
                            isSelected -> MaterialTheme.colorScheme.primaryContainer
                            else -> Color.Transparent
                        },
                        label = "tabPillBg"
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(pillBackground)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (appearance.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                onTabSelected(tab)
                            }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.scale(iconScale)
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.title,
                                tint = contentColor,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tab.title,
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = contentColor
                            )
                        }
                    }
                }
            }
        }

        if (showSplitSearch) {
            val searchSelected = currentTab == AppTab.SEARCH
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(
                        if (searchSelected) primaryColor.copy(alpha = 0.22f)
                        else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.90f)
                    )
                    .border(0.8.dp, barBorderColor, CircleShape)
                    .clickable {
                        if (appearance.hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        onTabSelected(AppTab.SEARCH)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = if (searchSelected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}
