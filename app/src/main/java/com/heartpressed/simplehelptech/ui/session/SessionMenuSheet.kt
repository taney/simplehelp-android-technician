package com.heartpressed.simplehelptech.ui.session

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.heartpressed.simplehelptech.console.ConsoleUiState
import com.heartpressed.simplehelptech.protocol.MachineTree
import com.heartpressed.simplehelptech.protocol.RemoteMachine
import com.heartpressed.simplehelptech.session.SessionClient
import com.heartpressed.simplehelptech.toolbox.ToolboxClient
import com.heartpressed.simplehelptech.toolbox.ToolboxItem
import com.heartpressed.simplehelptech.ui.theme.ClipboardSurface
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionMenuSheet(
    session: SessionClient,
    console: ConsoleUiState,
    toolbox: ToolboxClient,
    username: String,
    onDismiss: () -> Unit,
    onSwitchMachine: (RemoteMachine) -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var tools by remember { mutableStateOf<List<ToolboxItem>>(emptyList()) }
    var toolQuery by remember { mutableStateOf("") }
    var loadingTools by remember { mutableStateOf(false) }
    var toolStatus by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedBorderColor = Color(0xFF8B5CFF),
        unfocusedBorderColor = Color(0xFF3A455C),
        focusedLabelColor = Color.White,
        unfocusedLabelColor = Color(0xFFB8C0D4),
        cursorColor = Color.White,
    )

    LaunchedEffect(tab, username) {
        if (tab == 1 && tools.isEmpty()) {
            loadingTools = true
            toolStatus = ""
            tools = runCatching { toolbox.listTools(username) }.getOrElse {
                toolStatus = it.message ?: "Unable to list toolbox items"
                emptyList()
            }
            loadingTools = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ClipboardSurface,
        contentColor = Color.White,
        scrimColor = Color(0xCC000000),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .background(ClipboardSurface)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text("Main Menu", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(
                "Connected to ${session.launch.title}",
                color = Color(0xFFB8C0D4),
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("Machines", color = Color.White) })
                FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Toolbox", color = Color.White) })
            }
            Spacer(Modifier.height(10.dp))
            if (tab == 0) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search machines") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = fieldColors,
                )
                Spacer(Modifier.height(8.dp))
                val machines = console.machines.filter { machine ->
                    query.isBlank() || listOf(machine.name, machine.os, machine.consoleUser, MachineTree.groupPath(machine).joinToString(" / "))
                        .any { it.contains(query, ignoreCase = true) }
                }.sortedWith(compareByDescending<RemoteMachine> { it.online }.thenBy { it.name.lowercase() })
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(machines, key = { it.machineID }) { machine ->
                        val current = machine.machineID == session.launch.targetID
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF1C2330), RoundedCornerShape(12.dp))
                                .clickable(enabled = machine.online && !current) { onSwitchMachine(machine) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(machine.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                                Text(
                                    listOfNotNull(
                                        MachineTree.groupPath(machine).joinToString(" / ").ifBlank { null },
                                        machine.os.ifBlank { null },
                                        if (current) "Current session" else null,
                                    ).joinToString(" · "),
                                    color = Color(0xFFB8C0D4),
                                    fontSize = 12.sp,
                                )
                            }
                            Text(
                                if (!machine.online) "Offline" else if (current) "Active" else "Connect",
                                color = if (machine.online) Color(0xFF3DDC97) else Color(0xFF7A8499),
                            )
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = toolQuery,
                    onValueChange = { toolQuery = it },
                    label = { Text("Search toolbox") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = fieldColors,
                )
                Spacer(Modifier.height(8.dp))
                if (loadingTools) {
                    CircularProgressIndicator(color = Color.White)
                }
                if (toolStatus.isNotBlank()) {
                    Text(toolStatus, color = Color(0xFFFFB4A8), fontSize = 13.sp)
                }
                val visible = tools.filter {
                    toolQuery.isBlank() || it.name.contains(toolQuery, true) || it.notes.contains(toolQuery, true)
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f, fill = false)) {
                    items(visible, key = { it.id }) { tool ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF1C2330), RoundedCornerShape(12.dp))
                                .padding(12.dp),
                        ) {
                            Text(tool.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(
                                listOf(tool.type, tool.targetOperatingSystem, tool.notes).filter { it.isNotBlank() }.joinToString(" · "),
                                color = Color(0xFFB8C0D4),
                                fontSize = 12.sp,
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    toolStatus = "Running ${tool.name}…"
                                    session.runToolboxItem(tool.toolID, tool.name) { detail ->
                                        toolStatus = detail
                                    }
                                    scope.launch {
                                        val api = runCatching {
                                            toolbox.runTool(username, tool, session.launch.targetID)
                                        }.getOrNull()
                                        if (api != null) {
                                            toolStatus = listOf(api.detail, api.output).filter { it.isNotBlank() }.joinToString("\n")
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3D7BFF), contentColor = Color.White),
                            ) {
                                Text("Run on ${session.launch.title}")
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
