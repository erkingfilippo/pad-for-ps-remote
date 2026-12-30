package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.DualPadThemeAccess
import kotlin.math.roundToInt

/**
 * Progressive analog trigger (L2 / R2).
 * Supports quick tap (100% pull) as well as smooth vertical drag (0%..100%).
 */
@Composable
fun AnalogTriggerControl(
    label: String,
    value: Float,
    contentDescriptionText: String,
    testTagName: String,
    isLeft: Boolean,
    width: Dp = 88.dp,
    height: Dp = 48.dp,
    onValueChange: (Float, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = DualPadThemeAccess.palette
    val clamped = value.coerceIn(0f, 1f)
    val isActive = clamped > 0.04f

    val borderColor by animateColorAsState(
        targetValue = if (isActive) palette.lightbarCyan else palette.shellOutline,
        label = "triggerBorder",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isActive) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "triggerScale",
    )

    val shape = if (isLeft) {
        RoundedCornerShape(topStart = 20.dp, topEnd = 10.dp, bottomStart = 12.dp, bottomEnd = 10.dp)
    } else {
        RoundedCornerShape(topStart = 10.dp, topEnd = 20.dp, bottomStart = 10.dp, bottomEnd = 12.dp)
    }

    Box(
        modifier = modifier
            .scale(pressScale)
            .width(width)
            .height(height)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(palette.shellElevated, palette.shellWell),
                ),
            )
            .border(1.5.dp, borderColor, shape)
            .testTag(testTagName)
            .semantics {
                contentDescription = contentDescriptionText
                role = Role.Button
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var activePointerId: Long? = null
                    var startY = 0f
                    var dragged = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val changes = event.changes

                        if (activePointerId == null) {
                            val down = changes.firstOrNull { it.pressed && !it.previousPressed }
                            if (down != null) {
                                activePointerId = down.id.value
                                startY = down.position.y
                                dragged = false
                                down.consume()
                                // Immediate crisp press feedback; vertical drag modulates analog travel.
                                onValueChange(1f, true)
                            }
                        } else {
                            val tracked = changes.firstOrNull { it.id.value == activePointerId }
                            if (tracked == null || !tracked.pressed) {
                                tracked?.consume()
                                activePointerId = null
                                dragged = false
                                onValueChange(0f, true)
                            } else {
                                val deltaY = tracked.position.y - startY
                                if (!dragged && kotlin.math.abs(deltaY) > 6f) {
                                    dragged = true
                                }
                                if (dragged) {
                                    val travel = (deltaY / (size.height * 0.9f) + 0.55f).coerceIn(0.08f, 1f)
                                    onValueChange(travel, false)
                                }
                                tracked.consume()
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // Progressive analog fill gauge
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (clamped > 0.01f) {
                val fillHeight = size.height * clamped
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            palette.triggerStart.copy(alpha = 0.25f),
                            palette.triggerEnd.copy(alpha = 0.65f),
                        ),
                        startY = size.height - fillHeight,
                        endY = size.height,
                    ),
                    topLeft = Offset(0f, size.height - fillHeight),
                    size = Size(size.width, fillHeight),
                )
            }
            // Subtle bottom accent lip
            drawRoundRect(
                color = if (isActive) palette.lightbarCyan else palette.shellRimLight.copy(alpha = 0.35f),
                topLeft = Offset(10.dp.toPx(), size.height - 5.dp.toPx()),
                size = Size(size.width - 20.dp.toPx(), 2.5.dp.toPx()),
                cornerRadius = CornerRadius(4f, 4f),
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = if (isActive) palette.textPrimary else palette.textSecondary,
            )
            if (isActive) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${(clamped * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.lightbarCyan,
                )
            }
        }
    }
}

/**
 * Tactile matte shoulder bumper (L1 / R1) with immediate multi-touch press/release.
 */
@Composable
fun BumperButton(
    label: String,
    pressed: Boolean,
    contentDescriptionText: String,
    testTagName: String,
    isLeft: Boolean,
    width: Dp = 80.dp,
    height: Dp = 48.dp,
    onPressedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = DualPadThemeAccess.palette
    val borderColor by animateColorAsState(
        targetValue = if (pressed) palette.lightbarCyan else palette.shellOutline,
        label = "bumperBorder",
    )
    val bgTop by animateColorAsState(
        targetValue = if (pressed) palette.lightbarBlue.copy(alpha = 0.45f) else palette.shellElevated,
        label = "bumperBgTop",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "bumperScale",
    )

    val shape = if (isLeft) {
        RoundedCornerShape(topStart = 10.dp, topEnd = 18.dp, bottomStart = 10.dp, bottomEnd = 10.dp)
    } else {
        RoundedCornerShape(topStart = 18.dp, topEnd = 10.dp, bottomStart = 10.dp, bottomEnd = 10.dp)
    }

    Box(
        modifier = modifier
            .scale(pressScale)
            .width(width)
            .height(height)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(bgTop, palette.shellBase),
                ),
            )
            .border(1.5.dp, borderColor, shape)
            .testTag(testTagName)
            .semantics {
                contentDescription = contentDescriptionText
                role = Role.Button
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var activeIds = emptySet<Long>()
                    while (true) {
                        val event = awaitPointerEvent()
                        val nextIds = event.changes.filter { it.pressed }.map { it.id.value }.toSet()
                        event.changes.forEach { it.consume() }
                        val wasPressed = activeIds.isNotEmpty()
                        val nowPressed = nextIds.isNotEmpty()
                        if (wasPressed != nowPressed) {
                            onPressedChange(nowPressed)
                        }
                        activeIds = nextIds
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (pressed) {
                drawRoundRect(
                    color = palette.lightbarCyan.copy(alpha = 0.55f),
                    topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
                    size = Size(size.width - 6.dp.toPx(), size.height - 6.dp.toPx()),
                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = if (pressed) Color.White else palette.textSecondary,
        )
    }
}
