package dev.caraalink.aare

import aap_protobuf.service.media.sink.message.VideoConfigurationOuterClass.VideoConfiguration
import aap_protobuf.service.media.shared.message.UiConfigOuterClass.UiConfig
import net.prototux.aare.aap.channels.VideoChannel
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Connects AARE's AAP video channel to AA-Bridge's hardware encoder.
 *
 * The host owns rendering the supplied encoder surface and must marshal UI
 * operations onto the Android main thread. This class owns only the encoder
 * and the AAP video stream lifecycle; it does not choose or replace either
 * application's screen.
 */
class AareVideoChannelBridge(
    private val resolveFormat: (VideoConfiguration) -> VideoFormat,
    private val host: ProjectionHost,
    private val onFailure: (Throwable) -> Unit = {},
) : VideoChannel.Listener {

    data class VideoFormat(
        val width: Int,
        val height: Int,
        val fps: Int,
        val densityDpi: Int,
        val bitrate: Int = 0,
        val codec: AareVideoCodecKind = AareVideoCodecKind.H264,
    ) {
        init {
            require(width > 0) { "Video width must be positive" }
            require(height > 0) { "Video height must be positive" }
            require(fps > 0) { "Video frame rate must be positive" }
            require(densityDpi > 0) { "Video density must be positive" }
        }
    }

    interface ProjectionHost {
        /** Attach the encoder surface and lay out the selected head-unit projection. */
        fun show(config: VideoConfiguration, format: VideoFormat, surface: android.view.Surface)

        /** Apply a head-unit layout update before acknowledging it to the AAP channel. */
        fun applyUiConfig(config: UiConfig, applied: () -> Unit)

        /** Pause/resume rendering while the head unit switches between native and projected UI. */
        fun setVisible(visible: Boolean)

        /** Request a fresh frame after focus returns or the head unit changes its layout. */
        fun invalidate()

        /** Release the projection host's display and presentation resources. */
        fun release()
    }

    @Volatile
    private var channel: VideoChannel? = null

    @Volatile
    private var encoder: AareVideoEncoder? = null

    private val closed = AtomicBoolean(false)

    /** Attach the VideoChannel immediately after constructing it. */
    fun attach(channel: VideoChannel) {
        check(!closed.get()) { "Video bridge is closed" }
        check(this.channel == null) { "A VideoChannel is already attached" }
        this.channel = channel
    }

    override fun chooseConfiguration(
        configs: List<VideoConfiguration>,
        preferred: List<Int>,
    ): Int {
        require(configs.isNotEmpty()) { "The head unit offered no video configurations" }
        return preferred.firstOrNull { it in configs.indices } ?: 0
    }

    override fun onVideoStart(index: Int, config: VideoConfiguration) {
        if (closed.get()) return
        try {
            stopEncoder()
            val format = resolveFormat(config)
            val target = requireNotNull(channel) { "VideoChannel must be attached before streaming" }

            lateinit var next: AareVideoEncoder
            next = AareVideoEncoder(
                width = format.width,
                height = format.height,
                fps = format.fps,
                kind = format.codec,
                bitrate = format.bitrate.takeIf { it > 0 }
                    ?: AareVideoEncoder.defaultBitrate(format.width, format.height, format.fps),
                sink = object : AareVideoEncoder.Sink {
                    override fun onCodecConfig(data: ByteArray, offset: Int, length: Int) {
                        if (!closed.get() && encoder === next) {
                            target.sendCodecConfig(data, offset, length)
                        }
                    }

                    override fun onFrame(
                        data: ByteArray,
                        offset: Int,
                        length: Int,
                        ptsUs: Long,
                        keyFrame: Boolean,
                    ) {
                        if (closed.get() || encoder !== next) {
                            next.recycle(data)
                            return
                        }
                        target.sendFrame(data, offset, length, ptsUs, keyFrame) { next.recycle(it) }
                    }

                    override fun onError(e: Exception) {
                        if (!closed.get() && encoder === next) onFailure(e)
                    }
                },
            )

            // Publish the encoder before start(): MediaCodec may deliver its first
            // asynchronous output callback as soon as start() returns.
            encoder = next
            next.start()
            host.show(config, format, next.inputSurface)
        } catch (error: Throwable) {
            stopEncoder()
            onFailure(error)
        }
    }

    override fun onVideoFocus(projected: Boolean) {
        encoder?.setSuspended(!projected)
        host.setVisible(projected)
        if (projected) {
            encoder?.requestKeyFrame()
            host.invalidate()
        }
    }

    override fun onKeyFrameNeeded() {
        encoder?.requestKeyFrame()
        host.invalidate()
    }

    override fun onUiConfig(config: UiConfig, applied: () -> Unit) {
        host.applyUiConfig(config) {
            host.invalidate()
            applied()
        }
    }

    /** Safe to call repeatedly from session shutdown and connection teardown. */
    fun close() {
        if (!closed.compareAndSet(false, true)) return
        stopEncoder()
        host.release()
        channel = null
    }

    private fun stopEncoder() {
        val old = encoder
        encoder = null
        old?.stop()
    }
}
