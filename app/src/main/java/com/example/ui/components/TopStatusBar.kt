package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.UsbOff
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.hid.ConnectionTransport
import com.example.hid.HidStatus
import com.example.hid.UsbSnapshot
import com.example.hid.UsbStatus
import com.example.ui.theme.DualPadPalette
import com.example.ui.theme.DualPadThemeAccess

@Composable
fun TopStatusBar(
    btStatus: HidStatus,
    usbSnapshot: UsbSnapshot,
    activeTransport: ConnectionTransport,
    hapticsEnabled: Boolean,
    isFullscreen: Boolean,
    discoverableSecondsLeft: Int,
    onSelectTransport: (ConnectionTransport) -> Unit,
    onPairClick: () -> Unit,
    onToggleHaptics: () -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = DualPadThemeAccess.palette
    val isUsbMode = activeTransport == ConnectionTransport.USB

    val statusColor by animateColorAsState(
        targetValue = if (isUsbMode) {
            usbStatusAccentColor(usbSnapshot.status, palette)
        } else {
            statusAccentColor(btStatus, palette)
        },
        label = "statusColor",
    )

    val statusText = if (isUsbMode) {
        when (usbSnapshot.status) {
            is UsbStatus.Connected -> stringResource(R.string.status_usb_connected)
            UsbStatus.Listening -> if (usbSnapshot.isCableConnected) {
                stringResource(R.string.status_usb_listening)
            } else {
                stringResource(R.string.status_usb_cable_off)
            }
            UsbStatus.Stopped -> stringResource(R.string.status_usb_off)
            is UsbStatus.Error -> stringResource(R.string.status_usb_error)
        }
    } else {
        when (btStatus) {
            is HidStatus.Connected -> btStatus.deviceName
            is HidStatus.Connecting -> stringResource(R.string.status_connecting)
            is HidStatus.Disconnecting -> stringResource(R.string.status_disconnecting)
            HidStatus.Ready -> if (discoverableSecondsLeft > 0) {
                stringResource(R.string.label_discoverable_active, discoverableSecondsLeft)
            } else {
                stringResource(R.string.status_ready)
            }
            HidStatus.Initializing -> stringResource(R.string.status_initializing)
            HidStatus.BluetoothOff -> stringResource(R.string.status_bt_off)
            HidStatus.MissingPermission -> stringResource(R.string.status_no_permission)
            HidStatus.Unsupported -> stringResource(R.string.status_unsupported)
            is HidStatus.Error -> stringResource(R.string.status_error)
        }
    }

    val isPulsing = if (isUsbMode) {
        usbSnapshot.status is UsbStatus.Listening && usbSnapshot.isCableConnected
    } else {
        btStatus is HidStatus.Connecting ||
            btStatus is HidStatus.Initializing ||
            discoverableSecondsLeft > 0
    }

    val pulseTransition = rememberInfiniteTransition(label = "statusPulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isPulsing) 0.3f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseAlpha",
    )

    val actionIcon = if (isUsbMode) {
        when (usbSnapshot.status) {
            UsbStatus.Stopped, is UsbStatus.Error -> Icons.Filled.UsbOff
            else -> Icons.Filled.Usb
        }
    } else {
        when (btStatus) {
            is HidStatus.Connected -> Icons.Filled.BluetoothConnected
            HidStatus.BluetoothOff, HidStatus.Unsupported -> Icons.Filled.BluetoothDisabled
            else -> Icons.Filled.Bluetooth
        }
    }

    val actionLabel = if (isUsbMode) {
        stringResource(R.string.mode_usb_short)
    } else {
        when (btStatus) {
            is HidStatus.Connected -> stringResource(R.string.action_devices)
            HidStatus.MissingPermission -> stringResource(R.string.action_grant_permissions)
            HidStatus.BluetoothOff -> stringResource(R.string.action_enable_bt)
            else -> stringResource(R.string.action_pair)
        }
    }

    val pairCd = stringResource(R.string.cd_pairing_button)
    val hapticsCd = stringResource(R.string.cd_haptics_toggle)
    val fullscreenCd = stringResource(R.string.cd_fullscreen_toggle)
    val modeCd = stringResource(R.string.cd_transport_mode)

    val activeIsConnected = if (isUsbMode) {
        usbSnapshot.status is UsbStatus.Connected
    } else {
        btStatus is HidStatus.Connected
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Left: Brand + Status pill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f, fill = false),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(start = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Gamepad,
                    contentDescription = stringResource(R.string.cd_gamepad_icon),
                    tint = palette.lightbarCyan,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    maxLines = 1,
                )
            }

            // Live connection status capsule
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .clickable(role = Role.Button, onClick = onPairClick)
                    .testTag("connection_status_pill"),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(palette.shellElevated.copy(alpha = 0.85f))
                        .border(1.dp, statusColor.copy(alpha = 0.5f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .alpha(pulseAlpha)
                            .clip(CircleShape)
                            .background(statusColor),
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Right: BT/USB Switcher + Pair Action + Haptics + Fullscreen
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // Compact segmented BT / USB transport switcher with 48dp touch targets
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(end = 2.dp)
                    .semantics { contentDescription = modeCd },
            ) {
                TransportChip(
                    label = stringResource(R.string.mode_bt_short),
                    selected = !isUsbMode,
                    connected = btStatus is HidStatus.Connected,
                    testTagName = "mode_bt_chip",
                    onClick = { onSelectTransport(ConnectionTransport.BLUETOOTH) },
                )
                TransportChip(
                    label = stringResource(R.string.mode_usb_short),
                    selected = isUsbMode,
                    connected = usbSnapshot.status is UsbStatus.Connected,
                    testTagName = "mode_usb_chip",
                    onClick = { onSelectTransport(ConnectionTransport.USB) },
                )
            }

            // Compact pairing / USB modal action keeping 48dp minimum touch target height
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .clickable(role = Role.Button, onClick = onPairClick)
                    .testTag("pair_button")
                    .semantics {
                        contentDescription = pairCd
                        role = Role.Button
                    }
                    .padding(horizontal = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (activeIsConnected) {
                                palette.statusConnected.copy(alpha = 0.16f)
                            } else {
                                palette.lightbarCyan.copy(alpha = 0.18f)
                            },
                        )
                        .border(
                            width = 1.dp,
                            color = if (activeIsConnected) {
                                palette.statusConnected.copy(alpha = 0.7f)
                            } else {
                                palette.lightbarCyan.copy(alpha = 0.75f)
                            },
                            shape = RoundedCornerShape(50),
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = actionIcon,
                        contentDescription = null,
                        tint = if (activeIsConnected) palette.statusConnected else palette.lightbarCyan,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textPrimary,
                        maxLines = 1,
                    )
                }
            }

            IconButton(
                onClick = onToggleHaptics,
                modifier = Modifier.testTag("haptics_toggle_button"),
            ) {
                Icon(
                    imageVector = if (hapticsEnabled) Icons.Filled.Vibration else Icons.Outlined.Vibration,
                    contentDescription = hapticsCd,
                    tint = if (hapticsEnabled) palette.lightbarCyan else palette.textMuted,
                    modifier = Modifier.size(20.dp),
                )
            }

            IconButton(
                onClick = onToggleFullscreen,
                modifier = Modifier.testTag("fullscreen_toggle_button"),
            ) {
                Icon(
                    imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                    contentDescription = fullscreenCd,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun TransportChip(
    label: String,
    selected: Boolean,
    connected: Boolean,
    testTagName: String,
    onClick: () -> Unit,
) {
    val palette = DualPadThemeAccess.palette
    val border = when {
        connected -> palette.statusConnected.copy(alpha = 0.8f)
        selected -> palette.lightbarCyan.copy(alpha = 0.8f)
        else -> palette.shellOutline
    }
    Box(
        modifier = Modifier
            .height(48.dp)
            .clickable(role = Role.Tab, onClick = onClick)
            .testTag(testTagName)
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (selected) palette.lightbarCyan.copy(alpha = 0.2f) else palette.shellElevated,
                )
                .border(1.dp, border, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp),
        ) {
            if (connected) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(palette.statusConnected),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) Color.White else palette.textMuted,
                maxLines = 1,
            )
        }
    }
}

fun statusAccentColor(status: HidStatus, palette: DualPadPalette): Color =
    when (status) {
        is HidStatus.Connected -> palette.statusConnected
        is HidStatus.Connecting, is HidStatus.Disconnecting, HidStatus.Initializing -> palette.statusConnecting
        HidStatus.Ready -> palette.lightbarCyan
        HidStatus.BluetoothOff, HidStatus.MissingPermission, HidStatus.Unsupported, is HidStatus.Error -> palette.statusError
    }

fun usbStatusAccentColor(status: UsbStatus, palette: DualPadPalette): Color =
    when (status) {
        is UsbStatus.Connected -> palette.statusConnected
        UsbStatus.Listening -> palette.lightbarCyan
        UsbStatus.Stopped -> palette.textMuted
        is UsbStatus.Error -> palette.statusError
    }
