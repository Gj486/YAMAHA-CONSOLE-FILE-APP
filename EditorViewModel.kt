package com.yamahatool.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yamahatool.data.*
import com.yamahatool.domain.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class EditorUi(
    val doc: CsvDocument? = null,
    val rows: List<ChannelRow> = emptyList(),
    val fileName: String? = null,
    val sourceUri: Uri? = null,
    val profile: ConsoleProfile = ConsoleProfile.CL_QL,
    val query: String = "",
    val filter: Direction? = null,
    val selected: Set<Int> = emptySet(),
    val issues: List<Issue> = emptyList(),
    val dirty: Boolean = false,
    val busy: Boolean = false,
    val message: String? = null
)

class EditorViewModel(app: Application) : AndroidViewModel(app) {
    private val saf = SafFileHandler(app.contentResolver)
    private val _ui = MutableStateFlow(EditorUi())
    val ui: StateFlow<EditorUi> = _ui.asStateFlow()

    fun open(uri: Uri) = viewModelScope.launch {
        _ui.update { it.copy(busy = true) }
        try {
            saf.persist(uri)
            val name = saf.displayName(uri)
            val doc = YamahaCsv.parse(saf.readBytes(uri),
                if (name.contains("out", ignoreCase = true)) Direction.OUTPUT else Direction.INPUT)
            _ui.update {
                it.copy(doc = doc, rows = doc.rows, fileName = name, sourceUri = uri, selected = emptySet(),
                    dirty = false, busy = false, issues = Validator.validate(doc.rows, it.profile),
                    message = "Loaded ${doc.rows.size} rows" +
                        if (doc.warnings.isEmpty()) "" else " (${doc.warnings.size} warnings: ${doc.warnings.first()})")
            }
        } catch (e: Exception) { _ui.update { it.copy(busy = false, message = "Open failed: ${e.message}") } }
    }

    /** uri == null -> overwrite the file that was opened. */
    fun save(uri: Uri? = null) = viewModelScope.launch {
        val s = _ui.value
        val doc = s.doc ?: return@launch
        val target = uri ?: s.sourceUri ?: return@launch
        val errors = s.issues.count { it.severity == Severity.ERROR }
        if (errors > 0) { _ui.update { it.copy(message = "Fix $errors error(s) before saving") }; return@launch }
        try {
            saf.writeBytes(target, YamahaCsv.export(doc, s.rows))
            _ui.update { it.copy(dirty = false, sourceUri = target, message = "Saved") }
        } catch (e: Exception) { _ui.update { it.copy(message = "Save failed: ${e.message}") } }
    }

    private fun mutate(f: (List<ChannelRow>) -> List<ChannelRow>) = _ui.update {
        val r = f(it.rows); it.copy(rows = r, dirty = true, issues = Validator.validate(r, it.profile))
    }

    fun update(id: Int, f: (ChannelRow) -> ChannelRow) = mutate { rows -> rows.map { if (it.id == id) f(it) else it } }
    fun setQuery(q: String) = _ui.update { it.copy(query = q) }
    fun setFilter(d: Direction?) = _ui.update { it.copy(filter = d) }
    fun setProfile(p: ConsoleProfile) = _ui.update { it.copy(profile = p, issues = Validator.validate(it.rows, p)) }
    fun toggleSelect(id: Int) = _ui.update { it.copy(selected = if (id in it.selected) it.selected - id else it.selected + id) }
    fun selectAllVisible() = _ui.update { s -> s.copy(selected = filterRows(s.rows, s.query, s.filter).map { it.id }.toSet()) }
    fun clearSelection() = _ui.update { it.copy(selected = emptySet()) }
    fun consumeMessage() = _ui.update { it.copy(message = null) }

    fun selectedSorted(s: EditorUi) =
        s.rows.filter { it.id in s.selected }.sortedWith(compareBy({ it.direction }, { it.number }))

    fun batchRename(pattern: String) {
        val s = _ui.value
        val targets = selectedSorted(s)
        val names = BatchRename.generate(pattern, targets.size, s.profile.nameMaxLen)
        val map = targets.zip(names).associate { it.first.id to it.second }
        mutate { rows -> rows.map { r -> map[r.id]?.let { r.copy(name = it) } ?: r } }
        clearSelection()
    }
}
