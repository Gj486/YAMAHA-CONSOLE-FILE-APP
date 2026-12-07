package com.yamahatool.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yamahatool.binary.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InspectorScreen(vm: InspectorViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.snackbar) { state.snackbar?.let { snackbar.showSnackbar(it); vm.setSnackbar(null) } }
    val openA = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::loadA) }
    val openB = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::loadB) }
    var tab by remember { mutableIntStateOf(0) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(title = { Text("Inspector", fontWeight = FontWeight.Bold) }, actions = {
                IconButton(onClick = { openA.launch(arrayOf("*/*")) }) { Icon(Icons.Default.FolderOpen, "Open A") }
                IconButton(onClick = { openB.launch(arrayOf("*/*")) }) { Icon(Icons.Default.FolderOpen, "Open B") }
            })
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Text("A: ${state.a?.fileName ?: "-"}", modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall)
            Text("B: ${state.b?.fileName ?: "-"}", modifier = Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.labelSmall)
            TabRow(selectedTabIndex = tab) {
                listOf("Header", "Chunks", "Strings", "Diff").forEachIndexed { i, label ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(label) })
                }
            }
            when (tab) {
                0 -> HeaderTab(state.a, state.b)
                1 -> ChunksTab(state.a, state.b)
                2 -> StringsTab(state.a, state.b)
                3 -> DiffTab(state, vm)
            }
        }
    }
}

@Composable
private fun HeaderTab(a: FileAnalysis?, b: FileAnalysis?) {
    LazyColumn(Modifier.fillMaxSize().padding(8.dp)) {
        item { Text("A", fontWeight = FontWeight.Bold) }
        a?.let { item { HeaderInfoBlock(it.header) } } ?: item { Text("(not loaded)") }
        item { Spacer(Modifier.height(12.dp)) }
        item { Text("B", fontWeight = FontWeight.Bold) }
        b?.let { item { HeaderInfoBlock(it.header) } } ?: item { Text("(not loaded)") }
    }
}

@Composable
private fun HeaderInfoBlock(h: HeaderInfo) {
    SelectionContainer {
        Column {
            Text("Size: ${h.fileSize}")
            Text("Magic: ${h.magicHex}")
            Text("ASCII: ${h.magicAscii}")
            Text("CRC32: ${"%08X".format(h.crc32)}")
            Text("Entropy: %.3f bits/byte".format(h.entropy))
            Text("u32 candidates:", fontWeight = FontWeight.Medium)
            h.u32Candidates.forEach { (off, d) -> Text("  @0x${off.toString(16)} $d", fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
            Text("Dump:", fontWeight = FontWeight.Medium)
            Text(h.dump, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
        }
    }
}

@Composable
private fun ChunksTab(a: FileAnalysis?, b: FileAnalysis?) {
    LazyColumn(Modifier.fillMaxSize().padding(8.dp)) {
        item { Text("A: ${a?.walk?.chunks?.size ?: 0} chunks, ${a?.unparsedOrEmpty() ?: 0} unparsed regions", fontWeight = FontWeight.Bold) }
        a?.walk?.chunks?.forEach { c ->
            item { Text("0x${c.offset.toString(16)} tag=0x${"%02X".format(c.tag)} len=${c.length} end=0x${c.endOffset.toString(16)}",
                fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
        }
        item { Text("Warnings A:", fontWeight = FontWeight.Bold) }
        a?.walk?.warnings?.forEach { w -> item { Text("⚠ $w", fontSize = 11.sp) } }
        a?.dirWarnings?.forEach { w -> item { Text("⚠ ${w}", fontSize = 11.sp) } }
        item { Text("Directory entries A: ${a?.directory?.size ?: 0}") }
        a?.directory?.take(20)?.forEach { e ->
            item { Text("  [${e.index}] id=${e.id} off=0x${e.offset.toString(16)} chunkStart=${e.isChunkStart}",
                fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
        }
        item { Spacer(Modifier.height(12.dp)) }
        item { Text("B: ${b?.walk?.chunks?.size ?: 0} chunks", fontWeight = FontWeight.Bold) }
        b?.walk?.chunks?.forEach { c ->
            item { Text("0x${c.offset.toString(16)} tag=0x${"%02X".format(c.tag)} len=${c.length}",
                fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
        }
    }
}

private fun FileAnalysis.unparsedOrEmpty() = walk.unparsedRegions.size

@Composable
private fun StringsTab(a: FileAnalysis?, b: FileAnalysis?) {
    val sa = a?.strings ?: emptyList()
    val sb = b?.strings ?: emptyList()
    val ka = sa.map { it.offset to it.text }.toSet()
    val kb = sb.map { it.offset to it.text }.toSet()
    val onlyA = sa.filter { (it.offset to it.text) !in kb }
    val onlyB = sb.filter { (it.offset to it.text) !in ka }
    var sub by remember { mutableIntStateOf(0) }
    Column {
        TabRow(selectedTabIndex = sub) {
            listOf("A", "B", "Only A", "Only B").forEachIndexed { i, l ->
                Tab(selected = sub == i, onClick = { sub = i }, text = { Text(l) })
            }
        }
        val list = when (sub) { 0 -> sa; 1 -> sb; 2 -> onlyA; else -> onlyB }
        LazyColumn(Modifier.fillMaxSize()) {
            items(list.size) { i ->
                val s = list[i]
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp)) {
                    Text("0x${s.offset.toString(16)}", fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.width(90.dp))
                    if (s.relativeToTag3 != null)
                        Text("(+0x${s.relativeToTag3.toString(16)})", fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.width(110.dp))
                    Text("${s.encoding}: ${s.text}", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun DiffTab(state: InspectorUiState, vm: InspectorViewModel) {
    var sub by remember { mutableIntStateOf(0) }
    var changedOnly by remember { mutableStateOf(false) }
    var interpretAt by remember { mutableStateOf<Long?>(null) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { sub = 0; vm.computeWholeDiff() }, enabled = state.a != null && state.b != null) { Text("Whole file") }
            Button(onClick = { sub = 1; vm.computeBlockDiff() }, enabled = state.a != null) { Text("Block compare") }
        }
        if (sub == 0) {
            Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = changedOnly, onCheckedChange = { changedOnly = it })
                Text("Changed rows only")
            }
            val diff = state.wholeFileDiff
            if (diff == null) Text("Tap 'Whole file' to compute.", modifier = Modifier.padding(8.dp))
            else LazyColumn(Modifier.fillMaxSize().padding(8.dp)) {
                diff.regions.forEach { r ->
                    val len = (r.end - r.start).toInt()
                    val rows = (len + 7) / 8
                    items(rows) { rowIdx ->
                        val rowStart = r.start + rowIdx * 8L
                        val rowEnd = minOf(r.end, rowStart + 8)
                        val aB = r.bytesA.copyOfRange((rowStart - r.start).toInt(), (rowEnd - r.start).toInt())
                        val bB = r.bytesB.copyOfRange((rowStart - r.start).toInt(), (rowEnd - r.start).toInt())
                        Row(Modifier.fillMaxWidth().clickable { interpretAt = rowStart }.padding(vertical = 2.dp)) {
                            Text("0x${rowStart.toString(16).padStart(8, '0')}", fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.width(90.dp))
                            Text(hexRow(aB, bB, true), fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = Color.Red)
                            Text(hexRow(aB, bB, false), fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = Color.Red)
                        }
                    }
                }
                diff.tails.forEach { t ->
                    item { Text("Tail ${t.side}: ${t.bytes.size} bytes at 0x${t.start.toString(16)}", color = MaterialTheme.colorScheme.error) }
                }
            }
        } else {
            BlockCompareControls(state, vm)
            val bd = state.blockDiff
            if (bd == null) Text("Tap 'Block compare' to compute.", modifier = Modifier.padding(8.dp))
            else LazyColumn(Modifier.fillMaxSize().padding(8.dp)) {
                bd.regions.forEach { r ->
                    val len = (r.relEnd - r.relStart).toInt()
                    val rows = (len + 7) / 8
                    items(rows) { rowIdx ->
                        val relStart = r.relStart + rowIdx * 8L
                        val relEnd = minOf(r.relEnd, relStart + 8)
                        val aB = r.bytesA.copyOfRange((relStart - r.relStart).toInt(), (relEnd - r.relStart).toInt())
                        val bB = r.bytesB.copyOfRange((relStart - r.relStart).toInt(), (relEnd - r.relStart).toInt())
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text("rel 0x${relStart.toString(16).padStart(8,'0')}", fontFamily = FontFamily.Monospace, fontSize = 10.sp, modifier = Modifier.width(120.dp))
                            Text("A 0x${(r.absA + (relStart - r.relStart)).toString(16).padStart(8,'0')}", fontFamily = FontFamily.Monospace, fontSize = 10.sp, modifier = Modifier.width(120.dp))
                            Text(hexRow(aB, bB, true), fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = Color.Red)
                            Text(hexRow(aB, bB, false), fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = Color.Red)
                        }
                    }
                }
                bd.tailA?.let { t -> item { Text("Tail A: ${t.bytes.size} bytes at 0x${t.start.toString(16)}") } }
                bd.tailB?.let { t -> item { Text("Tail B: ${t.bytes.size} bytes at 0x${t.start.toString(16)}") } }
            }
        }
        interpretAt?.let { off ->
            state.a?.let { fa ->
                val interpreted = HexDiff.interpret(fa.bytes, off)
                if (interpreted.isNotEmpty()) {
                    Card(Modifier.fillMaxWidth().padding(8.dp)) {
                        Column(Modifier.padding(8.dp)) {
                            Text("Interpret @ 0x${off.toString(16)}", fontWeight = FontWeight.Bold)
                            interpreted.forEach { (k, v) -> Text("$k = $v", fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
                            TextButton(onClick = { interpretAt = null }) { Text("Close") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BlockCompareControls(state: InspectorUiState, vm: InspectorViewModel) {
    val blocksA = state.a?.walk?.chunks?.filter { it.tag == 0x03 }.orEmpty()
    val blocksB = state.b?.walk?.chunks?.filter { it.tag == 0x03 }.orEmpty()
    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("A idx:", fontSize = 11.sp)
        OutlinedTextField(
            value = state.blockAIndex.toString(),
            onValueChange = { vm.setBlockIndices(it.toIntOrNull() ?: 0, state.blockBIndex, state.blockCompareCrossFile) },
            modifier = Modifier.width(70.dp), singleLine = true
        )
        Spacer(Modifier.width(8.dp))
        Text("B idx:", fontSize = 11.sp)
        OutlinedTextField(
            value = state.blockBIndex.toString(),
            onValueChange = { vm.setBlockIndices(state.blockAIndex, it.toIntOrNull() ?: 0, state.blockCompareCrossFile) },
            modifier = Modifier.width(70.dp), singleLine = true
        )
        Spacer(Modifier.width(8.dp))
        Checkbox(checked = state.blockCompareCrossFile, onCheckedChange = { vm.setBlockIndices(state.blockAIndex, state.blockBIndex, it) })
        Text("Cross-file", fontSize = 11.sp)
    }
    Text("A has ${blocksA.size} tag-3 blocks; B has ${blocksB.size}",
        fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp))
}

private fun hexRow(a: ByteArray, b: ByteArray, isA: Boolean): String {
    val sb = StringBuilder()
    for (i in a.indices) {
        val v = if (isA) a[i].toInt() and 0xFF else b[i].toInt() and 0xFF
        sb.append("%02X ".format(v))
    }
    return sb.toString()
}
