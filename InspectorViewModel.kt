package com.yamahatool.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yamahatool.binary.*
import com.yamahatool.data.SafFileHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LoadedBin(val name: String, val bytes: ByteArray) {
    val header: HeaderInfo by lazy { BinaryInspector.header(bytes) }
    val strings: List<FoundString> by lazy { BinaryInspector.extractStrings(bytes) }
}

data class InspectorUi(
    val a: LoadedBin? = null, val b: LoadedBin? = null,
    val regions: List<DiffRegion> = emptyList(), val busy: Boolean = false, val error: String? = null
)

class InspectorViewModel(app: Application) : AndroidViewModel(app) {
    private val saf = SafFileHandler(app.contentResolver)
    private val _ui = MutableStateFlow(InspectorUi())
    val ui = _ui.asStateFlow()

    fun load(uri: Uri, isA: Boolean) = viewModelScope.launch {
        _ui.update { it.copy(busy = true, error = null) }
        try {
            val bin = withContext(Dispatchers.IO) { LoadedBin(saf.displayName(uri), saf.readBytes(uri)) }
            val s = _ui.value
            val a = if (isA) bin else s.a
            val b = if (isA) s.b else bin
            val regions = withContext(Dispatchers.Default) {
                if (a != null && b != null) HexDiff.diff(a.bytes, b.bytes) else emptyList()
            }
            _ui.update { it.copy(a = a, b = b, regions = regions, busy = false) }
        } catch (e: Exception) { _ui.update { it.copy(busy = false, error = e.message) } }
    }
}
