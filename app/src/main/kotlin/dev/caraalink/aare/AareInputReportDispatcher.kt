package dev.caraalink.aare

import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import aap_protobuf.service.inputsource.InputSourceServiceOuterClass.InputSourceService.TouchPad
import aap_protobuf.service.inputsource.message.InputReportOuterClass.InputReport
import aap_protobuf.service.inputsource.message.PointerActionOuterClass.PointerAction

/**
 * Converts AAP input reports into Android events for the private car-home display.
 * AAP touch coordinates are scaled from the selected main touchscreen's advertised size.
 */
class AareInputReportDispatcher(
    private val projection: () -> AareCarHomeProjection?,
    private val projectionSize: () -> Pair<Int, Int>,
) : AareInputChannelBridge.Listener {
    @Volatile private var touchWidth = 0
    @Volatile private var touchHeight = 0
    @Volatile private var downTime = 0L

    override fun onTouchScreenSize(width: Int, height: Int) {
        touchWidth = width.coerceAtLeast(0)
        touchHeight = height.coerceAtLeast(0)
    }

    override fun onInput(report: InputReport) {
        when {
            report.hasTouchEvent() -> dispatchTouch(report.touchEvent)
            report.hasKeyEvent() -> dispatchKeys(report)
        }
    }

    override fun onTouchPadUpdate(pad: TouchPad) = Unit

    private fun dispatchTouch(touch: aap_protobuf.service.inputsource.message.TouchEventOuterClass.TouchEvent) {
        val target = projection() ?: return
        if (touch.pointerDataCount == 0 || !touch.hasAction()) return

        val actionMasked = when (touch.action) {
            PointerAction.ACTION_DOWN -> MotionEvent.ACTION_DOWN
            PointerAction.ACTION_UP -> MotionEvent.ACTION_UP
            PointerAction.ACTION_MOVED -> MotionEvent.ACTION_MOVE
            PointerAction.ACTION_POINTER_DOWN -> MotionEvent.ACTION_POINTER_DOWN
            PointerAction.ACTION_POINTER_UP -> MotionEvent.ACTION_POINTER_UP
            else -> return
        }
        val count = touch.pointerDataCount
        val (targetWidth, targetHeight) = projectionSize()
        val sourceWidth = touchWidth.takeIf { it > 0 } ?: targetWidth
        val sourceHeight = touchHeight.takeIf { it > 0 } ?: targetHeight
        if (targetWidth <= 0 || targetHeight <= 0 || sourceWidth <= 0 || sourceHeight <= 0) return

        val properties = Array(count) { index ->
            MotionEvent.PointerProperties().apply {
                id = touch.getPointerData(index).pointerId.coerceIn(0, 31)
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
        }
        val coords = Array(count) { index ->
            val point = touch.getPointerData(index)
            MotionEvent.PointerCoords().apply {
                x = (point.x.toFloat() * targetWidth / sourceWidth).coerceIn(0f, (targetWidth - 1).toFloat())
                y = (point.y.toFloat() * targetHeight / sourceHeight).coerceIn(0f, (targetHeight - 1).toFloat())
                pressure = 1f
                size = 1f
            }
        }

        val now = SystemClock.uptimeMillis()
        if (actionMasked == MotionEvent.ACTION_DOWN) downTime = now
        if (downTime == 0L) downTime = now
        val action = when (actionMasked) {
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP ->
                actionMasked or (touch.actionIndex.coerceIn(0, count - 1) shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
            else -> actionMasked
        }
        val event = MotionEvent.obtain(
            downTime, now, action, count, properties, coords,
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0,
        )
        try {
            target.dispatchTouch(event)
        } finally {
            event.recycle()
        }
        if (actionMasked == MotionEvent.ACTION_UP) downTime = 0L
    }

    private fun dispatchKeys(report: InputReport) {
        val target = projection() ?: return
        val now = SystemClock.uptimeMillis()
        report.keyEvent.keysList.forEach { key ->
            val action = if (key.down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP
            val flags = if (key.longpress) KeyEvent.FLAG_LONG_PRESS else 0
            val event = KeyEvent(
                now, now, action, key.keycode, 0, key.metastate, 0, 0, flags,
                InputDevice.SOURCE_KEYBOARD,
            )
            target.dispatchKey(event)
        }
    }
}
