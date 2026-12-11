package com.lagradost.cloudstream3.ui.player

import android.app.Activity
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.annotation.OptIn
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.utils.DataStoreHelper
import com.lagradost.cloudstream3.utils.DrmExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.UIHelper.navigate
import com.lagradost.cloudstream3.utils.UIHelper.toPx

/** A small video in the corner that keeps playing while you browse the app. */
@OptIn(UnstableApi::class)
object MiniPlayer {
    private var player: ExoPlayer? = null
    private var box: FrameLayout? = null
    private var videoId: Int? = null
    private var observer: DefaultLifecycleObserver? = null
    private var owner: FragmentActivity? = null

    fun close() {
        player?.let {
            // Remember where we stopped, so the full player resumes from here
            if (it.duration > 0) DataStoreHelper.setViewPos(videoId, it.currentPosition, it.duration)
            it.release()
        }
        player = null
        box?.let { view -> (view.parent as? ViewGroup)?.removeView(view) }
        box = null
        observer?.let { owner?.lifecycle?.removeObserver(it) }
        observer = null
        owner = null
    }

    fun show(
        activity: Activity,
        link: ExtractorLink?,
        file: ExtractorUri?,
        position: Long,
        id: Int?,
        generator: VideoGenerator<*>?,
        index: Int,
    ) {
        close()
        val host = activity as? FragmentActivity ?: return
        // DRM and torrent streams are not supported here
        if (link is DrmExtractorLink) return
        if (link != null && link.type != ExtractorLinkType.VIDEO &&
            link.type != ExtractorLinkType.M3U8 && link.type != ExtractorLinkType.DASH
        ) return
        val uri = link?.url ?: file?.uri?.toString() ?: return

        val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)
        link?.getAllHeaders()?.let { headers ->
            http.setDefaultRequestProperties(headers)
            headers.entries.firstOrNull { it.key.equals("user-agent", true) }
                ?.let { http.setUserAgent(it.value) }
        }
        val item = MediaItem.Builder().setUri(uri).apply {
            if (link?.type == ExtractorLinkType.M3U8) setMimeType(MimeTypes.APPLICATION_M3U8)
            if (link?.type == ExtractorLinkType.DASH) setMimeType(MimeTypes.APPLICATION_MPD)
        }.build()
        val exo = ExoPlayer.Builder(host)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(host, http)))
            .build()
        exo.setAudioAttributes(AudioAttributes.DEFAULT, true)
        exo.setMediaItem(item, position)
        exo.prepare()
        exo.play()
        player = exo
        videoId = id

        fun button(icon: Int, action: (ImageView) -> Unit) = ImageView(host).apply {
            setImageResource(icon)
            setColorFilter(Color.WHITE)
            setBackgroundColor(Color.argb(150, 0, 0, 0))
            setPadding(6.toPx, 6.toPx, 6.toPx, 6.toPx)
            setOnClickListener { action(this) }
        }

        val video = PlayerView(host).apply {
            useController = false
            this.player = exo
        }
        val view = FrameLayout(host).apply {
            setBackgroundColor(Color.BLACK)
            elevation = 30.toPx.toFloat()
            addView(video, -1, -1)
            addView(button(R.drawable.netflix_pause) { icon ->
                if (exo.isPlaying) exo.pause() else exo.play()
                icon.alpha = if (exo.playWhenReady) 1f else 0.5f
            }, FrameLayout.LayoutParams(32.toPx, 32.toPx, Gravity.BOTTOM or Gravity.START))
            addView(button(R.drawable.ic_baseline_close_24) { close() },
                FrameLayout.LayoutParams(32.toPx, 32.toPx, Gravity.TOP or Gravity.END))
        }
        // Tap the video to go back to the full player
        video.setOnClickListener {
            if (generator != null) {
                close()
                host.navigate(
                    R.id.global_to_navigation_player,
                    GeneratorPlayer.newInstance(generator, index)
                )
            }
        }

        val width = 200.toPx
        host.addContentView(view, FrameLayout.LayoutParams(width, width * 9 / 16).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            marginEnd = 8.toPx
            bottomMargin = 110.toPx
        })
        box = view

        // Pause when you leave the app
        val watcher = object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) {
                player?.pause()
            }

            override fun onDestroy(owner: LifecycleOwner) = close()
        }
        host.lifecycle.addObserver(watcher)
        observer = watcher
        owner = host
    }
}
