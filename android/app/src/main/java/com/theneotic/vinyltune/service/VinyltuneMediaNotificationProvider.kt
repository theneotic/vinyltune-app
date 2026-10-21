package com.theneotic.vinyltune.service

import android.content.Context
import android.os.Bundle
import androidx.annotation.DrawableRes
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.theneotic.vinyltune.R

@UnstableApi
class VinyltuneMediaNotificationProvider(
    private val context: Context,
    @DrawableRes smallIconResId: Int,
) : MediaNotification.Provider {
    private val delegate =
        DefaultMediaNotificationProvider(
            context,
            { VinyltunePlaybackService.NOTIFICATION_ID },
            VinyltunePlaybackService.CHANNEL_ID,
            R.string.app_name,
        ).apply {
            setSmallIcon(smallIconResId)
        }

    @Volatile
    var latestNotification: MediaNotification? = null
        private set

    fun clearLatestNotification() {
        latestNotification = null
    }

    override fun createNotification(
        mediaSession: MediaSession,
        mediaButtonPreferences: ImmutableList<CommandButton>,
        actionFactory: MediaNotification.ActionFactory,
        onNotificationChangedCallback: MediaNotification.Provider.Callback,
    ): MediaNotification =
        decorate(
            delegate.createNotification(
                mediaSession,
                mediaButtonPreferences,
                actionFactory,
            ) { updatedNotification ->
                onNotificationChangedCallback.onNotificationChanged(decorate(updatedNotification))
            },
        )

    override fun handleCustomCommand(
        session: MediaSession,
        action: String,
        extras: Bundle,
    ): Boolean = delegate.handleCustomCommand(session, action, extras)

    private fun decorate(mediaNotification: MediaNotification): MediaNotification {
        latestNotification = mediaNotification
        return mediaNotification
    }
}
