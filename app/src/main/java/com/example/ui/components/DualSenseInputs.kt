package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.hid.DPadDirection
import com.example.hid.GamepadButton
import com.example.hid.TouchPointNormalized
import com.example.ui.theme.DualPadThemeAccess
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Multi-touch 8-way DualSense D-Pad with thumb sliding and crisp illuminated direction arrows.
 */
@Composable
fun DualSenseDPad(
    direction: DPadDirection,
    contentDescriptionText: String,
    sizeDp: Dp = 148.dp,
    onDirectionChange: (DPadDirection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = DualPadThemeAccess.palette
    val upActive = direction in setOf(DPadDirection.UP, DPadDirection.UP_LEFT, DPadDirection.UP_RIGHT)
    val downActive = direction in setOf(DPadDirection.DOWN, DPadDirection.DOWN_LEFT, DPadDirection.DOWN_RIGHT)
    val leftActive = direction in setOf(DPadDirection.LEFT, DPadDirection.UP_LEFT, DPadDirection.DOWN_LEFT)
    val rightActive = direction in setOf(DPadDirection.RIGHT, DPadDirection.UP_RIGHT, DPadDirection.DOWN_RIGHT)

    Box(
        modifier = modifier
            .size(sizeDp)
            .testTag("dpad_cluster")
            .semantics { contentDescription = contentDescriptionText }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) {
                            onDirectionChange(DPadDirection.NEUTRAL)
                        } else {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val deadzone = size.width * 0.13f
                            var up = false
                            var down = false
                            var left = false
                            var right = false
                            for (change in pressed) {
                                val dx = change.position.x - cx
                                val dy = change.position.y - cy
                                val dist = hypot(dx, dy)
                                if (dist >= deadzone) {
                                    val angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble()))
                                    // 8-way angular sectors
                                    if (angleDeg in -157.5..-22.5) up = true
                                    if (angleDeg in 22.5..157.5) down = true
                                    if (angleDeg in -67.5..67.5) right = true
                                    if (angleDeg <= -112.5 || angleDeg >= 112.5) left = true
                                }
                                change.consume()
                            }
                            onDirectionChange(DPadDirection.fromAxes(up, down, left, right))
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val wellR = size.minDimension * 0.49f

            // Recessed circular housing well
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.shellWell, palette.shellBase.copy(alpha = 0.85f)),
                    center = Offset(cx, cy),
                    radius = wellR,
                ),
                radius = wellR,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = palette.shellOutline.copy(alpha = 0.7f),
                radius = wellR,
                center = Offset(cx, cy),
                style = Stroke(width = 1.5.dp.toPx()),
            )

            // Cross arm geometry (DualSense split-key visual with rounded inner tips)
            val armLength = size.minDimension * 0.34f
            val armThickness = size.minDimension * 0.22f
            val gap = size.minDimension * 0.09f

            drawDPadArm(
                cx = cx, cy = cy,
                angleRad = -PI / 2.0,
                armLength = armLength,
                armThickness = armThickness,
                innerGap = gap,
                active = upActive,
                baseColor = palette.shellElevated,
                highlightColor = palette.lightbarCyan,
                outlineColor = palette.shellRimLight,
            )
            drawDPadArm(
                cx = cx, cy = cy,
                angleRad = PI / 2.0,
                armLength = armLength,
                armThickness = armThickness,
                innerGap = gap,
                active = downActive,
                baseColor = palette.shellElevated,
                highlightColor = palette.lightbarCyan,
                outlineColor = palette.shellRimLight,
            )
            drawDPadArm(
                cx = cx, cy = cy,
                angleRad = PI,
                armLength = armLength,
                armThickness = armThickness,
                innerGap = gap,
                active = leftActive,
                baseColor = palette.shellElevated,
                highlightColor = palette.lightbarCyan,
                outlineColor = palette.shellRimLight,
            )
            drawDPadArm(
                cx = cx, cy = cy,
                angleRad = 0.0,
                armLength = armLength,
                armThickness = armThickness,
                innerGap = gap,
                active = rightActive,
                baseColor = palette.shellElevated,
                highlightColor = palette.lightbarCyan,
                outlineColor = palette.shellRimLight,
            )

            // Center subtle pivot dimple
            drawCircle(
                color = if (direction != DPadDirection.NEUTRAL) {
                    palette.lightbarCyan.copy(alpha = 0.45f)
                } else {
                    palette.shellOutline.copy(alpha = 0.6f)
                },
                radius = size.minDimension * 0.032f,
                center = Offset(cx, cy),
            )
        }
    }
}

private fun DrawScope.drawDPadArm(
    cx: Float,
    cy: Float,
    angleRad: Double,
    armLength: Float,
    armThickness: Float,
    innerGap: Float,
    active: Boolean,
    baseColor: Color,
    highlightColor: Color,
    outlineColor: Color,
) {
    val cosA = cos(angleRad).toFloat()
    val sinA = sin(angleRad).toFloat()
    val perpX = -sinA
    val perpY = cosA
    val halfW = armThickness / 2f

    // Sculpted chevron-pointed DualSense directional key
    val pTip = Offset(cx + cosA * innerGap, cy + sinA * innerGap)
    val pInnerLeft = Offset(cx + cosA * (innerGap + halfW * 0.9f) + perpX * halfW, cy + sinA * (innerGap + halfW * 0.9f) + perpY * halfW)
    val pOuterLeft = Offset(cx + cosA * (innerGap + armLength) + perpX * halfW, cy + sinA * (innerGap + armLength) + perpY * halfW)
    val pOuterRight = Offset(cx + cosA * (innerGap + armLength) - perpX * halfW, cy + sinA * (innerGap + armLength) - perpY * halfW)
    val pInnerRight = Offset(cx + cosA * (innerGap + halfW * 0.9f) - perpX * halfW, cy + sinA * (innerGap + halfW * 0.9f) - perpY * halfW)

    val keyPath = Path().apply {
        moveTo(pTip.x, pTip.y)
        lineTo(pInnerLeft.x, pInnerLeft.y)
        lineTo(pOuterLeft.x, pOuterLeft.y)
        lineTo(pOuterRight.x, pOuterRight.y)
        lineTo(pInnerRight.x, pInnerRight.y)
        close()
    }

    if (active) {
        drawPath(
            path = keyPath,
            color = highlightColor.copy(alpha = 0.25f),
            style = Stroke(width = 7.dp.toPx(), join = StrokeJoin.Round),
        )
    }

    drawPath(
        path = keyPath,
        color = if (active) highlightColor.copy(alpha = 0.30f) else baseColor,
    )
    drawPath(
        path = keyPath,
        color = if (active) highlightColor else outlineColor.copy(alpha = 0.55f),
        style = Stroke(width = if (active) 2.dp.toPx() else 1.2.dp.toPx(), join = StrokeJoin.Round),
    )

    // Illuminated directional triangle indicator
    val triCenterDist = innerGap + armLength * 0.62f
    val triSize = armThickness * 0.24f
    val tc = Offset(cx + cosA * triCenterDist, cy + sinA * triCenterDist)
    val triPath = Path().apply {
        moveTo(tc.x + cosA * triSize, tc.y + sinA * triSize)
        lineTo(tc.x - cosA * triSize * 0.6f + perpX * triSize * 0.9f, tc.y - sinA * triSize * 0.6f + perpY * triSize * 0.9f)
        lineTo(tc.x - cosA * triSize * 0.6f - perpX * triSize * 0.9f, tc.y - sinA * triSize * 0.6f - perpY * triSize * 0.9f)
        close()
    }
    drawPath(
        path = triPath,
        color = if (active) Color.White else outlineColor.copy(alpha = 0.85f),
    )
}

/**
 * Draggable concave DualSense Analog Stick with independent pointer-ID tracking (multi-touch safe)
 * and smooth spring-back to neutral.
 */
@Composable
fun AnalogStickControl(
    axisLabel: String,
    x: Float,
    y: Float,
    pressedL3R3: Boolean,
    contentDescriptionText: String,
    testTagName: String,
    sizeDp: Dp = 132.dp,
    onMove: (Float, Float, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = DualPadThemeAccess.palette
    val animatedX by animateFloatAsState(
        targetValue = x,
        animationSpec = spring(stiffness = Spring.StiffnessHigh, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "stickX",
    )
    val animatedY by animateFloatAsState(
        targetValue = y,
        animationSpec = spring(stiffness = Spring.StiffnessHigh, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "stickY",
    )

    val magnitude = hypot(animatedX, animatedY).coerceIn(0f, 1f)
    val isMoving = magnitude > 0.05f

    Box(
        modifier = modifier
            .size(sizeDp)
            .testTag(testTagName)
            .semantics { contentDescription = contentDescriptionText }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var trackedPointerId: Long? = null
                    while (true) {
                        val event = awaitPointerEvent()
                        val changes = event.changes

                        if (trackedPointerId == null) {
                            val down = changes.firstOrNull { it.pressed && !it.previousPressed }
                            if (down != null) {
                                trackedPointerId = down.id.value
                                val maxRadius = size.width * 0.34f
                                val dx = down.position.x - size.width / 2f
                                val dy = down.position.y - size.height / 2f
                                val dist = hypot(dx, dy)
                                val clampedScale = if (dist > maxRadius && dist > 0f) maxRadius / dist else 1f
                                val nx = ((dx * clampedScale) / maxRadius).coerceIn(-1f, 1f)
                                val ny = ((dy * clampedScale) / maxRadius).coerceIn(-1f, 1f)
                                down.consume()
                                onMove(nx, ny, true)
                            }
                        } else {
                            val active = changes.firstOrNull { it.id.value == trackedPointerId }
                            if (active == null || !active.pressed) {
                                active?.consume()
                                trackedPointerId = null
                                onMove(0f, 0f, true)
                            } else {
                                val maxRadius = size.width * 0.34f
                                val dx = active.position.x - size.width / 2f
                                val dy = active.position.y - size.height / 2f
                                val dist = hypot(dx, dy)
                                val clampedScale = if (dist > maxRadius && dist > 0f) maxRadius / dist else 1f
                                val nx = ((dx * clampedScale) / maxRadius).coerceIn(-1f, 1f)
                                val ny = ((dy * clampedScale) / maxRadius).coerceIn(-1f, 1f)
                                active.consume()
                                onMove(nx, ny, false)
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val outerR = size.minDimension * 0.48f
            val travelR = size.minDimension * 0.30f
            val capR = size.minDimension * 0.25f

            // Outer recessed analog gate well
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.shellWell, palette.voidBg.copy(alpha = 0.9f)),
                    center = Offset(cx, cy),
                    radius = outerR,
                ),
                radius = outerR,
                center = Offset(cx, cy),
            )
            // Gate rim ring
            drawCircle(
                color = if (pressedL3R3) {
                    palette.lightbarCyan
                } else if (isMoving) {
                    palette.lightbarCyan.copy(alpha = 0.65f)
                } else {
                    palette.shellOutline
                },
                radius = outerR,
                center = Offset(cx, cy),
                style = Stroke(width = if (isMoving || pressedL3R3) 2.dp.toPx() else 1.5.dp.toPx()),
            )

            // Crosshair micro guides
            drawLine(
                color = palette.shellOutline.copy(alpha = 0.45f),
                start = Offset(cx - outerR * 0.72f, cy),
                end = Offset(cx + outerR * 0.72f, cy),
                strokeWidth = 1.dp.toPx(),
            )
            drawLine(
                color = palette.shellOutline.copy(alpha = 0.45f),
                start = Offset(cx, cy - outerR * 0.72f),
                end = Offset(cx, cy + outerR * 0.72f),
                strokeWidth = 1.dp.toPx(),
            )

            // Active vector glow arc around rim
            if (isMoving) {
                val angleDeg = Math.toDegrees(atan2(animatedY.toDouble(), animatedX.toDouble())).toFloat()
                drawArc(
                    color = palette.lightbarCyan,
                    startAngle = angleDeg - 28f,
                    sweepAngle = 56f,
                    useCenter = false,
                    topLeft = Offset(cx - outerR, cy - outerR),
                    size = Size(outerR * 2f, outerR * 2f),
                    style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            // Draggable thumbstick cap center
            val capCx = cx + animatedX * travelR
            val capCy = cy + animatedY * travelR

            // Drop shadow offset
            drawCircle(
                color = Color.Black.copy(alpha = 0.55f),
                radius = capR * 1.06f,
                center = Offset(capCx, capCy + 3.dp.toPx()),
            )

            // Outer knurled rim
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.shellHighlight, palette.stickCapBase),
                    center = Offset(capCx - capR * 0.25f, capCy - capR * 0.25f),
                    radius = capR * 1.2f,
                ),
                radius = capR,
                center = Offset(capCx, capCy),
            )
            drawCircle(
                color = if (pressedL3R3 || isMoving) palette.lightbarCyan.copy(alpha = 0.85f) else palette.shellRimLight,
                radius = capR,
                center = Offset(capCx, capCy),
                style = Stroke(width = 1.8.dp.toPx()),
            )

            // Inner concave rubberized dish
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.shellWell, palette.stickCapTop),
                    center = Offset(capCx + capR * 0.15f, capCy + capR * 0.15f),
                    radius = capR * 0.8f,
                ),
                radius = capR * 0.72f,
                center = Offset(capCx, capCy),
            )
            drawCircle(
                color = palette.shellOutline.copy(alpha = 0.65f),
                radius = capR * 0.72f,
                center = Offset(capCx, capCy),
                style = Stroke(width = 1.dp.toPx()),
            )
        }

        Text(
            text = axisLabel,
            style = MaterialTheme.typography.labelSmall,
            color = if (isMoving || pressedL3R3) palette.lightbarCyan else palette.textMuted.copy(alpha = 0.6f),
            modifier = Modifier
                .align(Alignment.BottomCenter),
        )
    }
}

/**
 * PlayStation DualSense diamond face buttons (Triangle, Circle, Cross, Square)
 * with unified multi-touch cluster tracking so rolling or pressing multiple buttons at once feels effortless.
 */
@Composable
fun FaceButtonsCluster(
    pressedButtons: Set<GamepadButton>,
    contentDescriptionText: String,
    sizeDp: Dp = 152.dp,
    onFaceButtonsChange: (Set<GamepadButton>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = DualPadThemeAccess.palette
    val triPressed = pressedButtons.contains(GamepadButton.TRIANGLE)
    val cirPressed = pressedButtons.contains(GamepadButton.CIRCLE)
    val croPressed = pressedButtons.contains(GamepadButton.CROSS)
    val squPressed = pressedButtons.contains(GamepadButton.SQUARE)

    Box(
        modifier = modifier
            .size(sizeDp)
            .testTag("face_buttons_cluster")
            .semantics { contentDescription = contentDescriptionText }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val cx = w / 2f
                        val cy = h / 2f
                        val offset = w * 0.31f
                        val hitRadius = w * 0.23f

                        val centers = listOf(
                            GamepadButton.TRIANGLE to Offset(cx, cy - offset),
                            GamepadButton.CIRCLE to Offset(cx + offset, cy),
                            GamepadButton.CROSS to Offset(cx, cy + offset),
                            GamepadButton.SQUARE to Offset(cx - offset, cy),
                        )

                        val active = mutableSetOf<GamepadButton>()
                        for (change in event.changes) {
                            if (change.pressed) {
                                // Check all buttons within hit radius (supports pressing adjacent pair with fat thumb!)
                                var matched = false
                                for ((btn, pos) in centers) {
                                    if (hypot(change.position.x - pos.x, change.position.y - pos.y) <= hitRadius) {
                                        active.add(btn)
                                        matched = true
                                    }
                                }
                                if (!matched) {
                                    val nearest = centers.minByOrNull { (_, pos) ->
                                        hypot(change.position.x - pos.x, change.position.y - pos.y)
                                    }
                                    if (nearest != null &&
                                        hypot(change.position.x - nearest.second.x, change.position.y - nearest.second.y) <= w * 0.36f
                                    ) {
                                        active.add(nearest.first)
                                    }
                                }
                                change.consume()
                            }
                        }
                        onFaceButtonsChange(active)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val offset = size.minDimension * 0.31f
            val btnR = size.minDimension * 0.175f

            // Subtle diamond backing ring
            drawCircle(
                color = palette.shellWell.copy(alpha = 0.65f),
                radius = size.minDimension * 0.49f,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = palette.shellOutline.copy(alpha = 0.45f),
                radius = size.minDimension * 0.49f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx()),
            )

            drawFaceButton(
                center = Offset(cx, cy - offset),
                radius = btnR,
                pressed = triPressed,
                accentColor = palette.symbolTriangle,
                baseColor = palette.shellElevated,
                outlineColor = palette.shellRimLight,
                drawGlyph = { c, r, strokeColor ->
                    val gr = r * 0.46f
                    val path = Path().apply {
                        moveTo(c.x, c.y - gr)
                        lineTo(c.x + gr * 0.96f, c.y + gr * 0.72f)
                        lineTo(c.x - gr * 0.96f, c.y + gr * 0.72f)
                        close()
                    }
                    drawPath(path, strokeColor, style = Stroke(width = 2.6.dp.toPx(), join = StrokeJoin.Round))
                },
            )

            drawFaceButton(
                center = Offset(cx + offset, cy),
                radius = btnR,
                pressed = cirPressed,
                accentColor = palette.symbolCircle,
                baseColor = palette.shellElevated,
                outlineColor = palette.shellRimLight,
                drawGlyph = { c, r, strokeColor ->
                    drawCircle(
                        color = strokeColor,
                        radius = r * 0.42f,
                        center = c,
                        style = Stroke(width = 2.6.dp.toPx()),
                    )
                },
            )

            drawFaceButton(
                center = Offset(cx, cy + offset),
                radius = btnR,
                pressed = croPressed,
                accentColor = palette.symbolCross,
                baseColor = palette.shellElevated,
                outlineColor = palette.shellRimLight,
                drawGlyph = { c, r, strokeColor ->
                    val gr = r * 0.38f
                    drawLine(
                        color = strokeColor,
                        start = Offset(c.x - gr, c.y - gr),
                        end = Offset(c.x + gr, c.y + gr),
                        strokeWidth = 2.8.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = strokeColor,
                        start = Offset(c.x + gr, c.y - gr),
                        end = Offset(c.x - gr, c.y + gr),
                        strokeWidth = 2.8.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                },
            )

            drawFaceButton(
                center = Offset(cx - offset, cy),
                radius = btnR,
                pressed = squPressed,
                accentColor = palette.symbolSquare,
                baseColor = palette.shellElevated,
                outlineColor = palette.shellRimLight,
                drawGlyph = { c, r, strokeColor ->
                    val gs = r * 0.72f
                    drawRoundRect(
                        color = strokeColor,
                        topLeft = Offset(c.x - gs / 2f, c.y - gs / 2f),
                        size = Size(gs, gs),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                        style = Stroke(width = 2.6.dp.toPx()),
                    )
                },
            )
        }
    }
}

private fun DrawScope.drawFaceButton(
    center: Offset,
    radius: Float,
    pressed: Boolean,
    accentColor: Color,
    baseColor: Color,
    outlineColor: Color,
    drawGlyph: DrawScope.(Offset, Float, Color) -> Unit,
) {
    val drawR = if (pressed) radius * 0.93f else radius

    if (pressed) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentColor.copy(alpha = 0.55f), Color.Transparent),
                center = center,
                radius = radius * 1.48f,
            ),
            radius = radius * 1.48f,
            center = center,
        )
    }

    drawCircle(
        brush = Brush.verticalGradient(
            colors = if (pressed) {
                listOf(accentColor.copy(alpha = 0.36f), baseColor)
            } else {
                listOf(baseColor.copy(alpha = 0.95f), Color(0xFF0C1017))
            },
            startY = center.y - drawR,
            endY = center.y + drawR,
        ),
        radius = drawR,
        center = center,
    )

    drawCircle(
        color = if (pressed) accentColor else outlineColor.copy(alpha = 0.65f),
        radius = drawR,
        center = center,
        style = Stroke(width = if (pressed) 2.2.dp.toPx() else 1.3.dp.toPx()),
    )

    drawGlyph(center, drawR, if (pressed) Color.White else accentColor.copy(alpha = 0.92f))
}

/**
 * DualSense central multi-touch touchpad flanked by animated DualSense LED lightbars.
 */
@Composable
fun CentralTouchpad(
    touches: List<TouchPointNormalized>,
    lightbarColor: Color,
    touchpadLabel: String,
    contentDescriptionText: String,
    widthDp: Dp = 216.dp,
    heightDp: Dp = 104.dp,
    onTouchesChange: (List<TouchPointNormalized>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = DualPadThemeAccess.palette
    val animatedLightbar by animateColorAsState(
        targetValue = lightbarColor,
        label = "touchpadLightbar",
    )
    val isTouched = touches.isNotEmpty()
    val shape = RoundedCornerShape(
        topStart = 12.dp,
        topEnd = 12.dp,
        bottomStart = 20.dp,
        bottomEnd = 20.dp,
    )

    Box(
        modifier = modifier
            .width(widthDp)
            .height(heightDp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF1A2230), Color(0xFF0F141D)),
                ),
            )
            .border(
                width = if (isTouched) 1.8.dp else 1.2.dp,
                color = if (isTouched) animatedLightbar else palette.shellOutline,
                shape = shape,
            )
            .testTag("central_touchpad")
            .semantics { contentDescription = contentDescriptionText }
            .pointerInput(Unit) {
                awaitEachGesture {
                    while (true) {
                        val event = awaitPointerEvent()
                        val normalized = event.changes
                            .filter { it.pressed }
                            .map { change ->
                                change.consume()
                                TouchPointNormalized(
                                    id = change.id.value,
                                    x = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f),
                                    y = (change.position.y / size.height.toFloat()).coerceIn(0f, 1f),
                                )
                            }
                        onTouchesChange(normalized)
                        if (normalized.isEmpty()) break
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Subtle micro-dot capacitive texture (DualSense signature detail)
            val cols = 14
            val rows = 6
            val stepX = size.width / (cols + 1)
            val stepY = size.height / (rows + 1)
            for (r in 1..rows) {
                for (c in 1..cols) {
                    drawCircle(
                        color = palette.shellRimLight.copy(alpha = 0.22f),
                        radius = 1.dp.toPx(),
                        center = Offset(stepX * c, stepY * r),
                    )
                }
            }

            // Left & Right DualSense glowing lightbar strips
            val barWidth = 3.5.dp.toPx()
            val barInsetY = 12.dp.toPx()
            val barAlpha = if (isTouched) 1f else 0.78f

            // Glow halo
            drawLine(
                color = animatedLightbar.copy(alpha = if (isTouched) 0.40f else 0.22f),
                start = Offset(barWidth * 1.1f, barInsetY),
                end = Offset(barWidth * 1.1f, size.height - barInsetY - 4.dp.toPx()),
                strokeWidth = 10.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = animatedLightbar.copy(alpha = if (isTouched) 0.40f else 0.22f),
                start = Offset(size.width - barWidth * 1.1f, barInsetY),
                end = Offset(size.width - barWidth * 1.1f, size.height - barInsetY - 4.dp.toPx()),
                strokeWidth = 10.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // Crisp LED core
            drawLine(
                color = animatedLightbar.copy(alpha = barAlpha),
                start = Offset(barWidth * 1.1f, barInsetY),
                end = Offset(barWidth * 1.1f, size.height - barInsetY - 4.dp.toPx()),
                strokeWidth = barWidth,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = animatedLightbar.copy(alpha = barAlpha),
                start = Offset(size.width - barWidth * 1.1f, barInsetY),
                end = Offset(size.width - barWidth * 1.1f, size.height - barInsetY - 4.dp.toPx()),
                strokeWidth = barWidth,
                cap = StrokeCap.Round,
            )

            // Multi-touch finger ripples & coordinates
            for (pt in touches) {
                val px = pt.x * size.width
                val py = pt.y * size.height
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(animatedLightbar.copy(alpha = 0.6f), Color.Transparent),
                        center = Offset(px, py),
                        radius = 28.dp.toPx(),
                    ),
                    radius = 28.dp.toPx(),
                    center = Offset(px, py),
                )
                drawCircle(
                    color = Color.White,
                    radius = 6.dp.toPx(),
                    center = Offset(px, py),
                )
                drawCircle(
                    color = animatedLightbar,
                    radius = 12.dp.toPx(),
                    center = Offset(px, py),
                    style = Stroke(width = 1.6.dp.toPx()),
                )
            }
        }

        if (!isTouched) {
            Text(
                text = touchpadLabel,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted.copy(alpha = 0.55f),
            )
        }
    }
}
