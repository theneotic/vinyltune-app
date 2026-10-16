package com.theneotic.vinylogue.ui.component

import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import timber.log.Timber

@Composable
fun LoopingCanvasVideo(
    videoUrl: String,
    modifier: Modifier = Modifier
) {
    var activePlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(videoUrl) {
        onDispose {
            try {
                activePlayer?.stop()
                activePlayer?.release()
            } catch (_: Exception) {}
            activePlayer = null
        }
    }

    AndroidView(
        factory = { context ->
            TextureView(context).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(surfaceTexture: SurfaceTexture, width: Int, height: Int) {
                        try {
                            val surface = Surface(surfaceTexture)
                            activePlayer?.release()
                            val mp = MediaPlayer().apply {
                                setSurface(surface)
                                setDataSource(videoUrl)
                                isLooping = true
                                setVolume(0f, 0f)
                                setOnPreparedListener { start() }
                                prepareAsync()
                            }
                            activePlayer = mp
                        } catch (e: Exception) {
                            Timber.e(e, "LoopingCanvasVideo: Failed to initialize canvas video")
                        }
                    }

                    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {}

                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                        try {
                            activePlayer?.stop()
                            activePlayer?.release()
                        } catch (_: Exception) {}
                        activePlayer = null
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
                }
            }
        },
        update = {
            // Updated when recomposed
        },
        modifier = modifier.fillMaxSize()
    )
}
