package dev.caraalink.aare

import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import dev.caraalink.video.CarHomePresentation
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Hosts AA-Bridge's native car dashboard on the same kind of private virtual
 * display used by AARE, with the encoder input surface as its output.
 *
 * This is deliberately an adapter only: it does not start an AAP session or
 * own the encoder. The caller remains responsible for the encoder and AAP
 * video channel lifecycle.
 *
 * All lifecycle and display operations must be called on the main thread.
 */
class AareCarHomeProjection(
    context: Context,
    width: Int,
    height: Int,
    densityDpi: Int,
    encoderInputSurface: Surface,
    private val onOpenAa: () -> Unit,
    private val onLaunchApp: (String) -> Unit,
) {
    private val mainLooper = Looper.getMainLooper()
    private val released = AtomicBoolean(false)
    private val displayManager = context.getSystemService(DisplayManager::class.java)
    private val virtualDisplay: VirtualDisplay
    private var presentation: CarHomePresentation? = null

    init {
        checkMainThread()
        require(width > 0) { "Projection width must be positive" }
        require(height > 0) { "Projection height must be positive" }
        require(densityDpi > 0) { "Projection density must be positive" }

        virtualDisplay = requireNotNull(
            displayManager.createVirtualDisplay(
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
        val next = CarHomePresentation(
            virtualDisplay.context ?: throw IllegalStateException("Virtual display context unavailable"),
            display,
            onOpenAa,
            onLaunchApp,
        )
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
        checkMainThread()
        if (!released.get()) virtualDisplay.surface = surface
    }

    /** Requests a fresh frame from the dashboard. */
    fun invalidate() {
        checkMainThread()
        presentation?.window?.decorView?.invalidate()
    }

    /**
     * Dispatches a copy because input reports may originate on AARE's reader
     * thread and the caller retains ownership of its MotionEvent.
     */
    fun dispatchTouch(event: MotionEvent): Boolean {
        checkMainThread()
        if (released.get()) return false
        return presentation?.window?.decorView?.dispatchTouchEvent(event) ?: false
    }

    /** Dispatches a key to the dashboard window. */
    fun dispatchKey(event: KeyEvent): Boolean {
        checkMainThread()
        if (released.get()) return false
        val decor: View = presentation?.window?.decorView ?: return false
        return decor.dispatchKeyEvent(event)
    }

    /** Dismisses the dashboard and releases the private display. */
    fun release() {
        checkMainThread()
        if (!released.compareAndSet(false, true)) return

        presentation?.let { shown ->
            runCatching { shown.dismiss() }
        }
        presentation = null
        runCatching { virtualDisplay.setSurface(null) }
        virtualDisplay.release()
    }

    private fun checkMainThread() {
        check(Looper.myLooper() == mainLooper) {
            "AareCarHomeProjection must be used from the main thread"
        }
    }

    private companion object {
        const val DISPLAY_NAME = "AA-Bridge AARE projection"
    }
}
