package com.astra.assistant.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.astra.assistant.domain.model.AssistantState
import com.astra.assistant.ui.theme.AstraAmber
import com.astra.assistant.ui.theme.AstraCoral
import com.astra.assistant.ui.theme.AstraCyan
import com.astra.assistant.ui.theme.AstraEmerald
import com.astra.assistant.ui.theme.AstraIndigo

@Composable
fun GlowingOrb(
    state: AssistantState,
    amplitude: Float,
    modifier: Modifier = Modifier,
    size: Dp = 210.dp,
    onClick: () -> Unit = {}
) {
    val targetCoreColor = when (state) {
        AssistantState.IDLE -> AstraIndigo
        AssistantState.CONNECTING -> AstraAmber
        AssistantState.LISTENING -> AstraCyan
        AssistantState.THINKING -> AstraIndigo
        AssistantState.SPEAKING -> AstraEmerald
        AssistantState.ERROR -> AstraCoral
    }

    val coreColor by animateColorAsState(
        targetValue = targetCoreColor,
        animationSpec = tween(450),
        label = "orbCoreColor"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "orbPulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val ringRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6000, easing = LinearEasing)
        ),
        label = "ringRotation"
    )

    val interactionSource = remember { MutableInteractionSource() }

    Canvas(
        modifier = modifier
            .size(size)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val baseRadius = this.size.minDimension * 0.28f
        val energyBoost = 1f + (amplitude.coerceIn(0f, 1f) * 0.35f)
        val dynamicRadius = baseRadius * pulse * energyBoost

        // Outer ambient glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    coreColor.copy(alpha = 0.40f),
                    coreColor.copy(alpha = 0.12f),
                    Color.Transparent
                ),
                center = center,
                radius = dynamicRadius * 2.1f
            ),
            radius = dynamicRadius * 2.1f,
            center = center
        )

        // Subtle orbital ring
        drawCircle(
            color = coreColor.copy(alpha = 0.38f),
            radius = baseRadius * 1.48f * (1f + amplitude * 0.12f),
            center = center,
            style = Stroke(width = 2.5f)
        )

        // Secondary arc sweep
        drawArc(
            color = coreColor.copy(alpha = 0.85f),
            startAngle = ringRotation,
            sweepAngle = 72f,
            useCenter = false,
            topLeft = Offset(
                center.x - baseRadius * 1.62f,
                center.y - baseRadius * 1.62f
            ),
            size = androidx.compose.ui.geometry.Size(
                baseRadius * 3.24f,
                baseRadius * 3.24f
            ),
            style = Stroke(width = 4f)
        )

        // Core sphere
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.9f),
                    coreColor,
                    coreColor.copy(alpha = 0.45f)
                ),
                center = Offset(center.x - dynamicRadius * 0.2f, center.y - dynamicRadius * 0.2f),
                radius = dynamicRadius * 1.15f
            ),
            radius = dynamicRadius,
            center = center
        )
    }
}
