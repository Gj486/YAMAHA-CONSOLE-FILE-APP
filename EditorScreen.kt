package com.yamahatool.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yamahatool.domain.*
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EditorScreen(vm: EditorViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::open) }
    val saveAs = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let { u -> vm.save(u) } }
    var editing by remember { mutableStateOf<Int?>(null) }
    var showBatch by remember { mutableStateOf(false) }
    var showIssues by remember { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }
    val visible = remember(ui.rows, ui.query, ui.filter) { filterRows(ui.rows, ui.query, ui.filter) }
    val issueIds = remember(ui.issues) { ui.issues.flatMap { it.rowIds }.toSet() }

    LaunchedEffect(ui.message) { ui.message?.let { snack.showSnackbar(it); vm.consumeMessage() } }

    Scaffold(snackbarHost = { SnackbarHost(snack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { open.launch(arrayOf("*/*")) }) { Text("Open CSV") }
                OutlinedButton(onClick = { vm.save() }, enabled = ui.doc != null && ui.sourceUri != null) {
                    Text(if (ui.dirty) "Save*" else "Save")
                }
                OutlinedButton(onClick = { saveAs.launch(ui.fileName ?: "channels.csv") }, enabled = ui.doc != null) { Text("Save as") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ConsoleProfile.entries.forEach {
                    FilterChip(selected = ui.profile == it, onClick = { vm.setProfile(it) }, label = { Text(it.label) })
                }
            }
            if (ui.doc == null) {
                Text(if (ui.busy) "Loading…" else "Open a Yamaha CSV from internal storage or a USB drive.",
                    Modifier.padding(16.dp))
                return@Column
            }
            OutlinedTextField(ui.query, vm::setQuery, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Search name / number / port / colour") })
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(ui.filter == null, { vm.setFilter(null) }, { Text("All") })
                FilterChip(ui.filter == Direction.INPUT, { vm.setFilter(Direction.INPUT) }, { Text("Inputs") })
                FilterChip(ui.filter == Direction.OUTPUT, { vm.setFilter(Direction.OUTPUT) }, { Text("Outputs") })
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { vm.selectAllVisible() }) { Text("Select all") }
            }
            if (ui.issues.isNotEmpty()) {
                val errs = ui.issues.count { it.severity == Severity.ERROR }
                Card(onClick = { showIssues = true }, colors = CardDefaults.cardColors(
                    containerColor = if (errs > 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer)) {
                    Text("⚠ $errs error(s), ${ui.issues.size - errs} warning(s) — tap to view", Modifier.padding(10.dp))
                }
            }
            if (ui.selected.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${ui.selected.size} selected")
                    Button(onClick = { showBatch = true }) { Text("Batch rename") }
                    TextButton(onClick = { vm.clearSelection() }) { Text("Clear") }
                }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                items(visible, key = { it.id }) { r ->
                    ChannelCard(r, r.id in ui.selected, r.id in issueIds,
                        onClick = { if (ui.selected.isNotEmpty()) vm.toggleSelect(r.id) else editing = r.id },
                        onLong = { vm.toggleSelect(r.id) })
                }
            }
        }
    }

    editing?.let { id ->
        ui.rows.firstOrNull { it.id == id }?.let { row ->
            EditDialog(row, ui.profile, onDismiss = { editing = null }, onApply = { n -> vm.update(id) { n }; editing = null })
        }
    }
    if (showBatch) BatchDialog(ui, vm, onClose = { showBatch = false })
    if (showIssues) AlertDialog(onDismissRequest = { showIssues = false }, confirmButton = {
        TextButton(onClick = { showIssues = false }) { Text("Close") }
    }, title = { Text("Validation") }, text = {
        LazyColumn { items(ui.issues) { Text((if (it.severity == Severity.ERROR) "✖ " else "• ") + it.message, Modifier.padding(vertical = 3.dp)) } }
    })
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChannelCard(r: ChannelRow, selected: Boolean, hasIssue: Boolean, onClick: () -> Unit, onLong: () -> Unit) {
    Card(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLong),
        colors = CardDefaults.cardColors(containerColor =
            if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(Color(r.color.argb)))
            Spacer(Modifier.width(8.dp))
            Text((if (r.direction == Direction.INPUT) "IN " else "OUT ") + r.number.toString().padStart(2, '0'),
                fontFamily = FontFamily.Monospace)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(r.name.ifBlank { "—" }, fontWeight = FontWeight.Bold)
                Text(r.port.toCsv().ifBlank { "Unpatched" }, style = MaterialTheme.typography.bodySmall)
            }
            if (r.direction == Direction.INPUT) Text(buildString {
                if (r.phantom) append("48V "); if (r.phaseReverse) append("Ø "); r.gainDb?.let { append("${it}dB") }
            }, style = MaterialTheme.typography.labelSmall)
            if (hasIssue) Text(" ⚠")
        }
    }
}

@Composable
fun EditDialog(row: ChannelRow, p: ConsoleProfile, onDismiss: () -> Unit, onApply: (ChannelRow) -> Unit) {
    var number by remember { mutableStateOf(row.number.toString()) }
    var name by remember { mutableStateOf(row.name) }
    var color by remember { mutableStateOf(row.color) }
    var type by remember { mutableStateOf(row.port.type) }
    var idx by remember { mutableStateOf(row.port.index.toString()) }
    var slot by remember { mutableStateOf(row.port.slot.toString()) }
    var phantom by remember { mutableStateOf(row.phantom) }
    var phase by remember { mutableStateOf(row.phaseReverse) }
    var gain by remember { mutableFloatStateOf((row.gainDb ?: 0).toFloat()) }
    var gainTouched by remember { mutableStateOf(false) }
    val numKb = KeyboardOptions(keyboardType = KeyboardType.Number)

    AlertDialog(onDismissRequest = onDismiss,
        title = { Text((if (row.direction == Direction.INPUT) "Input " else "Output ") + row.number) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(number, { number = it.filter(Char::isDigit) }, label = { Text("Channel number") },
                    keyboardOptions = numKb, singleLine = true)
                OutlinedTextField(name, { v -> name = v.filter { it.code in 32..126 }.take(p.nameMaxLen) },
                    label = { Text("Name") }, supportingText = { Text("${name.length}/${p.nameMaxLen}") }, singleLine = true)
                Text("Colour")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    YamahaColor.entries.forEach { c ->
                        Box(Modifier.size(34.dp).clip(CircleShape).background(Color(c.argb))
                            .border(if (c == color) 3.dp else 1.dp,
                                if (c == color) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                            .clickable { color = c })
                    }
                }
                Text("Patch")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PortType.entries.forEach { FilterChip(type == it, { type = it }, { Text(it.label) }) }
                }
                if (type == PortType.SLOT) OutlinedTextField(slot, { slot = it.filter(Char::isDigit) },
                    label = { Text("Slot #") }, keyboardOptions = numKb, singleLine = true)
                if (type != PortType.NONE) OutlinedTextField(idx, { idx = it.filter(Char::isDigit) },
                    label = { Text("Port / channel #") }, keyboardOptions = numKb, singleLine = true)
                if (row.direction == Direction.INPUT) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Text("+48V", Modifier.weight(1f)); Switch(phantom, { phantom = it }) }
                    Row(verticalAlignment = Alignment.CenterVertically) { Text("Phase reverse (Ø)", Modifier.weight(1f)); Switch(phase, { phase = it }) }
                    Text("HA gain: ${gain.roundToInt()} dB")
                    Slider(gain, { gain = it.roundToInt().toFloat(); gainTouched = true },
                        valueRange = p.gainMin.toFloat()..p.gainMax.toFloat())
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val port = if (type == row.port.type && idx == row.port.index.toString() && slot == row.port.slot.toString())
                    row.port else PatchPort(type, idx.toIntOrNull() ?: 0, slot.toIntOrNull() ?: 0)
                onApply(row.copy(
                    number = number.toIntOrNull() ?: row.number, name = name,
                    color = color, colorRaw = if (color == row.color) row.colorRaw else null,
                    port = port, phantom = phantom, phaseReverse = phase,
                    gainDb = if (gainTouched || row.gainDb != null) gain.roundToInt() else null))
            }) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
fun BatchDialog(ui: EditorUi, vm: EditorViewModel, onClose: () -> Unit) {
    var pattern by remember { mutableStateOf("Tom 1-4") }
    val targets = vm.selectedSorted(ui)
    val preview = BatchRename.generate(pattern, targets.size, ui.profile.nameMaxLen)
    AlertDialog(onDismissRequest = onClose, title = { Text("Batch rename") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(pattern, { pattern = it }, singleLine = true,
                    label = { Text("Pattern: \"Tom 1-4\", \"Vox #\", \"Kick\"") })
                Text("Preview (selected rows in channel order):", style = MaterialTheme.typography.labelMedium)
                LazyColumn(Modifier.heightIn(max = 200.dp)) {
                    items(targets.zip(preview)) { (r, n) -> Text("${r.direction.name.take(3)} ${r.number}: ${r.name} → $n", fontFamily = FontFamily.Monospace) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.batchRename(pattern); onClose() }) { Text("Apply") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } })
}
