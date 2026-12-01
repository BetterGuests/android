package com.betterguests.app.ui

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.provider.Settings
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.betterguests.app.R
import java.io.IOException

private const val PLAYBACK_RATE = 0.8f

@Composable
fun HeroMedia(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    Box(modifier.clipToBounds()) {
        Image(
            painterResource(R.drawable.home_hero),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        if (!reduceMotion) HeroVideo()
    }
}

@Composable
private fun HeroVideo() {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var drawing by remember { mutableStateOf(false) }
    val playback = remember { HeroPlayback(context.applicationContext) { drawing = true } }
    DisposableEffect(lifecycle, playback) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> playback.setVisible(true)
                Lifecycle.Event.ON_PAUSE -> playback.setVisible(false)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            playback.release()
        }
    }
    AndroidView(
        factory = { viewContext ->
            TextureView(viewContext).also { view ->
                view.surfaceTextureListener = playback.listenerFor(view)
                view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> playback.cropToFill(view) }
            }
        },
        modifier = Modifier.fillMaxSize().alpha(if (drawing) 1f else 0f),
    )
}

private class HeroPlayback(private val context: Context, private val onFirstFrame: () -> Unit) {
    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var prepared = false
    private var visible = false

    fun listenerFor(view: TextureView) = object : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
            open(view, texture)
        }

        override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {
            cropToFill(view)
        }

        override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
            release()
            return true
        }

        override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {
            if (player?.isPlaying == true) onFirstFrame()
        }
    }

    private fun open(view: TextureView, texture: SurfaceTexture) {
        release()
        val target = Surface(texture)
        surface = target
        val next = MediaPlayer()
        player = next
        try {
            context.resources.openRawResourceFd(R.raw.home_hero_video).use {
                next.setDataSource(it.fileDescriptor, it.startOffset, it.length)
            }
            next.setSurface(target)
            next.setVolume(0f, 0f)
            next.isLooping = true
            next.setOnVideoSizeChangedListener { _, _, _ -> cropToFill(view) }
            next.setOnPreparedListener {
                prepared = true
                apply()
            }
            next.prepareAsync()
        } catch (_: IOException) {
            release()
        }
    }

    fun setVisible(shown: Boolean) {
        visible = shown
        apply()
    }

    private fun apply() {
        val current = player ?: return
        if (!prepared) return
        if (visible) {
            current.playbackParams = PlaybackParams().setSpeed(PLAYBACK_RATE)
            current.start()
        } else if (current.isPlaying) {
            current.pause()
        }
    }

    fun cropToFill(view: TextureView) {
        val current = player ?: return
        val videoWidth = current.videoWidth.toFloat()
        val videoHeight = current.videoHeight.toFloat()
        if (videoWidth <= 0f || videoHeight <= 0f || view.width == 0 || view.height == 0) return
        val scale = maxOf(view.width / videoWidth, view.height / videoHeight)
        val matrix = Matrix()
        matrix.setScale(
            videoWidth * scale / view.width,
            videoHeight * scale / view.height,
            view.width / 2f,
            view.height / 2f,
        )
        view.setTransform(matrix)
    }

    fun release() {
        prepared = false
        player?.release()
        player = null
        surface?.release()
        surface = null
    }
}
