/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.theneotic.vinyltune.data.innertube.core.pages

import com.theneotic.vinyltune.data.innertube.core.models.Album
import com.theneotic.vinyltune.data.innertube.core.models.Artist
import com.theneotic.vinyltune.data.innertube.core.models.BrowseEndpoint
import com.theneotic.vinyltune.data.innertube.core.models.PlaylistPanelVideoRenderer
import com.theneotic.vinyltune.data.innertube.core.models.SongItem
import com.theneotic.vinyltune.data.innertube.core.models.WatchEndpoint
import com.theneotic.vinyltune.data.innertube.core.models.oddElements
import com.theneotic.vinyltune.data.innertube.core.models.splitBySeparator
import com.theneotic.vinyltune.data.innertube.core.utils.parseTime

data class NextResult(
    val title: String? = null,
    val items: List<SongItem>,
    val currentIndex: Int? = null,
    val lyricsEndpoint: BrowseEndpoint? = null,
    val relatedEndpoint: BrowseEndpoint? = null,
    val continuation: String?,
    val endpoint: WatchEndpoint, // current or continuation next endpoint
    val queueChips: List<QueueChip> = emptyList(),
)

data class QueueChip(
    val id: String,
    val title: String,
    val selected: Boolean,
    val endpoint: WatchEndpoint,
    val deselectEndpoint: WatchEndpoint? = null,
)

object NextPage {
    fun fromPlaylistPanelVideoRenderer(renderer: PlaylistPanelVideoRenderer): SongItem? {
        val longByLineRuns = renderer.longBylineText?.runs?.splitBySeparator() ?: return null
        val thumbnail = renderer.thumbnail.thumbnails.lastOrNull() ?: return null
        return SongItem(
            id = renderer.videoId ?: return null,
            title =
                renderer.title
                    ?.runs
                    ?.firstOrNull()
                    ?.text ?: return null,
            artists =
                longByLineRuns.firstOrNull()?.oddElements()?.map {
                    Artist(
                        name = it.text,
                        id = it.navigationEndpoint?.browseEndpoint?.browseId,
                    )
                } ?: return null,
            album =
                longByLineRuns
                    .getOrNull(1)
                    ?.firstOrNull()
                    ?.takeIf {
                        it.navigationEndpoint?.browseEndpoint != null
                    }?.let {
                        Album(
                            name = it.text,
                            id = it.navigationEndpoint?.browseEndpoint?.browseId!!,
                        )
                    },
            duration =
                renderer.lengthText
                    ?.runs
                    ?.firstOrNull()
                    ?.text
                    ?.parseTime() ?: return null,
            thumbnail = thumbnail.normalizedUrl,
            thumbnailWidth = thumbnail.width,
            thumbnailHeight = thumbnail.height,
            explicit =
                renderer.badges?.find {
                    it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE"
                } != null,
            endpoint = renderer.navigationEndpoint.anyWatchEndpoint,
        )
    }
}
