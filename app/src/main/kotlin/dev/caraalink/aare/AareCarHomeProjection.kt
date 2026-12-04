package dev.caraalink.aare

import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import dev.caraalink.video.CarHomePresentation
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Hosts AA-Bridge's native car dashboard on a private virtual display, with
 * the AARE video encoder's input surface as its output.
 *
 * This adapter does not start an AAP session or own the encoder. Its caller
 * remains responsible for the encoder and AAP video-channel lifecycle.
 *
 * Construct and show on the main thread. Input and teardown methods may be
 * called from AARE's reader thread; they are marshalled to the main thread.
 */
class AareCarHomeProjection(
    private val context: Context,
    width: Int,
    height: Int,
    densityDpi: Int,
    encoderInputSurface: Surface,
    private val onOpenAa: () -> Unit,
    private val onLaunchApp: (String) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val released = AtomicBoolean(false)
    private val virtualDisplay: VirtualDisplay
    private var presentation: CarHomePresentation? = null

    init {
        checkMainThread()
        require(width > 0) { "Projection width must be positive" }
        require(height > 0) { "Projection height must be positive" }
        require(densityDpi > 0) { "Projection density must be positive" }

        val manager = context.getSystemService(DisplayManager::class.java)
        virtualDisplay = requireNotNull(
            manager.createVirtualDisplay(
                DISPLAY_NAME,
                width,
                height,
                densityDpi,
                encoderInputSurface,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
            )
        ) { "Android could not create the AA-Bridge projection display" }
    }

    /** Shows AA-Bridge's existing native dashboard on the virtual display. */
    fun show() {
        checkMainThread()
        check(!released.get()) { "Projection has already been released" }
        check(presentation == null) { "Projection is already showing" }

        val display = requireNotNull(virtualDisplay.display) {
            "Virtual display is no longer available"
        }
        val next = CarHomePresentation(context, display, onOpenAa, onLaunchApp)
        try {
            next.show()
            presentation = next
        } catch (error: Exception) {
            runCatching { next.dismiss() }
            throw error
        }
    }

    /** Redirects a restarted encoder to the existing virtual display. */
    fun setSurface(surface: Surface?) {
        main.post {
            if (!released.get()) virtualDisplay.surface = surface
        }
    }

    /** Shows or hides the dashboard while the head unit switches projection focus. */
    fun setVisible(visible: Boolean) {
        main.post {
            if (!released.get()) {
                presentation?.window?.decorView?.visibility =
                    if (visible) android.view.View.VISIBLE else android.view.View.INVISIBLE
            }
        }
    }

    /** Requests a fresh frame from the dashboard. */
    fun invalidate() {
        main.post { presentation?.window?.decorView?.invalidate() }
    }

    /** Copies the event because the AAP reader retains ownership of its input. */
    fun dispatchTouch(event: MotionEvent) {
        if (released.get()) return
        val copy = MotionEvent.obtain(event)
        main.post {
            try {
                if (!released.get()) presentation?.window?.decorView?.dispatchTouchEvent(copy)
            } finally {
                copy.recycle()
            }
        }
    }

    /** Copies and forwards a key event from AARE's reader thread. */
    fun dispatchKey(event: KeyEvent) {
        if (released.get()) return
        // KeyEvent exposes a public copy constructor (unlike MotionEvent.obtain).
        val copy = KeyEvent(event)
        main.post {
            if (!released.get()) presentation?.window?.decorView?.dispatchKeyEvent(copy)
        }
    }

    /** Dismisses the dashboard and releases the private display exactly once. */
    fun release() {
        if (!released.compareAndSet(false, true)) return
        main.post {
            presentation?.let { shown -> runCatching { shown.dismiss() } }
            presentation = null
            runCatching { virtualDisplay.setSurface(null) }
            virtualDisplay.release()
        }
    }

    private fun checkMainThread() {
        check(Looper.myLooper() == Looper.getMainLooper()) {
            "AareCarHomeProjection must be constructed and shown on the main thread"
        }
    }

    private companion object {
        const val DISPLAY_NAME = "AA-Bridge AARE projection"
    }
}
