package com.yamahatool.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yamahatool.data.SafFileHandler
import com.yamahatool.data.YamahaCsv
import com.yamahatool.data.YamahaCsvDocument
import com.yamahatool.domain.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DirectionFilter { ALL, INPUT, OUTPUT }

data class EditorUiState(
    val document: YamahaCsvDocument? = null,
    val channels: List<Channel> = emptyList(),
    val originalChannels: List<Channel> = emptyList(),
    val fileName: String = "",
    val uri: Uri? = null,
    val dirty: Boolean = false,
    val profile: ConsoleProfile = ConsoleProfiles.CL_QL,
    val search: String = "",
    val filter: DirectionFilter = DirectionFilter.ALL,
    val selectedRows: Set<Int> = emptySet(),
    val validation: ValidationResult = ValidationResult(emptyList(), emptyList()),
    val snackbar: String? = null,
    val loading: Boolean = false
)

class EditorViewModel(app: Application) : AndroidViewModel(app) {
    private val handler = SafFileHandler(app)
    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    fun setProfile(p: ConsoleProfile) = _state.update { it.copy(profile = p) }

    fun load(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, snackbar = null) }
            try {
                val file = handler.readUri(uri)
                val doc = YamahaCsv.parse(file.bytes, _state.value.profile)
                val channels = doc.dataRows.mapNotNull { it.channel }
                _state.update {
                    it.copy(
                        document = doc, channels = channels, originalChannels = channels,
                        fileName = file.displayName, uri = uri, dirty = false, loading = false,
                        validation = Validation.validate(channels, it.profile)
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, snackbar = "Load failed: ${e.message}") }
            }
        }
    }

    fun save() { _state.value.uri?.let { saveAs(it) } ?: run { _state.update { it.copy(snackbar = "Save As to choose a location first") } } }

    fun saveAs(uri: Uri) {
        viewModelScope.launch {
            try {
                val doc = _state.value.document ?: return@launch
                val updated = YamahaCsv.applyEdits(doc, _state.value.channels)
                handler.writeUri(uri, updated.toBytes())
                _state.update {
                    it.copy(document = updated, originalChannels = it.channels,
                        uri = uri, dirty = false, snackbar = "Saved to ${uri.lastPathSegment}")
                }
            } catch (e: Exception) {
                _state.update { it.copy(snackbar = "Save failed: ${e.message}") }
            }
        }
    }

    fun updateChannel(rowIndex: Int, block: (Channel) -> Channel) {
        _state.update { st ->
            val list = st.channels.toMutableList()
            val idx = list.indexOfFirst { it.rowIndex == rowIndex }
            if (idx < 0) return@update st
            list[idx] = block(list[idx])
            val updated = list.toList()
            st.copy(
                channels = updated, dirty = updated != st.originalChannels,
                validation = Validation.validate(updated, st.profile)
            )
        }
    }

    fun setSearch(s: String) = _state.update { it.copy(search = s) }
    fun setFilter(f: DirectionFilter) = _state.update { it.copy(filter = f) }
    fun toggleSelect(rowIndex: Int) = _state.update {
        val s = it.selectedRows.toMutableSet()
        if (!s.add(rowIndex)) s.remove(rowIndex)
        it.copy(selectedRows = s)
    }
    fun clearSelection() = _state.update { it.copy(selectedRows = emptySet()) }
    fun setSnackbar(m: String?) = _state.update { it.copy(snackbar = m) }

    fun batchRename(pattern: String, zeroPad: Int) {
        val st = _state.value
        if (st.selectedRows.isEmpty()) return
        val targets = st.selectedRows.sorted()
        val names = BatchRename.buildNames(pattern, 1, targets.size, st.profile.maxNameLength, zeroPad)
        val list = st.channels.toMutableList()
        targets.forEachIndexed { i, rowIdx ->
            val idx = list.indexOfFirst { it.rowIndex == rowIdx }
            if (idx >= 0) list[idx] = list[idx].copy(name = names[i])
        }
        val updated = list.toList()
        _state.update {
            it.copy(
                channels = updated, dirty = true, selectedRows = emptySet(),
                validation = Validation.validate(updated, it.profile)
            )
        }
    }
}
