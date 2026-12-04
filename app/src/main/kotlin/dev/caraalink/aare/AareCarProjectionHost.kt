package dev.caraalink.aare

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import aap_protobuf.service.media.sink.message.VideoConfigurationOuterClass.VideoConfiguration
import aap_protobuf.service.media.shared.message.UiConfigOuterClass.UiConfig

/**
 * Connects the AAP video encoder to AA-Bridge's existing car-home presentation.
 * All Presentation and VirtualDisplay operations are serialized on Android's main thread.
 */
class AareCarProjectionHost(
    context: Context,
    private val onOpenAa: () -> Unit,
    private val onLaunchApp: (String) -> Unit,
) : AareVideoChannelBridge.ProjectionHost {
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var projection: AareCarHomeProjection? = null

    @Volatile
    private var projectionDimensions: Pair<Int, Int> = 0 to 0

    @Volatile
    private var released = false

    fun currentProjection(): AareCarHomeProjection? = projection

    fun projectionSize(): Pair<Int, Int> = projectionDimensions

    override fun show(
        config: VideoConfiguration,
        format: AareVideoChannelBridge.VideoFormat,
        surface: android.view.Surface,
    ) {
        main.post {
            if (released) return@post
            runCatching {
                projection?.release()
                AareCarHomeProjection(
                    context = appContext,
                    width = format.width,
                    height = format.height,
                    densityDpi = format.densityDpi,
                    encoderInputSurface = surface,
                    onOpenAa = onOpenAa,
                    onLaunchApp = onLaunchApp,
                ).also {
                    projection = it
                    projectionDimensions = format.width to format.height
                    it.show()
                }
            }.onFailure {
                Log.e(TAG, "cannot show AA-Bridge dashboard on AAP display", it)
            }
        }
    }

    override fun applyUiConfig(config: UiConfig, applied: () -> Unit) {
        // AA-Bridge owns the dashboard's layout. AAP UI-config updates are acknowledged
        // only after they reach the main thread, so the session never blocks on a UI callback.
        main.post {
            if (!released) projection?.invalidate()
            applied()
        }
    }

    override fun setVisible(visible: Boolean) {
        if (released) return
        projection?.setVisible(visible)
    }

    override fun invalidate() {
        if (released) return
        projection?.invalidate()
    }

    override fun release() {
        if (released) return
        released = true
        main.post {
            projection?.release()
            projection = null
            projectionDimensions = 0 to 0
        }
    }

    private companion object {
        const val TAG = "AareCarProjectionHost"
    }
}
