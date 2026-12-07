package com.yamahatool.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yamahatool.binary.*
import com.yamahatool.data.SafFileHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class FileAnalysis(
    val fileName: String,
    val bytes: ByteArray,
    val walk: WalkResult,
    val header: HeaderInfo,
    val directory: List<DirectoryEntry>,
    val dirWarnings: List<String>,
    val strings: List<ExtractedString>
)

data class InspectorUiState(
    val a: FileAnalysis? = null,
    val b: FileAnalysis? = null,
    val wholeFileDiff: DiffResult? = null,
    val blockDiff: BlockDiffResult? = null,
    val loading: Boolean = false,
    val snackbar: String? = null,
    val blockAIndex: Int = 0,
    val blockBIndex: Int = 1,
    val blockCompareCrossFile: Boolean = false
)

class InspectorViewModel(app: Application) : AndroidViewModel(app) {
    private val handler = SafFileHandler(app)
    private val _state = MutableStateFlow(InspectorUiState())
    val state: StateFlow<InspectorUiState> = _state.asStateFlow()

    fun loadA(uri: Uri) = loadInto(uri, true)
    fun loadB(uri: Uri) = loadInto(uri, false)

    private fun loadInto(uri: Uri, isA: Boolean) {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, snackbar = null) }
            try {
                val file = handler.readUri(uri)
                val analysis = withContext(Dispatchers.Default) {
                    val walk = ChunkWalker.walk(file.bytes)
                    val dirResult = ChunkWalker.parseDirectory(file.bytes, walk)
                    FileAnalysis(
                        file.displayName, file.bytes, walk,
                        BinaryInspector.header(file.bytes),
                        dirResult.entries, dirResult.warnings,
                        BinaryInspector.extractStrings(file.bytes, walk)
                    )
                }
                _state.update { if (isA) it.copy(a = analysis, loading = false) else it.copy(b = analysis, loading = false) }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, snackbar = "Load failed: ${e.message}") }
            }
        }
    }

    fun computeWholeDiff() {
        viewModelScope.launch {
            val st = _state.value
            val a = st.a ?: return@launch; val b = st.b ?: return@launch
            val diff = withContext(Dispatchers.Default) { HexDiff.diff(a.bytes, b.bytes, 3) }
            _state.update { it.copy(wholeFileDiff = diff) }
        }
    }

    fun computeBlockDiff() {
        viewModelScope.launch {
            val st = _state.value
            val a = st.a ?: return@launch
            val blocksA = a.walk.chunks.filter { it.tag == 0x03 }
            val result = withContext(Dispatchers.Default) {
                if (st.blockCompareCrossFile && st.b != null) {
                    val blocksB = st.b.walk.chunks.filter { it.tag == 0x03 }
                    val ba = blocksA.getOrNull(st.blockAIndex) ?: return@withContext null
                    val bb = blocksB.getOrNull(st.blockBIndex) ?: return@withContext null
                    BlockDiff.crossFile(ba, a.bytes, bb, st.b.bytes, 3)
                } else {
                    val ba = blocksA.getOrNull(st.blockAIndex) ?: return@withContext null
                    val bb = blocksA.getOrNull(st.blockBIndex) ?: return@withContext null
                    BlockDiff.sameFile(ba, bb, a.bytes, 3)
                }
            }
            _state.update { it.copy(blockDiff = result) }
        }
    }

    fun setBlockIndices(a: Int, b: Int, cross: Boolean) =
        _state.update { it.copy(blockAIndex = a, blockBIndex = b, blockCompareCrossFile = cross) }

    fun setSnackbar(m: String?) = _state.update { it.copy(snackbar = m) }
}
