package dev.caraalink.aare

import android.content.Context
import aap_protobuf.service.control.message.ServiceDiscoveryResponseOuterClass.ServiceDiscoveryResponse
import aap_protobuf.service.media.sink.message.VideoCodecResolutionTypeOuterClass.VideoCodecResolutionType
import aap_protobuf.service.media.sink.message.VideoConfigurationOuterClass.VideoConfiguration
import aap_protobuf.service.media.sink.message.VideoFrameRateTypeOuterClass.VideoFrameRateType
import aap_protobuf.service.media.shared.message.MediaCodecTypeOuterClass.MediaCodecType
import net.prototux.aare.aap.AapSession
import net.prototux.aare.aap.ServiceChannel

/**
 * Owns the AA-Bridge adapters used by an embedded AAP session.
 *
 * The connection/service layer supplies the USB or wireless Transport separately. This runtime
 * only joins AAP's video and input channels to the existing AA-Bridge dashboard and input surface.
 */
class AareProjectionRuntime(
    context: Context,
    onOpenAa: () -> Unit,
    onLaunchApp: (String) -> Unit,
    onFailure: (Throwable) -> Unit = {},
) : AutoCloseable {
    private val host = AareCarProjectionHost(context, onOpenAa, onLaunchApp)
    private val videoBridge = AareVideoChannelBridge(::resolveVideoFormat, host, onFailure)
    private val inputDispatcher = AareInputReportDispatcher(
        projection = host::currentProjection,
        projectionSize = host::projectionSize,
    )
    private val inputBridge = AareInputChannelBridge(inputDispatcher)
    private val channelFactory = AareProjectionChannelFactory(videoBridge, inputBridge)

    fun createChannels(
        session: AapSession,
        response: ServiceDiscoveryResponse,
    ): List<ServiceChannel> = channelFactory.create(session, response)

    override fun close() {
        videoBridge.close()
    }

    private fun resolveVideoFormat(config: VideoConfiguration): AareVideoChannelBridge.VideoFormat {
        val (width, height) = when (
            if (config.hasCodecResolution()) config.codecResolution
            else VideoCodecResolutionType.VIDEO_1280x720
        ) {
            VideoCodecResolutionType.VIDEO_800x480 -> 800 to 480
            VideoCodecResolutionType.VIDEO_1280x720 -> 1280 to 720
            VideoCodecResolutionType.VIDEO_1920x1080 -> 1920 to 1080
            VideoCodecResolutionType.VIDEO_2560x1440 -> 2560 to 1440
            VideoCodecResolutionType.VIDEO_3840x2160 -> 3840 to 2160
            VideoCodecResolutionType.VIDEO_720x1280 -> 720 to 1280
            VideoCodecResolutionType.VIDEO_1080x1920 -> 1080 to 1920
            VideoCodecResolutionType.VIDEO_1440x2560 -> 1440 to 2560
            VideoCodecResolutionType.VIDEO_2160x3840 -> 2160 to 3840
            else -> 1280 to 720
        }
        val fps = when (
            if (config.hasFrameRate()) config.frameRate else VideoFrameRateType.VIDEO_FPS_30
        ) {
            VideoFrameRateType.VIDEO_FPS_60 -> 60
            else -> 30
        }
        val codec = when (
            if (config.hasVideoCodecType()) config.videoCodecType
            else MediaCodecType.MEDIA_CODEC_VIDEO_H264_BP
        ) {
            MediaCodecType.MEDIA_CODEC_VIDEO_H265 -> AareVideoCodecKind.H265
            MediaCodecType.MEDIA_CODEC_VIDEO_VP9 -> AareVideoCodecKind.VP9
            MediaCodecType.MEDIA_CODEC_VIDEO_AV1 -> AareVideoCodecKind.AV1
            else -> AareVideoCodecKind.H264
        }
        return AareVideoChannelBridge.VideoFormat(
            width = width,
            height = height,
            fps = fps,
            densityDpi = config.density.takeIf { config.hasDensity() && it > 0 } ?: 160,
            codec = codec,
        )
    }
}
