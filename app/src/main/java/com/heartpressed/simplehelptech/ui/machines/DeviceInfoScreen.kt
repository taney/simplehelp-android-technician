package com.heartpressed.simplehelptech.ui.machines

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.heartpressed.simplehelptech.AppViewModel
import com.heartpressed.simplehelptech.protocol.DiskVolume
import com.heartpressed.simplehelptech.protocol.RemoteMachine
import com.heartpressed.simplehelptech.protocol.RemoteRestart
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceInfoScreen(viewModel: AppViewModel, machineID: String) {
    val seed = viewModel.liveMachine(machineID)
        ?: viewModel.console.state.value.machines.firstOrNull { it.machineID == machineID }
    var live by remember { mutableStateOf(seed) }
    var lanIPs by remember { mutableStateOf(seed?.lanIPs.orEmpty()) }
    var disks by remember { mutableStateOf<List<DiskVolume>>(emptyList()) }
    var lanStatus by remember { mutableStateOf("") }
    var diskStatus by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf("") }
    var confirmRestart by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val current = live ?: seed

    LaunchedEffect(machineID) {
        while (true) {
            live = viewModel.liveMachine(machineID) ?: live
            delay(1000)
        }
    }
    LaunchedEffect(machineID, current?.machineID) {
        val machine = current ?: return@LaunchedEffect
        lanIPs = machine.lanIPs
        if (lanIPs.isEmpty()) {
            lanStatus = if (viewModel.integrationAPI.hasToken) "Looking up LAN IP…" else ""
        }
        disks = viewModel.fetchDisks(machine)
        diskStatus = when {
            disks.isNotEmpty() -> ""
            viewModel.integrationAPI.hasToken -> "No disk size or usage was returned for this machine."
            else -> "Disk usage appears when monitoring or machine properties report volumes."
        }
        lanIPs = viewModel.fetchLANIPs(machine)
        lanStatus = when {
            lanIPs.isNotEmpty() -> ""
            viewModel.integrationAPI.hasToken -> "No LAN IP was returned for this machine."
            else -> "LAN IP appears when the machine list or Integration API reports local adapters."
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(current?.displayName ?: "Device Information") },
                navigationIcon = {
                    IconButton(onClick = viewModel::closeDeviceInfo) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        if (current == null) {
            Text("Machine is no longer in the live list.", modifier = Modifier.padding(padding).padding(16.dp))
            return@Scaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = { viewModel.openSession(current.machineID, current.displayName, current.os) },
                enabled = current.online,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Connect") }
            OutlinedButton(
                onClick = { confirmRestart = true },
                enabled = current.online,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Restart Remote Machine") }

            Text("Device Information", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
            InfoRow("Status", if (current.online) "Online" else "Offline")
            InfoRow("Group", current.groupPath)
            InfoRow("OS", current.os.ifBlank { "—" })
            InfoRow("User", current.consoleUser.ifBlank { "—" })
            CopyRow("Hostname", current.hostname, context) { copied = "Hostname" }
            if (lanIPs.isEmpty()) {
                InfoRow("LAN IP", "—")
            } else if (lanIPs.size == 1) {
                CopyRow("LAN IP", lanIPs[0], context) { copied = "LAN IP" }
            } else {
                lanIPs.forEachIndexed { index, ip ->
                    val label = if (index == 0) "LAN IP" else "LAN IP ${index + 1}"
                    CopyRow(label, ip, context) { copied = label }
                }
            }
            CopyRow("WAN IP", current.wanIP, context) { copied = "WAN IP" }
            DiskSection(disks)
            InfoRow("Machine ID", current.machineID)
            if (copied.isNotBlank()) Text("Copied $copied", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            if (lanStatus.isNotBlank()) Text(lanStatus, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            if (diskStatus.isNotBlank()) Text(diskStatus, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        }
    }

    if (confirmRestart && current != null) {
        AlertDialog(
            onDismissRequest = { confirmRestart = false },
            title = { Text("Restart ${current.displayName}?") },
            text = { Text(RemoteRestart.confirmationMessage(current.displayName)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestart = false
                    viewModel.restartFromDeviceInfo(current)
                }) { Text("Restart Machine") }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestart = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun DiskSection(disks: List<DiskVolume>) {
    if (disks.isEmpty()) {
        InfoRow("Disk Size & Usage", "—")
        return
    }
    disks.forEach { volume ->
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (disks.size == 1) "Disk Size & Usage" else volume.name, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(volume.summary)
            }
            volume.resolvedUsedPercent?.let { percent ->
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { (percent / 100.0).toFloat() },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (percent >= 90) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value)
    }
}

@Composable
private fun CopyRow(label: String, value: String, context: Context, onCopied: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(value.ifBlank { "—" })
            if (value.isNotBlank()) {
                IconButton(onClick = {
                    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    manager.setPrimaryClip(ClipData.newPlainText(label, value))
                    onCopied()
                }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy $label")
                }
            }
        }
    }
}
