package dev.caraalink.aare

import aap_protobuf.service.ServiceOuterClass.Service
import aap_protobuf.service.inputsource.InputSourceServiceOuterClass.InputSourceService.TouchPad
import aap_protobuf.service.inputsource.message.InputReportOuterClass.InputReport
import net.prototux.aare.aap.channels.InputChannel

/**
 * Exposes AARE's head-unit input channel to AA-Bridge without coupling the
 * AAP reader thread to Android Views or the local dashboard implementation.
 *
 * The host must dispatch UI work to the main thread. Input reports are passed
 * through unchanged so coordinate and key semantics remain owned by AARE.
 */
class AareInputChannelBridge(
    private val listener: Listener,
) : InputChannel.Listener {

    interface Listener {
        /** Called on AAP's reader thread; marshal UI operations to the main thread. */
        fun onInput(report: InputReport)

        /** Called on AAP's reader thread when the head unit changes touchpad settings. */
        fun onTouchPadUpdate(pad: TouchPad) {}
    }

    fun createChannel(service: Service): InputChannel = InputChannel(service, this)

    override fun onInput(report: InputReport) {
        listener.onInput(report)
    }

    override fun onTouchPadUpdate(pad: TouchPad) {
        listener.onTouchPadUpdate(pad)
    }
}
