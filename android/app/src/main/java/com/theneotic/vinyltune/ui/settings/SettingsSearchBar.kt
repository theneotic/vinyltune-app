package com.theneotic.vinyltune.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal data class SettingsSearchEntry(
    val subPage: SettingsSubPage,
    val title: String,
    val keywords: String,
)

private val SETTINGS_SEARCH_INDEX = listOf(
    SettingsSearchEntry(SettingsSubPage.APPEARANCE, "Appearance Studio", "theme dark oled light monet scheduled accent font ttf icon player layout backdrop mesh blur glass slider scrubber miniplayer navbar tabs swipe"),
    SettingsSearchEntry(SettingsSubPage.PLAYBACK, "Playback & Audio", "dac usb bit perfect dsd dop eq equalizer dsp spatial loudness lufs automix crossfade gapless skip silence bluetooth codec speed pitch"),
    SettingsSearchEntry(SettingsSubPage.VINYL_CANVAS, "Vinyltune Canvas", "motion artwork apple tidal spotify canvas signature turntable tonearm rpm"),
    SettingsSearchEntry(SettingsSubPage.LYRICS, "Lyrics & Translation", "lrclib kugou betterlyrics binimum unison limusic megalobiz ttml qrc mlx editor offset translate romanize ai"),
    SettingsSearchEntry(SettingsSubPage.ACCOUNT, "Account & Sync", "google youtube login cookie multi account sync"),
    SettingsSearchEntry(SettingsSubPage.STATS, "Listening Stats & Replay", "stats replay wrapped posters minutes top artists songs"),
    SettingsSearchEntry(SettingsSubPage.CONTENT, "Content & Local Media", "local folder scanner smb webdav nas explicit videos podcasts"),
    SettingsSearchEntry(SettingsSubPage.BEHAVIOR, "Behavior & Gestures", "swipe sleep timer aod ambient widget haptics keep screen on"),
    SettingsSearchEntry(SettingsSubPage.INTEGRATIONS, "Integrations & Social", "discord rpc kizzy lastfm listenbrainz tealfm spotify cast fcast dlna listen together jam"),
    SettingsSearchEntry(SettingsSubPage.MODULES, "Modules (.vinyl / .arch)", "plugin extension quickjs jiosaavn tidal qobuz module"),
    SettingsSearchEntry(SettingsSubPage.AI_FILTER, "AI & Social Filter", "ai slop block artist alias sponsorblock filter"),
    SettingsSearchEntry(SettingsSubPage.NETWORK, "Internet & Privacy", "proxy socks http doh dns cloudflare potoken botguard screenshot block"),
    SettingsSearchEntry(SettingsSubPage.STORAGE, "Storage & Cache", "cache clear downloads offline limit"),
    SettingsSearchEntry(SettingsSubPage.BACKUP, "Backup & Restore", "export import zip database room drive"),
    SettingsSearchEntry(SettingsSubPage.DEVELOPER, "Developer Options", "logcat diagnostics crash debug benchmark"),
    SettingsSearchEntry(SettingsSubPage.UPDATES, "Updates", "github release apk changelog version"),
    SettingsSearchEntry(SettingsSubPage.ABOUT, "About VinylTune", "version credits license source"),
)

/**
 * Metrolist-style instant searchable settings bar for SettingsScreen.
 */
@Composable
internal fun SettingsSearchBar(
    onOpenSubPage: (SettingsSubPage) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    val matches = remember(query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else SETTINGS_SEARCH_INDEX.filter {
            it.title.lowercase().contains(q) || it.keywords.contains(q)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search settings (e.g. DAC, MLX, Glass, Discord…)", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        )
        if (matches.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            ) {
                Column {
                    matches.take(6).forEach { entry ->
                        ListItem(
                            headlineContent = { Text(entry.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) },
                            supportingContent = { Text("Jump to section", fontSize = 11.sp) },
                            modifier = Modifier.clickable {
                                query = ""
                                onOpenSubPage(entry.subPage)
                            },
                        )
                    }
                }
            }
        }
    }
}
