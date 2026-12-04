package dev.caraalink.aare

import aap_protobuf.service.control.message.ServiceDiscoveryResponseOuterClass.ServiceDiscoveryResponse
import aap_protobuf.service.ServiceOuterClass.Service
import net.prototux.aare.aap.AapSession
import android.util.Log
import net.prototux.aare.aap.ServiceChannel
import net.prototux.aare.aap.channels.InputChannel
import net.prototux.aare.aap.channels.VideoChannel
import aap_protobuf.service.media.shared.message.MediaCodecTypeOuterClass.MediaCodecType

/**
 * Builds the first projection-critical AAP channels without importing AARE's Compose car runtime.
 *
 * AA-Bridge owns the video presentation and input dispatch through the supplied bridges. Audio,
 * sensors, Bluetooth and the remaining optional services are deliberately left for later adapters;
 * they are not silently represented as working channels.
 */
class AareProjectionChannelFactory(
    private val videoBridge: AareVideoChannelBridge,
    private val inputBridge: AareInputChannelBridge,
) {
    @Synchronized
    fun create(
        session: AapSession,
        response: ServiceDiscoveryResponse,
    ): List<ServiceChannel> {
        val channels = ArrayList<ServiceChannel>()
        var mainVideoAdded = false
        var mainDisplayId = 0
        val inputServices = ArrayList<Service>()

        for (service in response.channelsList) {
            when {
                service.hasMediaSinkService() &&
                    service.mediaSinkService.videoConfigsCount > 0 &&
                    service.mediaSinkService.displayType.number == MAIN_DISPLAY &&
                    !mainVideoAdded -> {
                    mainDisplayId = service.mediaSinkService.displayId
                    val codec = chooseVideoCodec(service)
                    val video = VideoChannel(
                        service = service,
                        listener = videoBridge,
                        codec = codec,
                    )
                    videoBridge.attach(video)
                    channels += video
                    mainVideoAdded = true
                }

                service.hasInputSourceService() -> inputServices += service
            }
        }

        // A head unit can advertise input channels for a cluster as well as the main screen.
        // Match the main video display first, and reject secondary/empty touch panels when possible.
        fun hasPrimaryTouch(candidate: Service) =
            candidate.inputSourceService.touchscreenList.any {
                (it.width > 0 || it.height > 0) && !it.isSecondary
            }

        val primaryInput = inputServices.firstOrNull {
            it.inputSourceService.displayId == mainDisplayId && hasPrimaryTouch(it)
        } ?: inputServices.firstOrNull { candidate -> hasPrimaryTouch(candidate) }
            ?: inputServices.firstOrNull { it.inputSourceService.displayId == mainDisplayId }
            ?: inputServices.firstOrNull()

        primaryInput?.let { channels += inputBridge.createChannel(it) }

        Log.i(TAG, "AA-Bridge AAP channels: video=${if (mainVideoAdded) "main" else "unavailable"}, " +
            "input=${if (primaryInput != null) "main" else "unavailable"}")
        return channels
    }

    private fun chooseVideoCodec(service: Service): MediaCodecType {
        val advertised = service.mediaSinkService.videoConfigsList.map { config ->
            if (config.hasVideoCodecType()) config.videoCodecType
            else MediaCodecType.MEDIA_CODEC_VIDEO_H264_BP
        }.toSet()

        val candidates = listOf(
            MediaCodecType.MEDIA_CODEC_VIDEO_AV1 to AareVideoCodecKind.AV1,
            MediaCodecType.MEDIA_CODEC_VIDEO_H265 to AareVideoCodecKind.H265,
            MediaCodecType.MEDIA_CODEC_VIDEO_VP9 to AareVideoCodecKind.VP9,
            MediaCodecType.MEDIA_CODEC_VIDEO_H264_BP to AareVideoCodecKind.H264,
        )
        return candidates.firstOrNull { (codec, kind) ->
            codec in advertised && AareVideoEncoder.hardwareEncodes(kind)
        }?.first ?: MediaCodecType.MEDIA_CODEC_VIDEO_H264_BP
    }

    companion object {
        private const val TAG = "AareProjectionChannels"
        private const val MAIN_DISPLAY = 0
    }
}
