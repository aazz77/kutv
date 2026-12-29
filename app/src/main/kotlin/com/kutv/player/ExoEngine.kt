package com.kutv.player

import android.view.Surface
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecRenderer
import com.kutv.data.Ctx

/**
 * ExoPlayer (media3) 硬解内核 (MediaCodec).
 *
 * 仅使用 [DefaultRenderersFactory] 的系统硬解渲染器, 不引入 NextLib / FFmpeg 软解扩展;
 * 本类只做内核事件 → [PlayerListener] 的翻译, 让上层与内核无关.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class ExoEngine : PlayerEngine {

    private val exo: ExoPlayer = ExoPlayer.Builder(Ctx.app).apply {
        setRenderersFactory(
            DefaultRenderersFactory(Ctx.app)
                .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF),
        )
        setMediaSourceFactory(PlayerDataSourceFactory.asMediaSourceFactory())
    }.build()

    override var listener: PlayerListener? = null

    private var startMs = 0L
    private var ready = false
    private var warnedNoVideoRenderer = false

    init {
        exo.addListener(object : Player.Listener {

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                listener?.onPlayingChanged(isPlaying)
            }

            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_BUFFERING -> listener?.onBuffering(true)
                    Player.STATE_READY -> {
                        listener?.onBuffering(false)
                        if (!ready) {
                            ready = true
                            if (startMs > 0) exo.seekTo(startMs)
                            listener?.onReady()
                        }
                    }
                    Player.STATE_ENDED -> listener?.onEnded()
                    else -> Unit
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                listener?.onBuffering(false)
                android.util.Log.w("ExoEngine", "play error ${error.errorCodeName}", error)
                listener?.onError(error.errorCode, "播放失败: ${com.kutv.ui.ErrorText.playback(error)}")
            }

            override fun onTracksChanged(tracks: Tracks) {
                // 纯硬解模式下若完全没有视频渲染器, 直接给出明确错误而不是静音只放声音.
                val hasVideoRenderer = (0 until exo.rendererCount).any { exo.getRenderer(it) is MediaCodecRenderer }
                if (!hasVideoRenderer && !warnedNoVideoRenderer) {
                    warnedNoVideoRenderer = true
                    exo.stop()
                    listener?.onBuffering(false)
                    listener?.onError(
                        PlayerEngines.ERROR_NO_DECODER,
                        "当前设备不支持该视频格式的硬解",
                    )
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val ratio = videoSize.pixelWidthHeightRatio
                    val rotation = try { exo.videoFormat?.rotationDegrees ?: 0 } catch (_: Exception) { 0 }
                    listener?.onVideoSize(
                        videoSize.width,
                        videoSize.height,
                        if (ratio > 0f) ratio else 1f,
                        if (rotation == 90 || rotation == 270) rotation else 0,
                    )
                }
            }
        })
    }

    override val isPlaying: Boolean get() = exo.isPlaying
    override val currentPosition: Long get() = exo.currentPosition.coerceAtLeast(0L)
    override val duration: Long
        get() = if (exo.duration == C.TIME_UNSET) 0L else exo.duration.coerceAtLeast(0L)
    override val bufferedPosition: Long get() = exo.bufferedPosition.coerceAtLeast(0L)

    override fun setSurface(surface: Surface?) {
        exo.setVideoSurface(surface)
    }

    override fun open(request: PlayRequest) {
        PlayerHeaders.current = request.headers
        startMs = request.startMs
        ready = false
        warnedNoVideoRenderer = false
        val item = MediaItem.Builder()
            .setUri(request.url)
            .apply { request.mimeType?.let { setMimeType(it) } }
            .build()
        exo.setMediaItem(item)
        exo.prepare()
    }

    override fun play() = exo.play()
    override fun pause() = exo.pause()
    override fun stop() {
        exo.stop()
        ready = false
    }

    override fun seekTo(ms: Long) = exo.seekTo(ms)
    override fun setSpeed(speed: Float) = exo.setPlaybackSpeed(speed)
    override fun release() = exo.release()
    override fun describe(): String = "ExoPlayer · MediaCodec 硬解"
}
