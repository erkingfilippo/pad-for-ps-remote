package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.hid.ConnectionTransport
import com.example.hid.GamepadButton
import com.example.hid.HidStatus
import com.example.hid.UsbStatus
import com.example.ui.components.AnalogStickControl
import com.example.ui.components.AnalogTriggerControl
import com.example.ui.components.BumperButton
import com.example.ui.components.CentralTouchpad
import com.example.ui.components.DualSenseDPad
import com.example.ui.components.FaceButtonsCluster
import com.example.ui.components.PairingOverlay
import com.example.ui.components.TopStatusBar
import com.example.ui.theme.DualPadThemeAccess
import kotlin.math.min

@Composable
fun DualSenseScreen(
    uiState: GamepadUiState,
    viewModel: GamepadViewModel,
    onRequestPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onMakeDiscoverable: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = DualPadThemeAccess.palette
    val gamepad = uiState.gamepad
    val bt = uiState.bluetooth
    val usb = uiState.usb

    val lightbarColor by animateColorAsState(
        targetValue = if (uiState.activeTransport == ConnectionTransport.USB) {
            when (usb.status) {
                is UsbStatus.Connected -> palette.lightbarConnected
                UsbStatus.Listening -> if (usb.isCableConnected) palette.lightbarCyan else palette.statusConnecting
                UsbStatus.Stopped -> palette.textMuted.copy(alpha = 0.7f)
                is UsbStatus.Error -> palette.statusError.copy(alpha = 0.8f)
            }
        } else {
            when (bt.status) {
                is HidStatus.Connected -> palette.lightbarConnected
                is HidStatus.Connecting, is HidStatus.Disconnecting -> palette.statusConnecting
                HidStatus.BluetoothOff, HidStatus.MissingPermission, HidStatus.Unsupported, is HidStatus.Error ->
                    palette.statusError.copy(alpha = 0.8f)
                else -> palette.lightbarCyan
            }
        },
        label = "chassisLightbar",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.voidBg),
    ) {
        // Architectural DualSense background shell & ambient lighting
        DualSenseBackdrop(lightbarColor = lightbarColor)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout),
        ) {
            TopStatusBar(
                btStatus = bt.status,
                usbSnapshot = usb,
                activeTransport = uiState.activeTransport,
                hapticsEnabled = uiState.hapticsEnabled,
                isFullscreen = uiState.isFullscreen,
                discoverableSecondsLeft = uiState.discoverableSecondsLeft,
                onSelectTransport = viewModel::selectTransport,
                onPairClick = { viewModel.setPairingSheetOpen(true) },
                onToggleHaptics = viewModel::toggleHaptics,
                onToggleFullscreen = viewModel::toggleFullscreen,
            )

            // Adaptive Controller Deck sized dynamically from actual container bounds
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                val deckW = maxWidth
                val deckH = maxHeight

                // Compute ergonomic control diameters scaled to both width and height
                val clusterSize: Dp = (min(deckH.value * 0.48f, deckW.value * 0.21f))
                    .coerceIn(106f, 178f).dp
                val stickSize: Dp = (min(deckH.value * 0.42f, deckW.value * 0.18f))
                    .coerceIn(96f, 152f).dp
                val triggerWidth: Dp = (deckW.value * 0.12f).coerceIn(72f, 118f).dp
                val bumperWidth: Dp = (deckW.value * 0.105f).coerceIn(66f, 108f).dp
                val touchpadW: Dp = (deckW.value * 0.28f).coerceIn(156f, 268f).dp
                val touchpadH: Dp = (deckH.value * 0.34f).coerceIn(78f, 128f).dp

                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Top Shoulder Row: L2/L1  —  Create · Touchpad · Options  —  R1/R2
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        // Left Shoulders
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AnalogTriggerControl(
                                label = stringResource(R.string.label_l2),
                                value = gamepad.l2Analog,
                                contentDescriptionText = stringResource(R.string.cd_btn_l2),
                                testTagName = "trigger_l2",
                                isLeft = true,
                                width = triggerWidth,
                                height = 48.dp,
                                onValueChange = viewModel::setL2Analog,
                            )
                            BumperButton(
                                label = stringResource(R.string.label_l1),
                                pressed = gamepad.isPressed(GamepadButton.L1),
                                contentDescriptionText = stringResource(R.string.cd_btn_l1),
                                testTagName = "bumper_l1",
                                isLeft = true,
                                width = bumperWidth,
                                height = 48.dp,
                                onPressedChange = { viewModel.setButtonPressed(GamepadButton.L1, it) },
                            )
                        }

                        // Center: Create + Touchpad + Options
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MetaIconButton(
                                pressed = gamepad.isPressed(GamepadButton.CREATE),
                                contentDescriptionText = stringResource(R.string.cd_btn_create),
                                testTagName = "btn_create",
                                onPressedChange = { viewModel.setButtonPressed(GamepadButton.CREATE, it) },
                            ) { tint ->
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(16.dp),
                                )
                            }

                            CentralTouchpad(
                                touches = gamepad.touchpadTouches,
                                lightbarColor = lightbarColor,
                                touchpadLabel = stringResource(R.string.label_touchpad),
                                contentDescriptionText = stringResource(R.string.cd_touchpad),
                                widthDp = touchpadW,
                                heightDp = touchpadH,
                                onTouchesChange = viewModel::updateTouchpad,
                            )

                            MetaIconButton(
                                pressed = gamepad.isPressed(GamepadButton.OPTIONS),
                                contentDescriptionText = stringResource(R.string.cd_btn_options),
                                testTagName = "btn_options",
                                onPressedChange = { viewModel.setButtonPressed(GamepadButton.OPTIONS, it) },
                            ) { tint ->
                                Icon(
                                    imageVector = Icons.Filled.Menu,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }

                        // Right Shoulders
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BumperButton(
                                label = stringResource(R.string.label_r1),
                                pressed = gamepad.isPressed(GamepadButton.R1),
                                contentDescriptionText = stringResource(R.string.cd_btn_r1),
                                testTagName = "bumper_r1",
                                isLeft = false,
                                width = bumperWidth,
                                height = 48.dp,
                                onPressedChange = { viewModel.setButtonPressed(GamepadButton.R1, it) },
                            )
                            AnalogTriggerControl(
                                label = stringResource(R.string.label_r2),
                                value = gamepad.r2Analog,
                                contentDescriptionText = stringResource(R.string.cd_btn_r2),
                                testTagName = "trigger_r2",
                                isLeft = false,
                                width = triggerWidth,
                                height = 48.dp,
                                onValueChange = viewModel::setR2Analog,
                            )
                        }
                    }

                    // Lower Main Control Deck: D-Pad  |  L-Stick  ·  PS/Mute  ·  R-Stick  |  Face Buttons
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(top = 2.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Left Side: D-Pad outer left + Left Analog Stick slightly lower-inner
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(1.25f),
                        ) {
                            DualSenseDPad(
                                direction = gamepad.dPad,
                                contentDescriptionText = stringResource(R.string.cd_dpad_up),
                                sizeDp = clusterSize,
                                onDirectionChange = viewModel::setDPad,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(start = 6.dp, top = 4.dp),
                            )

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 6.dp),
                            ) {
                                AnalogStickControl(
                                    axisLabel = stringResource(R.string.label_axis_l),
                                    x = gamepad.leftStickX,
                                    y = gamepad.leftStickY,
                                    pressedL3R3 = gamepad.isPressed(GamepadButton.L3),
                                    contentDescriptionText = stringResource(R.string.cd_left_stick),
                                    testTagName = "left_analog_stick",
                                    sizeDp = stickSize,
                                    onMove = viewModel::setLeftStick,
                                )
                            }
                        }

                        // Center Symmetrical DualSense Console Column: L3 / PS / R3 + Mute
                        Column(
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            // PS Home Button
                            PsHomeButton(
                                pressed = gamepad.isPressed(GamepadButton.PS_HOME),
                                lightbarColor = lightbarColor,
                                contentDescriptionText = stringResource(R.string.cd_btn_ps),
                                onPressedChange = { viewModel.setButtonPressed(GamepadButton.PS_HOME, it) },
                            )

                            // Mute Button
                            MetaIconButton(
                                pressed = gamepad.isPressed(GamepadButton.MUTE),
                                contentDescriptionText = stringResource(R.string.cd_btn_mute),
                                testTagName = "btn_mute",
                                onPressedChange = { viewModel.setButtonPressed(GamepadButton.MUTE, it) },
                            ) { tint ->
                                Icon(
                                    imageVector = Icons.Filled.MicOff,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(16.dp),
                                )
                            }

                            // Compact L3 / R3 tactile micro-buttons
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TactilePillButton(
                                    label = "L3",
                                    pressed = gamepad.isPressed(GamepadButton.L3),
                                    testTagName = "btn_l3",
                                    onPressedChange = { viewModel.setButtonPressed(GamepadButton.L3, it) },
                                )
                                TactilePillButton(
                                    label = "R3",
                                    pressed = gamepad.isPressed(GamepadButton.R3),
                                    testTagName = "btn_r3",
                                    onPressedChange = { viewModel.setButtonPressed(GamepadButton.R3, it) },
                                )
                            }
                        }

                        // Right Side: Right Analog Stick slightly lower-inner + Face Buttons outer right
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(1.25f),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(start = 6.dp),
                            ) {
                                AnalogStickControl(
                                    axisLabel = stringResource(R.string.label_axis_r),
                                    x = gamepad.rightStickX,
                                    y = gamepad.rightStickY,
                                    pressedL3R3 = gamepad.isPressed(GamepadButton.R3),
                                    contentDescriptionText = stringResource(R.string.cd_right_stick),
                                    testTagName = "right_analog_stick",
                                    sizeDp = stickSize,
                                    onMove = viewModel::setRightStick,
                                )
                            }

                            FaceButtonsCluster(
                                pressedButtons = gamepad.pressedButtons,
                                contentDescriptionText = stringResource(R.string.cd_btn_cross),
                                sizeDp = clusterSize,
                                onFaceButtonsChange = viewModel::setFaceButtonsPressed,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(end = 6.dp, top = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        // Pairing & Permissions Overlay
        AnimatedVisibility(
            visible = uiState.isPairingSheetOpen,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            BackHandler(enabled = uiState.isPairingSheetOpen) {
                viewModel.setPairingSheetOpen(false)
            }
            PairingOverlay(
                btSnapshot = bt,
                usbSnapshot = usb,
                activeTransport = uiState.activeTransport,
                discoverableSecondsLeft = uiState.discoverableSecondsLeft,
                onSelectTransport = viewModel::selectTransport,
                onDismiss = { viewModel.setPairingSheetOpen(false) },
                onRequestPermissions = onRequestPermissions,
                onEnableBluetooth = onEnableBluetooth,
                onMakeDiscoverable = onMakeDiscoverable,
                onOpenBluetoothSettings = onOpenBluetoothSettings,
                onConnectDevice = viewModel::connectDevice,
                onDisconnectBt = viewModel::disconnectDevice,
                onToggleUsbServer = viewModel::toggleUsbServer,
                onDisconnectUsbClients = viewModel::disconnectUsbClients,
            )
        }
    }
}

@Composable
private fun DualSenseBackdrop(lightbarColor: Color) {
    val palette = DualPadThemeAccess.palette
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Deep radial cockpit vignette
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF141C2A), palette.voidBg),
                center = Offset(w * 0.5f, h * 0.25f),
                radius = w * 0.72f,
            ),
        )

        // Ambient lightbar glow near top-center touchpad
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(lightbarColor.copy(alpha = 0.14f), Color.Transparent),
                center = Offset(w * 0.5f, h * 0.22f),
                radius = w * 0.28f,
            ),
            radius = w * 0.28f,
            center = Offset(w * 0.5f, h * 0.22f),
        )

        // Signature curved DualSense chassis contour arcs
        val leftArc = Path().apply {
            moveTo(0f, h * 0.30f)
            cubicTo(w * 0.22f, h * 0.20f, w * 0.24f, h * 0.65f, w * 0.30f, h)
        }
        val rightArc = Path().apply {
            moveTo(w, h * 0.30f)
            cubicTo(w * 0.78f, h * 0.20f, w * 0.76f, h * 0.65f, w * 0.70f, h)
        }
        drawPath(
            path = leftArc,
            color = palette.shellOutline.copy(alpha = 0.35f),
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
        )
        drawPath(
            path = rightArc,
            color = palette.shellOutline.copy(alpha = 0.35f),
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
        )

        // Subtle DualSense micro-speaker grille dots in center lower bridge
        val dotCenterX = w * 0.5f
        val dotStartY = h * 0.53f
        val cols = 5
        val rows = 2
        val gap = 6.dp.toPx()
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val dx = dotCenterX + (c - (cols - 1) / 2f) * gap
                val dy = dotStartY + r * gap
                drawCircle(
                    color = palette.shellRimLight.copy(alpha = 0.28f),
                    radius = 1.1.dp.toPx(),
                    center = Offset(dx, dy),
                )
            }
        }
    }
}

@Composable
private fun MetaIconButton(
    pressed: Boolean,
    contentDescriptionText: String,
    testTagName: String,
    onPressedChange: (Boolean) -> Unit,
    content: @Composable (Color) -> Unit,
) {
    val palette = DualPadThemeAccess.palette
    val borderColor by animateColorAsState(
        targetValue = if (pressed) palette.lightbarCyan else palette.shellOutline,
        label = "metaBorder",
    )
    val bgColor by animateColorAsState(
        targetValue = if (pressed) palette.lightbarCyan.copy(alpha = 0.25f) else palette.shellElevated,
        label = "metaBg",
    )

    // Outer 48x48dp touch target, inner sculpted oval visual
    Box(
        modifier = Modifier
            .size(48.dp)
            .testTag(testTagName)
            .semantics {
                contentDescription = contentDescriptionText
                role = Role.Button
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var active = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val now = event.changes.any { it.pressed }
                        event.changes.forEach { it.consume() }
                        if (now != active) {
                            active = now
                            onPressedChange(now)
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(34.dp)
                .height(26.dp)
                .clip(RoundedCornerShape(50))
                .background(bgColor)
                .border(1.2.dp, borderColor, RoundedCornerShape(50)),
            contentAlignment = Alignment.Center,
        ) {
            content(if (pressed) Color.White else palette.textSecondary)
        }
    }
}

@Composable
private fun TactilePillButton(
    label: String,
    pressed: Boolean,
    testTagName: String,
    onPressedChange: (Boolean) -> Unit,
) {
    val palette = DualPadThemeAccess.palette
    val borderColor by animateColorAsState(
        targetValue = if (pressed) palette.lightbarCyan else palette.shellOutline,
        label = "pillBorder",
    )
    Box(
        modifier = Modifier
            .size(48.dp)
            .testTag(testTagName)
            .semantics {
                contentDescription = label
                role = Role.Button
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var active = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val now = event.changes.any { it.pressed }
                        event.changes.forEach { it.consume() }
                        if (now != active) {
                            active = now
                            onPressedChange(now)
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(24.dp)
                .clip(RoundedCornerShape(50))
                .background(if (pressed) palette.lightbarCyan.copy(alpha = 0.28f) else palette.shellElevated)
                .border(1.dp, borderColor, RoundedCornerShape(50)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (pressed) Color.White else palette.textSecondary,
            )
        }
    }
}

@Composable
private fun PsHomeButton(
    pressed: Boolean,
    lightbarColor: Color,
    contentDescriptionText: String,
    onPressedChange: (Boolean) -> Unit,
) {
    val palette = DualPadThemeAccess.palette
    Box(
        modifier = Modifier
            .size(48.dp)
            .testTag("btn_ps_home")
            .semantics {
                contentDescription = contentDescriptionText
                role = Role.Button
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var active = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val now = event.changes.any { it.pressed }
                        event.changes.forEach { it.consume() }
                        if (now != active) {
                            active = now
                            onPressedChange(now)
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (pressed) lightbarColor.copy(alpha = 0.35f) else palette.shellElevated)
                .border(
                    width = 1.4.dp,
                    color = if (pressed) lightbarColor else palette.shellRimLight,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "PS",
                style = MaterialTheme.typography.labelSmall,
                color = if (pressed) Color.White else lightbarColor,
            )
        }
    }
}
