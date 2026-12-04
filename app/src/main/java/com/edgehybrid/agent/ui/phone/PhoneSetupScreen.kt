package com.edgehybrid.agent.ui.phone

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.edgehybrid.agent.phone.AdbMdnsDiscovery
import com.edgehybrid.agent.phone.EmbeddedDisplay
import com.edgehybrid.agent.phone.EmbeddedPhoneHelper
import com.edgehybrid.agent.phone.PairingNotificationHelper
import com.wangzan101.mika.cap.phone.shell.adb.AndroidAdb
import com.wangzan101.mika.core.device.adb.AdbConnection
import com.wangzan101.mika.core.device.adb.AdbPairing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Apple Cobalt UI for Mika background phone control with mDNS auto-port discovery
 * and 1-tap Connect & Start Background Screen.
 */
@Composable
fun PhoneSetupScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pairingPort by remember { mutableStateOf("") }
    var pairingCode by remember { mutableStateOf("") }
    var connectPort by remember { mutableStateOf("") }
    var scanNonce by remember { mutableIntStateOf(0) }
    var showPairing by remember { mutableStateOf(false) }

    val helper by EmbeddedPhoneHelper.shell.collectAsState()
    val display by EmbeddedDisplay.display.collectAsState()
    val backgroundSelected by EmbeddedDisplay.selected.collectAsState()
    val frame by (display?.frames ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) }).collectAsState()

    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Ready to connect via Wireless Debugging.") }

    // Auto-discover Wireless Debugging ports via mDNS
    LaunchedEffect(scanNonce) {
        launch {
            AdbMdnsDiscovery.observePort(context, AdbMdnsDiscovery.SERVICE_CONNECT).collect { port ->
                if (port != null && connectPort.isBlank()) {
                    connectPort = port.toString()
                    status = "Auto-detected Wireless Debugging port $port."
                }
            }
        }
        launch {
            AdbMdnsDiscovery.observePort(context, AdbMdnsDiscovery.SERVICE_PAIRING).collect { port ->
                if (port != null && pairingPort.isBlank()) {
                    pairingPort = port.toString()
                }
            }
        }
    }

    val isActive = helper != null && display != null
    val statusBadgeText = when {
        isActive -> "Background Active"
        helper != null -> "Helper Connected"
        validPort(connectPort) -> "Port $connectPort Found"
        else -> "Disconnected"
    }
    val statusDotColor = when {
        isActive -> Color(0xFF34C759)
        helper != null || validPort(connectPort) -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Primary Status & 1-Tap Action Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Background Phone Control",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Run UI & app tools off-screen via Mika",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(statusDotColor, CircleShape)
                            )
                            Text(
                                text = statusBadgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                if (isActive || helper != null) {
                    Button(
                        enabled = !busy,
                        onClick = {
                            busy = true
                            scope.launch {
                                EmbeddedDisplay.selectForeground()
                                EmbeddedDisplay.stop()
                                EmbeddedPhoneHelper.stop()
                                status = "Background screen and helper stopped."
                                busy = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Stop Background Screen & Helper")
                    }
                } else {
                    Button(
                        enabled = !busy && validPort(connectPort),
                        onClick = {
                            val port = connectPort.toInt()
                            busy = true
                            status = "Starting helper & background screen on port $port..."
                            scope.launch {
                                val helperResult = runCatching { EmbeddedPhoneHelper.start(context, port) }
                                if (helperResult.isFailure) {
                                    status = "Helper start failed (${helperResult.exceptionOrNull()?.javaClass?.simpleName ?: "unknown"}). Ensure Wireless Debugging is ON and paired."
                                    busy = false
                                    return@launch
                                }
                                val displayResult = runCatching { EmbeddedDisplay.start(context) }
                                status = if (displayResult.isSuccess) {
                                    "Background screen active."
                                } else {
                                    "Helper connected, but background screen failed (${displayResult.exceptionOrNull()?.javaClass?.simpleName ?: "unknown"})."
                                }
                                busy = false
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (validPort(connectPort)) "1-Tap Start Background Screen"
                            else "Enable Wireless Debugging to Start"
                        )
                    }
                }

                Text(
                    text = status,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Live Background Display Preview
        frame?.let { bmp ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Live Background Display",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (backgroundSelected) "Target: Background" else "Target: Foreground",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Background screen preview",
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
            }
        }

        // Wireless Debugging Port Card
        Text(
            text = "WIRELESS DEBUGGING",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = connectPort,
                    onValueChange = { connectPort = it.filter(Char::isDigit).take(5) },
                    label = { Text("Connection port (auto-scanned)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            connectPort = ""
                            pairingPort = ""
                            scanNonce += 1
                            status = "Scanning for Wireless Debugging..."
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Rescan Port")
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
                                .onFailure { status = "Could not open Developer options." }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Dev Options")
                    }
                }
            }
        }

        // Collapsible First-Time Pairing Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showPairing = !showPairing }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "First-Time Device Pairing",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Only needed once per device",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = if (showPairing) "Hide" else "Setup",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (showPairing) {
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Tap 'Pair via Notification' below, then open 'Pair device with pairing code' in Wireless Debugging and type the 6-digit code directly into the notification shade.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                PairingNotificationHelper.showPairingPrompt(context)
                                status = "Pairing notification posted! Now open Wireless Debugging -> Pair device with pairing code, pull down notifications, and enter the code."
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Pair via Notification (Recommended)")
                        }
                        OutlinedTextField(
                            value = pairingPort,
                            onValueChange = { pairingPort = it.filter(Char::isDigit).take(5) },
                            label = { Text("Pairing port") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = pairingCode,
                            onValueChange = { pairingCode = it.filter(Char::isDigit).take(6) },
                            label = { Text("6-digit pairing code") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = !busy && validPort(pairingPort) && pairingCode.length == 6,
                                onClick = {
                                    val port = pairingPort.toInt()
                                    val code = pairingCode
                                    pairingCode = ""
                                    busy = true
                                    scope.launch {
                                        val result = withContext(Dispatchers.IO) {
                                            runCatching {
                                                val identity = AndroidAdb.pairingIdentity(context)
                                                AdbPairing(AndroidAdb.tls(identity)).pair("127.0.0.1", port, code)
                                            }
                                        }
                                        status = if (result.isSuccess) {
                                            scanNonce += 1
                                            "Pairing succeeded! Tap 1-Tap Start above once the connection port appears."
                                        } else {
                                            "Pairing failed (${result.exceptionOrNull()?.javaClass?.simpleName ?: "unknown"})."
                                        }
                                        busy = false
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Pair Phone")
                            }
                            TextButton(
                                enabled = !busy,
                                onClick = {
                                    busy = true
                                    scope.launch {
                                        EmbeddedDisplay.selectForeground()
                                        EmbeddedDisplay.stop()
                                        EmbeddedPhoneHelper.stop()
                                        val result = withContext(Dispatchers.IO) { runCatching { AndroidAdb.forget(context) } }
                                        status = if (result.isSuccess) "Pairing identity removed." else "Could not remove pairing."
                                        busy = false
                                    }
                                }
                            ) {
                                Text("Forget", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun validPort(value: String): Boolean = value.toIntOrNull()?.let { it in 1..65535 } == true
