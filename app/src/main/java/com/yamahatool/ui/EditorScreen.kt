package com.yamahatool.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Power
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yamahatool.domain.Channel
import com.yamahatool.domain.ConsoleProfile
import com.yamahatool.domain.ConsoleProfiles
import com.yamahatool.domain.Direction

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun EditorScreen(vm: EditorViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.snackbar) { state.snackbar?.let { snackbar.showSnackbar(it); vm.setSnackbar(null) } }

    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::load) }
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let(vm::saveAs) }

    var showRename by remember { mutableStateOf(false) }
    var showIssues by remember { mutableStateOf(false) }
    var editingRow by remember { mutableStateOf<Int?>(null) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Editor", fontWeight = FontWeight.Bold)
                        if (state.fileName.isNotEmpty())
                            Text(state.fileName + if (state.dirty) " *" else "",
                                style = MaterialTheme.typography.labelSmall)
                    }
                },
                actions = {
                    IconButton(onClick = { openLauncher.launch(arrayOf("*/*")) }) { Icon(Icons.Default.FolderOpen, "Open") }
                    IconButton(onClick = { vm.save() }, enabled = state.document != null) { Icon(Icons.Default.Save, "Save") }
                    IconButton(onClick = { saveLauncher.launch("output.csv") }, enabled = state.document != null) { Icon(Icons.Default.SaveAs, "Save as") }
                    IconButton(onClick = { showIssues = true }, enabled = state.document != null) {
                        BadgedBox(badge = {
                            val n = state.validation.errors.size + state.validation.warnings.size
                            if (n > 0) Badge { Text(n.toString()) }
                        }) { Icon(Icons.Default.Warning, "Issues") }
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            ProfilePicker(state.profile, vm::setProfile)
            OutlinedTextField(
                value = state.search, onValueChange = vm::setSearch,
                label = { Text("Search") }, singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, null) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = state.filter == DirectionFilter.ALL, onClick = { vm.setFilter(DirectionFilter.ALL) }, label = { Text("All") })
                FilterChip(selected = state.filter == DirectionFilter.INPUT, onClick = { vm.setFilter(DirectionFilter.INPUT) }, label = { Text("Inputs") })
                FilterChip(selected = state.filter == DirectionFilter.OUTPUT, onClick = { vm.setFilter(DirectionFilter.OUTPUT) }, label = { Text("Outputs") })
                Spacer(Modifier.weight(1f))
                if (state.selectedRows.isNotEmpty())
                    TextButton(onClick = { showRename = true }) { Text("Rename (${state.selectedRows.size})") }
            }
            val visible = state.channels.filter { ch ->
                val dirOk = state.filter == DirectionFilter.ALL ||
                    (state.filter == DirectionFilter.INPUT && ch.direction == Direction.INPUT) ||
                    (state.filter == DirectionFilter.OUTPUT && ch.direction == Direction.OUTPUT)
                dirOk && (state.search.isBlank() || matchesSearch(ch, state.search))
            }
            if (visible.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(if (state.document == null) "Open a CSV to begin" else "No channels match")
                }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(visible, key = { it.rowIndex }) { ch ->
                        ChannelRow(
                            channel = ch,
                            selected = state.selectedRows.contains(ch.rowIndex),
                            onClick = { editingRow = ch.rowIndex },
                            onLongClick = { vm.toggleSelect(ch.rowIndex) }
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    if (showIssues) {
        AlertDialog(
            onDismissRequest = { showIssues = false },
            confirmButton = { TextButton(onClick = { showIssues = false }) { Text("Close") } },
            title = { Text("Issues") },
            text = {
                LazyColumn {
                    items(state.validation.errors) { e -> Text("❌ ${e.message}", color = MaterialTheme.colorScheme.error) }
                    items(state.validation.warnings) { w -> Text("⚠ ${w.message}") }
                    if (state.validation.errors.isEmpty() && state.validation.warnings.isEmpty())
                        item { Text("No issues.") }
                }
            }
        )
    }

    if (showRename) {
        RenameDialog(
            maxLen = state.profile.maxNameLength,
            onDismiss = { showRename = false },
            onConfirm = { pattern, pad -> vm.batchRename(pattern, pad); showRename = false }
        )
    }

    editingRow?.let { row ->
        state.channels.firstOrNull { it.rowIndex == row }?.let { ch ->
            ChannelEditorDialog(
                channel = ch, profile = state.profile,
                onDismiss = { editingRow = null },
                onCommit = { edited -> vm.updateChannel(row) { edited }; editingRow = null }
            )
        }
    }
}

private fun matchesSearch(ch: Channel, q: String): Boolean {
    val ql = q.lowercase()
    return ch.name.lowercase().contains(ql) || ch.port.lowercase().contains(ql) ||
        ch.colour.lowercase().contains(ql) || ch.number.toString() == q
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfilePicker(current: ConsoleProfile, onPick: (ConsoleProfile) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Profile: ${current.displayName}")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ConsoleProfiles.ALL.forEach { p ->
                DropdownMenuItem(text = { Text(p.displayName) }, onClick = { onPick(p); expanded = false })
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChannelRow(ch: Channel, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(16.dp).clip(CircleShape).background(colorFor(ch.colour)))
        Spacer(Modifier.width(8.dp))
        Text("${ch.direction.name.take(3)} ${ch.number}", modifier = Modifier.width(72.dp), fontWeight = FontWeight.Medium)
        Column(Modifier.weight(1f)) {
            Text(ch.name.ifBlank { "(unnamed)" })
            Text(ch.port, style = MaterialTheme.typography.labelSmall)
        }
        if (ch.phantom) Icon(Icons.Default.Power, null, modifier = Modifier.size(16.dp))
    }
}

private fun colorFor(name: String): Color {
    val match = ConsoleProfiles.CL_QL.colourPalette.firstOrNull { it.name.equals(name, ignoreCase = true) }
    return if (match != null) Color(match.argb.toInt()) else Color.Gray
}

@Composable
private fun RenameDialog(maxLen: Int, onDismiss: () -> Unit, onConfirm: (String, Int) -> Unit) {
    var pattern by remember { mutableStateOf("Channel #") }
    var zeroPad by remember { mutableStateOf("0") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Batch Rename") },
        text = {
            Column {
                OutlinedTextField(value = pattern, onValueChange = { pattern = it }, label = { Text("Pattern") })
                Spacer(Modifier.height(8.dp))
                Text("Use \"Tom 1-4\" or \"Vox #\". Max name length: $maxLen",
                    style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = zeroPad, onValueChange = { zeroPad = it.filter { c -> c.isDigit() }.take(2) },
                    label = { Text("Zero pad (0 = none)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(pattern, zeroPad.toIntOrNull() ?: 0) }) { Text("Apply") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ChannelEditorDialog(
    channel: Channel,
    profile: ConsoleProfile,
    onDismiss: () -> Unit,
    onCommit: (Channel) -> Unit
) {
    var name by remember { mutableStateOf(channel.name) }
    var colour by remember { mutableStateOf(channel.colour) }
    var port by remember { mutableStateOf(channel.port) }
    var phantom by remember { mutableStateOf(channel.phantom) }
    var phase by remember { mutableStateOf(channel.phaseReversed) }
    var gain by remember { mutableStateOf(channel.gainDb) }
    var number by remember { mutableStateOf(channel.number.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit ${channel.direction.name}") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = number, onValueChange = { number = it.filter { c -> c.isDigit() }.take(3) }, label = { Text("Channel #") })
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.filter { c -> c.code in 32..126 }.take(profile.maxNameLength) },
                    label = { Text("Name (max ${profile.maxNameLength})") }
                )
                Spacer(Modifier.height(8.dp))
                Text("Colour", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    profile.colourPalette.forEach { c ->
                        Box(
                            Modifier.size(26.dp).clip(CircleShape)
                                .background(Color(c.argb.toInt()))
                                .clickable { colour = c.name }
                        )
                    }
                }
                Text("Selected: $colour", style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = port, onValueChange = { port = it }, label = { Text("Port / Patch") })
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = phantom, onCheckedChange = { phantom = it })
                    Spacer(Modifier.width(8.dp)); Text("+48V Phantom")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = phase, onCheckedChange = { phase = it })
                    Spacer(Modifier.width(8.dp)); Text("Phase Reverse")
                }
                Spacer(Modifier.height(8.dp))
                Text(if (gain == Float.NEGATIVE_INFINITY) "HA Gain: -inf dB" else "HA Gain: %.1f dB".format(gain))
                Slider(value = if (gain == Float.NEGATIVE_INFINITY) profile.gainMin else gain,
                    onValueChange = { gain = it }, valueRange = profile.gainMin..profile.gainMax)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onCommit(channel.copy(
                    name = name, colour = colour, port = port, phantom = phantom,
                    phaseReversed = phase, gainDb = gain, number = number.toIntOrNull() ?: channel.number
                ))
            }) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
