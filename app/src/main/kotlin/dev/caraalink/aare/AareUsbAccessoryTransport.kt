package dev.caraalink.aare

import android.hardware.usb.UsbAccessory
import android.hardware.usb.UsbManager
import android.os.ParcelFileDescriptor
import net.prototux.aare.aap.Transport
import java.io.BufferedOutputStream
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * AAP transport over the Android Open Accessory bulk endpoints.
 *
 * This is deliberately separate from AA-Bridge's existing CarbitLink/ADB
 * transport: both protocols cannot own the same accessory file descriptor.
 */
class AareUsbAccessoryTransport(
    usbManager: UsbManager,
    val accessory: UsbAccessory,
) : Transport {
    private val descriptor: ParcelFileDescriptor =
        usbManager.openAccessory(accessory)
            ?: throw IOException("Cannot open Android Auto USB accessory: ${accessory.model}")

    override val name: String =
        "AAP USB ${accessory.manufacturer} ${accessory.model} ${accessory.version}"

    // USB bulk reads need at least one full transfer buffer; AARE's frame reader uses 64 KiB.
    override val input = FileInputStream(descriptor.fileDescriptor)
    override val output = BufferedOutputStream(
        FileOutputStream(descriptor.fileDescriptor),
        OUTPUT_BUFFER_BYTES,
    )

    private val closed = AtomicBoolean(false)

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        // Closing the descriptor first unblocks a reader waiting in a bulk read.
        runCatching { descriptor.close() }
        runCatching { input.close() }
        runCatching { output.close() }
    }

    companion object {
        private const val OUTPUT_BUFFER_BYTES = 64 * 1024

        /** Only these accessory models identify the standard Android Auto AOA transport. */
        private val ANDROID_AUTO_MODELS = setOf(
            "Android Auto",
            "Android Open Automotive Protocol",
        )

        fun isAndroidAuto(accessory: UsbAccessory): Boolean =
            isAndroidAutoModel(accessory.model)

        /** Kept pure so accessory routing can be regression-tested without a USB device. */
        internal fun isAndroidAutoModel(model: String?): Boolean =
            model?.trim() in ANDROID_AUTO_MODELS
    }
}
