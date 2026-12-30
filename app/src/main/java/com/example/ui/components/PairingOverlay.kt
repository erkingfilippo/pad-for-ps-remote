package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SettingsBluetooth
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.hid.BluetoothSnapshot
import com.example.hid.BondedDeviceItem
import com.example.hid.ConnectionTransport
import com.example.hid.HidStatus
import com.example.hid.UsbSnapshot
import com.example.hid.UsbSocketController
import com.example.hid.UsbStatus
import com.example.ui.theme.DualPadThemeAccess
import kotlinx.coroutines.delay

/**
 * Landscape-optimized modal dialog supporting both Bluetooth HID pairing and
 * wired USB/ADB socket bridging.
 */
@Composable
fun PairingOverlay(
    btSnapshot: BluetoothSnapshot,
    usbSnapshot: UsbSnapshot,
    activeTransport: ConnectionTransport,
    discoverableSecondsLeft: Int,
    onSelectTransport: (ConnectionTransport) -> Unit,
    onDismiss: () -> Unit,
    onRequestPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onMakeDiscoverable: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onConnectDevice: (String) -> Unit,
    onDisconnectBt: () -> Unit,
    onToggleUsbServer: () -> Unit,
    onDisconnectUsbClients: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = DualPadThemeAccess.palette
    val isUsbTab = activeTransport == ConnectionTransport.USB
    val statusColor = if (isUsbTab) {
        usbStatusAccentColor(usbSnapshot.status, palette)
    } else {
        statusAccentColor(btSnapshot.status, palette)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.68f))
            .clickable(onClick = onDismiss)
            .testTag("pairing_overlay"),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 790.dp)
                .fillMaxHeight(0.88f)
                .clickable(enabled = false) {}
                .border(1.dp, palette.shellOutline, RoundedCornerShape(22.dp)),
            shape = RoundedCornerShape(22.dp),
            color = palette.shellBase,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                // Header with Transport Tabs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(statusColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = when {
                                    isUsbTab -> Icons.Filled.Usb
                                    btSnapshot.status is HidStatus.Connected -> Icons.Filled.BluetoothConnected
                                    else -> Icons.Filled.BluetoothSearching
                                },
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        // Segmented BT / USB tabs
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ModalTransportTab(
                                label = stringResource(R.string.tab_bluetooth),
                                selected = !isUsbTab,
                                isConnected = btSnapshot.status is HidStatus.Connected,
                                testTagName = "tab_bluetooth",
                                onClick = { onSelectTransport(ConnectionTransport.BLUETOOTH) },
                            )
                            ModalTransportTab(
                                label = stringResource(R.string.tab_usb),
                                selected = isUsbTab,
                                isConnected = usbSnapshot.status is UsbStatus.Connected,
                                testTagName = "tab_usb",
                                onClick = { onSelectTransport(ConnectionTransport.USB) },
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_pairing_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = palette.textSecondary,
                        )
                    }
                }

                HorizontalDivider(
                    color = palette.shellOutline.copy(alpha = 0.7f),
                    modifier = Modifier.padding(vertical = 8.dp),
                )

                if (isUsbTab) {
                    UsbConnectionPanel(
                        snapshot = usbSnapshot,
                        onToggleServer = onToggleUsbServer,
                        onDisconnectClients = onDisconnectUsbClients,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                } else {
                    BluetoothConnectionPanel(
                        snapshot = btSnapshot,
                        discoverableSecondsLeft = discoverableSecondsLeft,
                        onRequestPermissions = onRequestPermissions,
                        onEnableBluetooth = onEnableBluetooth,
                        onMakeDiscoverable = onMakeDiscoverable,
                        onOpenBluetoothSettings = onOpenBluetoothSettings,
                        onConnectDevice = onConnectDevice,
                        onDisconnect = onDisconnectBt,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ModalTransportTab(
    label: String,
    selected: Boolean,
    isConnected: Boolean,
    testTagName: String,
    onClick: () -> Unit,
) {
    val palette = DualPadThemeAccess.palette
    Box(
        modifier = Modifier
            .height(48.dp)
            .clickable(role = Role.Tab, onClick = onClick)
            .testTag(testTagName),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (selected) palette.lightbarCyan.copy(alpha = 0.2f) else palette.shellElevated,
                )
                .border(
                    width = 1.dp,
                    color = when {
                        isConnected -> palette.statusConnected.copy(alpha = 0.8f)
                        selected -> palette.lightbarCyan.copy(alpha = 0.8f)
                        else -> palette.shellOutline
                    },
                    shape = RoundedCornerShape(10.dp),
                )
                .padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            if (isConnected) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(palette.statusConnected),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) palette.textPrimary else palette.textMuted,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun BluetoothConnectionPanel(
    snapshot: BluetoothSnapshot,
    discoverableSecondsLeft: Int,
    onRequestPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onMakeDiscoverable: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onConnectDevice: (String) -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = DualPadThemeAccess.palette
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = if (snapshot.isAppRegistered) {
                    stringResource(R.string.label_hid_registered)
                } else {
                    stringResource(R.string.label_hid_not_registered)
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (snapshot.isAppRegistered) palette.statusConnected else palette.textMuted,
            )

            val infoText = when (snapshot.status) {
                HidStatus.MissingPermission -> stringResource(R.string.label_permission_rationale)
                HidStatus.BluetoothOff -> stringResource(R.string.label_bt_off_hint)
                HidStatus.Unsupported -> stringResource(R.string.label_unsupported_hint)
                is HidStatus.Connected -> stringResource(
                    R.string.label_connected_to,
                    snapshot.status.deviceName,
                )
                else -> stringResource(R.string.label_pairing_hint)
            }

            Text(
                text = infoText,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )

            when (snapshot.status) {
                HidStatus.MissingPermission -> {
                    Button(
                        onClick = onRequestPermissions,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("grant_permissions_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.lightbarCyan,
                            contentColor = palette.voidBg,
                        ),
                    ) {
                        Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.action_grant_permissions))
                    }
                }

                HidStatus.BluetoothOff -> {
                    Button(
                        onClick = onEnableBluetooth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("enable_bt_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.lightbarCyan,
                            contentColor = palette.voidBg,
                        ),
                    ) {
                        Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.action_enable_bt))
                    }
                }

                is HidStatus.Connected -> {
                    Button(
                        onClick = onDisconnect,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("disconnect_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.statusError,
                            contentColor = palette.voidBg,
                        ),
                    ) {
                        Icon(Icons.Filled.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.action_disconnect))
                    }
                }

                else -> {
                    Button(
                        onClick = onMakeDiscoverable,
                        enabled = snapshot.status !is HidStatus.Unsupported,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("make_discoverable_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.lightbarCyan,
                            contentColor = palette.voidBg,
                        ),
                    ) {
                        Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (discoverableSecondsLeft > 0) {
                                stringResource(R.string.label_discoverable_active, discoverableSecondsLeft)
                            } else {
                                stringResource(R.string.action_make_discoverable)
                            },
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onOpenBluetoothSettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("open_bt_settings_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.SettingsBluetooth,
                    contentDescription = null,
                    tint = palette.textPrimary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_open_bt_settings),
                    color = palette.textPrimary,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1.15f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.shellWell)
                .border(1.dp, palette.shellOutline.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                .padding(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 6.dp, start = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Devices,
                    contentDescription = null,
                    tint = palette.lightbarCyan,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.label_paired_devices),
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                )
            }

            if (snapshot.bondedDevices.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.label_no_paired_devices),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted,
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(snapshot.bondedDevices, key = { it.address }) { device ->
                        BondedDeviceRow(
                            device = device,
                            onConnect = { onConnectDevice(device.address) },
                            onDisconnect = onDisconnect,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UsbConnectionPanel(
    snapshot: UsbSnapshot,
    onToggleServer: () -> Unit,
    onDisconnectClients: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = DualPadThemeAccess.palette
    val context = LocalContext.current
    var copiedKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(copiedKey) {
        if (copiedKey != null) {
            delay(1800L)
            copiedKey = null
        }
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(ClipboardManager::class.java)
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        copiedKey = label
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Left Column: Cable status + note + server toggle
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Cable + Socket live badges
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (snapshot.isCableConnected) {
                                palette.statusConnected.copy(alpha = 0.14f)
                            } else {
                                palette.shellElevated
                            },
                        )
                        .border(
                            1.dp,
                            if (snapshot.isCableConnected) palette.statusConnected.copy(alpha = 0.6f) else palette.shellOutline,
                            RoundedCornerShape(50),
                        )
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Cable,
                        contentDescription = null,
                        tint = if (snapshot.isCableConnected) palette.statusConnected else palette.textMuted,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (snapshot.isCableConnected) {
                            stringResource(R.string.label_usb_cable_connected)
                        } else {
                            stringResource(R.string.label_usb_cable_disconnected)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Text(
                text = stringResource(R.string.label_usb_hint),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
            )

            Button(
                onClick = onToggleServer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("toggle_usb_server_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (snapshot.isRunning) palette.shellElevated else palette.lightbarCyan,
                    contentColor = if (snapshot.isRunning) palette.textPrimary else palette.voidBg,
                ),
            ) {
                Icon(
                    imageVector = if (snapshot.isRunning) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (snapshot.isRunning) {
                        stringResource(R.string.action_usb_stop)
                    } else {
                        stringResource(R.string.action_usb_start)
                    },
                )
            }

            if (snapshot.connectedClients > 0) {
                OutlinedButton(
                    onClick = onDisconnectClients,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("disconnect_usb_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.LinkOff,
                        contentDescription = null,
                        tint = palette.statusError,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_usb_disconnect_client),
                        color = palette.statusError,
                    )
                }
            }
        }

        // Right Column: ADB Commands + Live Telemetry
        Column(
            modifier = Modifier
                .weight(1.15f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.shellWell)
                .border(1.dp, palette.shellOutline.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                .padding(12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CopyableCommandBox(
                title = stringResource(R.string.label_usb_command_label),
                command = UsbSocketController.ADB_LOCAL_COMMAND,
                copied = copiedKey == "local",
                testTagName = "copy_adb_local_button",
                onCopy = { copyToClipboard("local", UsbSocketController.ADB_LOCAL_COMMAND) },
            )

            CopyableCommandBox(
                title = stringResource(R.string.label_usb_tcp_fallback, UsbSocketController.TCP_PORT),
                command = UsbSocketController.ADB_TCP_COMMAND,
                copied = copiedKey == "tcp",
                testTagName = "copy_adb_tcp_button",
                onCopy = { copyToClipboard("tcp", UsbSocketController.ADB_TCP_COMMAND) },
            )

            HorizontalDivider(color = palette.shellOutline.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.label_usb_clients, snapshot.connectedClients),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (snapshot.connectedClients > 0) palette.statusConnected else palette.textMuted,
                )
                Text(
                    text = stringResource(R.string.label_usb_packets, snapshot.packetsSent),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.lightbarCyan,
                )
            }

            // Live 9-byte HID report readout
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.shellElevated)
                    .border(1.dp, palette.shellOutline, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "HID: ${snapshot.lastPayloadHex}",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Text(
                text = stringResource(R.string.label_usb_protocol),
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted,
            )
        }
    }
}

@Composable
private fun CopyableCommandBox(
    title: String,
    command: String,
    copied: Boolean,
    testTagName: String,
    onCopy: () -> Unit,
) {
    val palette = DualPadThemeAccess.palette
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.shellElevated)
                .border(
                    1.dp,
                    if (copied) palette.statusConnected.copy(alpha = 0.7f) else palette.shellOutline,
                    RoundedCornerShape(10.dp),
                )
                .padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = command,
                style = MaterialTheme.typography.labelSmall,
                color = palette.lightbarCyan,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(
                onClick = onCopy,
                modifier = Modifier.testTag(testTagName),
            ) {
                Icon(
                    imageVector = if (copied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                    contentDescription = stringResource(R.string.cd_copy_adb_cmd),
                    tint = if (copied) palette.statusConnected else palette.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun BondedDeviceRow(
    device: BondedDeviceItem,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val palette = DualPadThemeAccess.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (device.isConnected) {
                    palette.statusConnected.copy(alpha = 0.12f)
                } else {
                    palette.shellElevated
                },
            )
            .border(
                width = 1.dp,
                color = if (device.isConnected) palette.statusConnected.copy(alpha = 0.55f) else palette.shellOutline,
                shape = RoundedCornerShape(10.dp),
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = device.name,
                style = MaterialTheme.typography.titleSmall,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = device.address,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
                maxLines = 1,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        OutlinedButton(
            onClick = if (device.isConnected) onDisconnect else onConnect,
            modifier = Modifier
                .height(48.dp)
                .testTag("device_action_${device.address}"),
        ) {
            Text(
                text = if (device.isConnected) {
                    stringResource(R.string.action_disconnect)
                } else {
                    stringResource(R.string.action_connect)
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (device.isConnected) palette.statusError else palette.lightbarCyan,
            )
        }
    }
}
