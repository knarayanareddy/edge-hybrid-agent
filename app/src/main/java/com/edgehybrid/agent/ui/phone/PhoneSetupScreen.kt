package com.edgehybrid.agent.ui.phone

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.collectAsState
import com.edgehybrid.agent.phone.EmbeddedPhoneHelper
import com.edgehybrid.agent.phone.EmbeddedDisplay
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.wangzan101.mika.cap.phone.shell.adb.AndroidAdb
import com.wangzan101.mika.core.device.adb.AdbConnection
import com.wangzan101.mika.core.device.adb.AdbPairing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Embedded Mika ADB pairing primitives. No helper or automation is started here. */
@Composable
fun PhoneSetupScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pairingPort by remember { mutableStateOf("") }
    var pairingCode by remember { mutableStateOf("") }
    var connectPort by remember { mutableStateOf("") }
    val helper by EmbeddedPhoneHelper.shell.collectAsState()
    val display by EmbeddedDisplay.display.collectAsState()
    val backgroundSelected by EmbeddedDisplay.selected.collectAsState()
    val frame by (display?.frames ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) }).collectAsState()
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Phone helper not connected.") }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Phone control setup", style = MaterialTheme.typography.titleLarge)
        Text("Experimental: create a background screen to direct compatible app and screen tools there. If the helper disconnects, these tools fail rather than switching to the foreground. Stop the screen to return to foreground tools.")
        Text("Enable Developer options and Wireless debugging. Open 'Pair device with pairing code' in Android Settings. Use split screen to keep the pairing dialog open while entering its port and code here.")
        OutlinedButton(onClick = {
            runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
                .onFailure { status = "Could not open Developer options; open them manually in Android Settings." }
        }) { Text("Open Developer options") }
        OutlinedTextField(
            value = pairingPort, onValueChange = { pairingPort = it.filter(Char::isDigit).take(5) },
            label = { Text("Pairing port") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = pairingCode, onValueChange = { pairingCode = it.filter(Char::isDigit).take(6) },
            label = { Text("Six-digit pairing code") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Button(enabled = !busy && validPort(pairingPort) && pairingCode.length == 6, onClick = {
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
                status = if (result.isSuccess) "Pairing succeeded. Enter the separate wireless-debugging connection port below." else
                    "Pairing failed (${result.exceptionOrNull()?.javaClass?.simpleName ?: "unknown"}). Check the pairing dialog is open and retry."
                busy = false
            }
        }) { Text("Pair this phone") }
        Spacer(Modifier.height(4.dp))
        Text("After pairing, Android shows a separate IP address and port on the Wireless debugging page. Enter that connection port, not the pairing port.")
        OutlinedTextField(
            value = connectPort, onValueChange = { connectPort = it.filter(Char::isDigit).take(5) },
            label = { Text("Wireless debugging connection port") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !busy && validPort(connectPort), onClick = {
                val port = connectPort.toInt()
                busy = true
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching { AdbConnection.open("127.0.0.1", port, AndroidAdb.tls(AndroidAdb.identity(context))).use { } }
                    }
                    status = if (result.isSuccess) "Wireless debugging connection succeeded. No helper was started." else
                        "Connection failed (${result.exceptionOrNull()?.javaClass?.simpleName ?: "unknown"}). Check the connection port and pairing."
                    busy = false
                }
            }) { Text("Test connection") }
            OutlinedButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    EmbeddedDisplay.selectForeground()
                    EmbeddedDisplay.stop()
                    EmbeddedPhoneHelper.stop()
                    val result = withContext(Dispatchers.IO) { runCatching { AndroidAdb.forget(context) } }
                    status = if (result.isSuccess) "Local pairing identity removed. Also revoke Edge's authorization in Android Wireless debugging settings." else "Could not remove the local pairing identity."
                    busy = false
                }
            }) { Text("Forget") }
        }
        Button(enabled = !busy && helper == null && validPort(connectPort), onClick = {
            val port = connectPort.toInt()
            busy = true
            scope.launch {
                val result = runCatching { EmbeddedPhoneHelper.start(context, port) }
                status = if (result.isSuccess) "Phone helper connected." else
                    "Helper start failed (${result.exceptionOrNull()?.javaClass?.simpleName ?: "unknown"}). Check wireless debugging and try again."
                busy = false
            }
        }) { Text("Start phone helper") }
        Button(enabled = !busy && helper != null && display == null, onClick = {
            busy = true
            scope.launch {
                val result = runCatching { EmbeddedDisplay.start(context) }
                status = if (result.isSuccess) "Background screen created; waiting for a frame." else
                    "Could not create background screen (${result.exceptionOrNull()?.javaClass?.simpleName ?: "unknown"})."
                busy = false
            }
        }) { Text("Create background screen") }
        OutlinedButton(enabled = !busy && (helper != null || display != null || backgroundSelected), onClick = {
            busy = true
            scope.launch {
                EmbeddedDisplay.selectForeground()
                EmbeddedDisplay.stop()
                EmbeddedPhoneHelper.stop()
                status = "Background screen and phone helper stopped."
                busy = false
            }
        }) { Text("Stop background screen and helper") }
        frame?.let { Image(it.asImageBitmap(), contentDescription = "Background screen preview", modifier = Modifier.fillMaxWidth()) }
        Text(if (backgroundSelected) "Tool target: background screen" else "Tool target: foreground screen", style = MaterialTheme.typography.bodyMedium)
        Text(status, style = MaterialTheme.typography.bodyMedium)
    }
}

internal fun validPort(value: String): Boolean = value.toIntOrNull()?.let { it in 1..65535 } == true
