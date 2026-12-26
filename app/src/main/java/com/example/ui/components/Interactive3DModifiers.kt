package com.example.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext

/**
 * Interactive 3D perspective tilt driven by gentle touch drags, returning smoothly via spring physics.
 */
fun Modifier.interactive3DTilt(
    maxTiltDegrees: Float = 8f,
    enableSheen: Boolean = true,
): Modifier = composed {
    var targetRotX by remember { mutableFloatStateOf(0f) }
    var targetRotY by remember { mutableFloatStateOf(0f) }

    val rotX by animateFloatAsState(
        targetValue = targetRotX,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "tiltRotX",
    )
    val rotY by animateFloatAsState(
        targetValue = targetRotY,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "tiltRotY",
    )
    val scale by animateFloatAsState(
        targetValue = if (targetRotX != 0f || targetRotY != 0f) 0.985f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "tiltScale",
    )

    this
        .pointerInput(maxTiltDegrees) {
            detectDragGestures(
                onDragEnd = {
                    targetRotX = 0f
                    targetRotY = 0f
                },
                onDragCancel = {
                    targetRotX = 0f
                    targetRotY = 0f
                },
                onDrag = { change, _ ->
                    val nx = ((change.position.x / size.width.coerceAtLeast(1)) - 0.5f) * 2f
                    val ny = ((change.position.y / size.height.coerceAtLeast(1)) - 0.5f) * 2f
                    targetRotY = (nx * maxTiltDegrees).coerceIn(-maxTiltDegrees, maxTiltDegrees)
                    targetRotX = (-ny * maxTiltDegrees).coerceIn(-maxTiltDegrees, maxTiltDegrees)
                },
            )
        }
        .graphicsLayer {
            rotationX = rotX
            rotationY = rotY
            scaleX = scale
            scaleY = scale
            cameraDistance = 14f * density
        }
        .drawWithContent {
            drawContent()
            if (enableSheen && (kotlin.math.abs(rotX) > 0.2f || kotlin.math.abs(rotY) > 0.2f)) {
                val sheenX = size.width * (0.5f + (rotY / (maxTiltDegrees * 2f)) * 0.6f)
                val sheenY = size.height * (0.5f - (rotX / (maxTiltDegrees * 2f)) * 0.6f)
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(sheenX, sheenY),
                        radius = size.maxDimension * 0.7f,
                    )
                )
            }
        }
}

/**
 * Subtle hardware-sensor parallax tilt for the hero Vault card (uses DisplayManager rotation safely).
 */
@Composable
fun rememberParallaxTilt(maxDegrees: Float = 5.5f): Pair<Float, Float> {
    val context = LocalContext.current
    var rawX by remember { mutableFloatStateOf(0f) }
    var rawY by remember { mutableFloatStateOf(0f) }

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val displayManager = context.getSystemService(DisplayManager::class.java)
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
                val (ax, ay) = when (rotation) {
                    Surface.ROTATION_90 -> event.values[1] to -event.values[0]
                    Surface.ROTATION_180 -> -event.values[0] to -event.values[1]
                    Surface.ROTATION_270 -> -event.values[1] to event.values[0]
                    else -> event.values[0] to event.values[1]
                }
                val targetY = ((ax / 9.8f) * maxDegrees).coerceIn(-maxDegrees, maxDegrees)
                val targetX = (((ay - 5f) / 9.8f) * maxDegrees).coerceIn(-maxDegrees, maxDegrees)
                rawX = rawX * 0.85f + targetX * 0.15f
                rawY = rawY * 0.85f + targetY * 0.15f
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        if (sensor != null && sensorManager != null) {
            sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose {
            sensorManager?.unregisterListener(listener)
        }
    }

    val smoothX by animateFloatAsState(
        targetValue = rawX,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "gyroRotX",
    )
    val smoothY by animateFloatAsState(
        targetValue = rawY,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "gyroRotY",
    )
    return smoothX to smoothY
}
