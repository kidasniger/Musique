package com.example.ui.glass

import android.app.Activity
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext

/**
 * Monitors FrameMetrics on the current Activity window (API 24+).
 * After a 2s startup grace period, evaluates 3s rolling windows; if >= 20% of frames
 * exceed 16.6ms (60fps budget) while Lite mode is off, triggers [onEnableLiteMode].
 */
@Composable
fun FrameMetricsLiteMonitor(
    liteModeAlreadyEnabled: Boolean,
    onEnableLiteMode: () -> Unit
) {
    val context = LocalContext.current
    DisposableEffect(context, liteModeAlreadyEnabled) {
        val activity = context as? Activity
        val window = activity?.window
        if (window == null || liteModeAlreadyEnabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            onDispose { }
        } else {
            val startUptimeMs = SystemClock.uptimeMillis()
            var windowStartMs = startUptimeMs + 2_000L
            var totalFrames = 0
            var slowFrames = 0
            var triggered = false
            val handler = Handler(Looper.getMainLooper())

            val listener = Window.OnFrameMetricsAvailableListener { _, frameMetrics, _ ->
                if (triggered) return@OnFrameMetricsAvailableListener
                val nowMs = SystemClock.uptimeMillis()
                if (nowMs - startUptimeMs < 2_000L) {
                    return@OnFrameMetricsAvailableListener
                }
                val totalNs = frameMetrics.getMetric(FrameMetrics.TOTAL_DURATION)
                totalFrames++
                if (totalNs > 16_666_667L) {
                    slowFrames++
                }
                if (nowMs - windowStartMs >= 3_000L) {
                    if (totalFrames >= 10 && slowFrames * 5 >= totalFrames) {
                        triggered = true
                        onEnableLiteMode()
                    }
                    windowStartMs = nowMs
                    totalFrames = 0
                    slowFrames = 0
                }
            }
            runCatching { window.addOnFrameMetricsAvailableListener(listener, handler) }
            onDispose {
                runCatching { window.removeOnFrameMetricsAvailableListener(listener) }
            }
        }
    }
}
