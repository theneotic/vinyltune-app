package com.theneotic.vinylogue.service

import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.theneotic.vinylogue.core.database.VinylogueDatabase
import kotlinx.coroutines.*

class VinylogueAutoService : MediaLibraryService() {

    private var mediaLibrarySession: MediaLibrarySession? = null
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    companion object {
        const val ROOT_ID = "root"
        const val LIKED_ID = "liked"
        const val DOWNLOADS_ID = "downloads"
    }

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this).build()

        val callback = object : MediaLibrarySession.Callback {
            override fun onGetLibraryRoot(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val rootItem = MediaItem.Builder()
                    .setMediaId(ROOT_ID)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setIsBrowsable(true)
                            .setIsPlayable(false)
                            .setTitle("Vinyltune")
                            .build()
                    )
                    .build()
                return Futures.immediateFuture(LibraryResult.ofItem(rootItem, params))
            }

            override fun onGetChildren(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                parentId: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                val items = mutableListOf<MediaItem>()

                if (parentId == ROOT_ID) {
                    items.add(
                        MediaItem.Builder()
                            .setMediaId(LIKED_ID)
                            .setMediaMetadata(
                                MediaMetadata.Builder()
                                    .setIsBrowsable(true)
                                    .setIsPlayable(false)
                                    .setTitle("Liked Songs")
                                    .build()
                            )
                            .build()
                    )
                    items.add(
                        MediaItem.Builder()
                            .setMediaId(DOWNLOADS_ID)
                            .setMediaMetadata(
                                MediaMetadata.Builder()
                                    .setIsBrowsable(true)
                                    .setIsPlayable(false)
                                    .setTitle("Offline Downloads")
                                    .build()
                            )
                            .build()
                    )
                    return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(items), params))
                }

                // If requesting tracks inside folder
                val db = VinylogueDatabase.getInstance(applicationContext)
                val future = SettableFuture<LibraryResult<ImmutableList<MediaItem>>>()

                serviceScope.launch(Dispatchers.IO) {
                    val songEntities = if (parentId == LIKED_ID) {
                        db.songDao().getLikedSongs()
                    } else {
                        db.songDao().getLibrarySongs()
                    }

                    val mediaItems = songEntities.map { song ->
                        MediaItem.Builder()
                            .setMediaId(song.songId)
                            .setUri(song.audioUrl ?: song.localFilePath ?: "")
                            .setMediaMetadata(
                                MediaMetadata.Builder()
                                    .setIsBrowsable(false)
                                    .setIsPlayable(true)
                                    .setTitle(song.title)
                                    .setArtist(song.artistName)
                                    .build()
                            )
                            .build()
                    }
                    future.set(LibraryResult.ofItemList(ImmutableList.copyOf(mediaItems), params))
                }

                return future
            }
        }

        mediaLibrarySession = MediaLibrarySession.Builder(this, player, callback).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onDestroy() {
        serviceScope.cancel()
        mediaLibrarySession?.run {
            player.release()
            release()
            mediaLibrarySession = null
        }
        super.onDestroy()
    }
}

private class SettableFuture<V> : com.google.common.util.concurrent.AbstractFuture<V>() {
    public override fun set(value: V): Boolean = super.set(value)
    public override fun setException(throwable: Throwable): Boolean = super.setException(throwable)
}
