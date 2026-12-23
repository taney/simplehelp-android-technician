package com.heartpressed.simplehelptech.ui.machines

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.heartpressed.simplehelptech.AppViewModel
import com.heartpressed.simplehelptech.BuildConfig
import com.heartpressed.simplehelptech.console.SupportCustomer
import com.heartpressed.simplehelptech.console.SupportSessionInfo
import com.heartpressed.simplehelptech.protocol.MachineFolder
import com.heartpressed.simplehelptech.protocol.MachineTree
import com.heartpressed.simplehelptech.protocol.RemoteMachine
import com.heartpressed.simplehelptech.ui.theme.Offline
import com.heartpressed.simplehelptech.ui.theme.Online

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MachineBrowserScreen(viewModel: AppViewModel) {
    val console by viewModel.console.state.collectAsStateWithLifecycle()
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    val listState = rememberLazyListState()
    val tree = remember(console.machines, console.query, console.onlineOnly) {
        MachineTree.build(console.machines, console.query, console.onlineOnly)
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            viewModel.console.setMachineListScrolling(scrolling)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("SimpleHelp Technician", fontWeight = FontWeight.SemiBold)
                        Text(
                            console.connectionDetail,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.console.refreshNow() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                    IconButton(onClick = viewModel::openSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                    IconButton(onClick = viewModel::logout) {
                        Icon(Icons.Default.Logout, contentDescription = "Logout")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (console.user?.canRemoteSupport == true) {
                TabRow(selectedTabIndex = console.selectedTab) {
                    Tab(selected = console.selectedTab == 0, onClick = { viewModel.console.setTab(0) }, text = { Text("Machines") })
                    Tab(selected = console.selectedTab == 1, onClick = { viewModel.console.setTab(1) }, text = { Text("Support") })
                }
            }
            if (console.selectedTab == 0 || console.user?.canRemoteSupport != true) {
                OutlinedTextField(
                    value = console.query,
                    onValueChange = viewModel.console::setQuery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text("Search machines, OS, groups") },
                    singleLine = true,
                )
                Row(
                    Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = console.onlineOnly,
                        onClick = { viewModel.console.setOnlineOnly(!console.onlineOnly) },
                        label = { Text("Online only") },
                    )
                    AssistChip(onClick = {}, label = { Text("${tree.onlineCount}/${tree.totalCount} online") })
                    if (console.isReconnecting) {
                        Text("Reconnecting…", color = MaterialTheme.colorScheme.tertiary, fontSize = 12.sp)
                    }
                }
                PullToRefreshBox(
                    isRefreshing = console.isRefreshingMachines,
                    onRefresh = { viewModel.console.refreshNow() },
                    modifier = Modifier.weight(1f),
                ) {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(tree.machines, key = { it.machineID }) { machine ->
                            MachineRow(
                                machine = machine,
                                onClick = { viewModel.openSession(machine.machineID, machine.name, machine.os) },
                                onInfo = { viewModel.openDeviceInfo(machine) },
                            )
                        }
                        tree.children.forEach { folder ->
                            item(key = "folder-${folder.path}") {
                                FolderBlock(
                                    folder = folder,
                                    depth = 0,
                                    expanded = expanded,
                                    onToggle = { path -> expanded[path] = !(expanded[path] ?: true) },
                                    onOpen = { machine -> viewModel.openSession(machine.machineID, machine.name, machine.os) },
                                    onInfo = { machine -> viewModel.openDeviceInfo(machine) },
                                )
                            }
                        }
                    }
                }
                Text(
                    "Version ${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            } else {
                SupportPane(
                    customers = console.customers,
                    sessions = console.sessions,
                    onConnect = { customer -> viewModel.openSession(customer.customerID, customer.summary, customer.os) },
                    onTerminate = { session ->
                        // fire-and-forget from UI
                    },
                )
            }
        }
    }
}

@Composable
private fun FolderBlock(
    folder: MachineFolder,
    depth: Int,
    expanded: MutableMap<String, Boolean>,
    onToggle: (String) -> Unit,
    onOpen: (RemoteMachine) -> Unit,
    onInfo: (RemoteMachine) -> Unit,
) {
    val isExpanded = expanded[folder.path] ?: true
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { onToggle(folder.path) }
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .padding(start = (depth * 12).dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.width(8.dp))
            Text(folder.name, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text("${folder.onlineCount}/${folder.totalCount}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        }
        if (isExpanded) {
            Spacer(Modifier.height(6.dp))
            folder.machines.forEach { machine ->
                Box(Modifier.padding(start = ((depth + 1) * 12).dp, bottom = 6.dp)) {
                    MachineRow(machine, onClick = { onOpen(machine) }, onInfo = { onInfo(machine) })
                }
            }
            folder.children.forEach { child ->
                FolderBlock(child, depth + 1, expanded, onToggle, onOpen, onInfo)
            }
        }
    }
}

@Composable
private fun MachineRow(machine: RemoteMachine, onClick: () -> Unit, onInfo: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (machine.online) Online else Offline),
        )
        Spacer(Modifier.width(10.dp))
        Icon(Icons.Default.Computer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(machine.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(
                    machine.os.takeIf { it.isNotBlank() },
                    machine.consoleUser.takeIf { it.isNotBlank() },
                    if (machine.inSession) "In session" else null,
                ).joinToString(" · "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(if (machine.online) "Online" else "Offline", color = if (machine.online) Online else Offline, fontSize = 12.sp)
        IconButton(onClick = onInfo) {
            Icon(Icons.Default.Info, contentDescription = "Device Information")
        }
    }
}

@Composable
private fun SupportPane(
    customers: List<SupportCustomer>,
    sessions: List<SupportSessionInfo>,
    onConnect: (SupportCustomer) -> Unit,
    onTerminate: (SupportSessionInfo) -> Unit,
) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("Waiting customers", fontWeight = FontWeight.SemiBold) }
        items(customers, key = { it.customerID }) { customer ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable { onConnect(customer) }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(customer.summary, fontWeight = FontWeight.Medium)
                    Text(customer.os, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
                Text("Connect", color = MaterialTheme.colorScheme.primary)
            }
        }
        item {
            Spacer(Modifier.height(12.dp))
            Text("Active sessions", fontWeight = FontWeight.SemiBold)
        }
        items(sessions, key = { it.sessionID }) { session ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(12.dp),
            ) {
                Text(session.customer?.summary ?: session.sessionID, modifier = Modifier.weight(1f))
                Text("Live", color = Online)
            }
        }
    }
}
