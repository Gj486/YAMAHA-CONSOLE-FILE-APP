package com.yamahatool.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yamahatool.binary.*

@Composable
fun InspectorScreen(vm: InspectorViewModel = viewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val pickA = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { u -> vm.load(u, true) } }
    val pickB = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { u -> vm.load(u, false) } }
    var tab by remember { mutableIntStateOf(0) }

    Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { pickA.launch(arrayOf("*/*")) }) { Text("File A") }
            Button(onClick = { pickB.launch(arrayOf("*/*")) }) { Text("File B") }
        }
        Text("A: ${ui.a?.name ?: "—"}   B: ${ui.b?.name ?: "—"}", style = MaterialTheme.typography.bodySmall)
        ui.error?.let { Text("Error: $it", color = MaterialTheme.colorScheme.error) }
        TabRow(tab) { listOf("Header", "Strings", "Diff").forEachIndexed { i, t -> Tab(tab == i, { tab = i }, text = { Text(t) }) } }
        when (tab) { 0 -> HeaderTab(ui); 1 -> StringsTab(ui); else -> DiffTab(ui) }
    }
}

private val mono = FontFamily.Monospace

@Composable
private fun HeaderTab(ui: InspectorUi) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        listOfNotNull(ui.a?.let { "A" to it }, ui.b?.let { "B" to it }).forEach { (tag, f) ->
            val h = f.header
            Text("[$tag] ${f.name}", fontWeight = FontWeight.Bold)
            Text("size=${h.size}  CRC32=${h.crc32}  entropy=${"%.2f".format(h.entropy)} bits/byte", fontSize = 12.sp)
            Text("magic: ${h.magicHex}  \"${h.magicAscii}\"", fontFamily = mono, fontSize = 12.sp)
            if (h.sizeFieldCandidates.isNotEmpty()) Text("Possible length fields:\n" + h.sizeFieldCandidates.joinToString("\n"), fontSize = 12.sp)
            Text(h.dump, fontFamily = mono, fontSize = 10.sp)
            HorizontalDivider()
        }
        if (ui.a == null && ui.b == null) Text("Load a .CLF / .QLF / .M7C file.")
    }
}

@Composable
private fun StringsTab(ui: InspectorUi) {
    var mode by remember { mutableIntStateOf(0) }
    val list = remember(ui.a, ui.b, mode) {
        val sa = ui.a?.strings.orEmpty(); val sb = ui.b?.strings.orEmpty()
        when (mode) {
            0 -> sa; 1 -> sb
            2 -> sb.map { it.text }.toSet().let { s -> sa.filter { it.text !in s } }
            else -> sa.map { it.text }.toSet().let { s -> sb.filter { it.text !in s } }
        }
    }
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("A", "B", "Only A", "Only B").forEachIndexed { i, t -> FilterChip(mode == i, { mode = i }, { Text(t) }) }
        }
        Text("${list.size} strings", style = MaterialTheme.typography.labelSmall)
        LazyColumn {
            items(list) { Text("%06X  %-8s %s".format(it.offset, it.encoding, it.text), fontFamily = mono, fontSize = 11.sp) }
        }
    }
}

@Composable
private fun DiffTab(ui: InspectorUi) {
    val a = ui.a?.bytes; val b = ui.b?.bytes
    if (a == null || b == null) { Text("Load both files (A and B)."); return }
    var changedOnly by remember { mutableStateOf(true) }
    var sel by remember { mutableIntStateOf(-1) }
    val total = (maxOf(a.size, b.size) + HexDiff.BYTES_PER_ROW - 1) / HexDiff.BYTES_PER_ROW
    val rows = remember(ui.regions, changedOnly) { if (changedOnly) HexDiff.changedRows(ui.regions) else IntArray(total) { it } }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("${ui.regions.size} regions, ${ui.regions.sumOf { it.length }} bytes. Size A=${a.size} B=${b.size}",
                Modifier.weight(1f), fontSize = 12.sp)
            Text("Changed only"); Switch(changedOnly, { changedOnly = it })
        }
        if (sel >= 0) Card { Column(Modifier.padding(8.dp)) {
            Text("Offset 0x%X (%d)".format(sel, sel), fontWeight = FontWeight.Bold)
            HexDiff.interpret(a, b, sel).forEach {
                Text("%-8s A=%-12s B=%s".format(it.label, it.a, it.b), fontFamily = mono, fontSize = 11.sp,
                    color = if (it.a != it.b) Color(0xFFFF5252) else Color.Unspecified)
            }
        } }
        Text("Offset  | File A            | File B", fontFamily = mono, fontSize = 10.sp)
        LazyColumn(Modifier.weight(1f)) {
            items(rows.size) { n ->
                val r = rows[n]; val start = r * HexDiff.BYTES_PER_ROW
                val text = buildAnnotatedString {
                    append("%06X  ".format(start))
                    for (side in 0..1) {
                        for (i in 0 until HexDiff.BYTES_PER_ROW) {
                            val o = start + i
                            val av = a.getOrNull(o); val bv = b.getOrNull(o)
                            val v = if (side == 0) av else bv
                            val s = v?.let { "%02X".format(it.toInt() and 0xFF) } ?: "--"
                            if (av != bv) withStyle(SpanStyle(color = Color(0xFFFF5252), fontWeight = FontWeight.Bold)) { append(s) } else append(s)
                            append(' ')
                        }
                        if (side == 0) append("│ ")
                    }
                }
                Text(text, fontFamily = mono, fontSize = 10.sp, modifier = Modifier.fillMaxWidth().clickable {
                    sel = (0 until HexDiff.BYTES_PER_ROW).map { start + it }.firstOrNull { a.getOrNull(it) != b.getOrNull(it) } ?: start
                }.padding(vertical = 1.dp))
            }
        }
    }
}
