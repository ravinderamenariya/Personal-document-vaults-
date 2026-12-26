package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.ui.theme.SyncTealLight
import com.example.ui.theme.VaultNavy
import com.example.ui.theme.VaultRoyal
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun PinLockScreen(
    title: String = "Career Vault Locked",
    subtitle: String = "Enter your 4-digit PIN to unlock your documents & private gallery",
    pinLength: Int = 4,
    isSetupMode: Boolean = false,
    onCancel: (() -> Unit)? = null,
    onVerifyPin: (String) -> Boolean,
    onPinConfirmed: ((String) -> Unit)? = null,
    onUnlocked: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var entered by remember { mutableStateOf("") }
    var firstSetupPin by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val shakeOffset = remember { Animatable(0f) }

    val displayTitle = when {
        isSetupMode && firstSetupPin == null -> "Create App PIN"
        isSetupMode && firstSetupPin != null -> "Confirm App PIN"
        else -> title
    }
    val displaySubtitle = when {
        isSetupMode && firstSetupPin == null -> "Choose a 4-digit PIN to protect your Career Vault & Gallery"
        isSetupMode && firstSetupPin != null -> "Re-enter the same 4-digit PIN"
        else -> subtitle
    }

    fun triggerError(message: String) {
        errorText = message
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            listOf(-18f, 18f, -14f, 14f, -8f, 8f, 0f).forEach { target ->
                shakeOffset.animateTo(target, spring(stiffness = Spring.StiffnessHigh))
            }
            entered = ""
        }
    }

    fun onDigit(digit: String) {
        if (entered.length >= pinLength) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        errorText = null
        entered += digit
        if (entered.length == pinLength) {
            if (isSetupMode) {
                if (firstSetupPin == null) {
                    firstSetupPin = entered
                    entered = ""
                } else if (firstSetupPin == entered) {
                    val chosen = entered
                    onPinConfirmed?.invoke(chosen)
                    onUnlocked()
                } else {
                    firstSetupPin = null
                    triggerError("PIN didn't match. Please try again.")
                }
            } else {
                if (onVerifyPin(entered)) {
                    onUnlocked()
                } else {
                    triggerError("Wrong PIN. Please try again.")
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(VaultNavy, Color(0xFF0A1430), Color(0xFF070D1F)))
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                color = VaultRoyal.copy(alpha = 0.28f),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.size(64.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = SyncTealLight,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            Text(
                text = displayTitle,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = displaySubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFB8C7E8),
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(28.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
            ) {
                repeat(pinLength) { index ->
                    val filled = index < entered.length
                    val dotColor by animateColorAsState(
                        targetValue = when {
                            errorText != null -> Color(0xFFF87171)
                            filled -> SyncTealLight
                            else -> Color.White.copy(alpha = 0.25f)
                        },
                        label = "pinDotColor",
                    )
                    val scale by animateFloatAsState(
                        targetValue = if (filled) 1.25f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "pinDotScale",
                    )
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            Text(
                text = errorText.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFFCA5A5),
                textAlign = TextAlign.Center,
                modifier = Modifier.height(20.dp),
            )

            Spacer(Modifier.height(16.dp))

            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("", "0", "DEL"),
            )

            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                rows.forEach { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        row.forEach { key ->
                            when (key) {
                                "" -> Spacer(Modifier.size(72.dp))
                                "DEL" -> PinKeyButton(
                                    onClick = {
                                        if (entered.isNotEmpty()) entered = entered.dropLast(1)
                                    },
                                    testTag = "pin_key_del",
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                        contentDescription = "Backspace",
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                else -> PinKeyButton(
                                    onClick = { onDigit(key) },
                                    testTag = "pin_key_$key",
                                ) {
                                    Text(
                                        text = key,
                                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (onCancel != null) {
                Spacer(Modifier.height(20.dp))
                TextButton(onClick = onCancel) {
                    Text("Cancel", color = Color(0xFF93C5FD))
                }
            }
        }
    }
}

@Composable
private fun PinKeyButton(
    onClick: () -> Unit,
    testTag: String,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "keyScale",
    )

    Box(
        modifier = Modifier
            .size(72.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(Color.White.copy(alpha = if (pressed) 0.22f else 0.10f))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
