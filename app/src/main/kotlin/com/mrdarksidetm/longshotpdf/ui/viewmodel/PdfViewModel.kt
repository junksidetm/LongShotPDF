package com.mrdarksidetm.longshotpdf.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mrdarksidetm.longshotpdf.domain.ConversionResult
import com.mrdarksidetm.longshotpdf.domain.CropRect
import com.mrdarksidetm.longshotpdf.domain.ImageItem
import com.mrdarksidetm.longshotpdf.domain.PdfConverterEngine
import com.mrdarksidetm.longshotpdf.domain.PdfMode
import com.mrdarksidetm.longshotpdf.domain.QualityPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

enum class FlowStep { PICK, ARRANGE, EXPORT, DONE }

data class PdfUiState(
    val step: FlowStep = FlowStep.PICK,
    val items: List<ImageItem> = emptyList(),
    val thumbnails: Map<Long, Bitmap> = emptyMap(),
    val editingIndex: Int? = null,
    val documentTitle: String = defaultTitle(),
    val recommendedMode: PdfMode = PdfMode.SINGLE_PAGE,
    val mode: PdfMode = PdfMode.SINGLE_PAGE,
    val userOverrodeMode: Boolean = false,
    val quality: QualityPreset = QualityPreset.ORIGINAL,
    val isLoadingImages: Boolean = false,
    val isConverting: Boolean = false,
    val progress: Float = 0f,
    val result: ConversionResult? = null,
    val errorMessage: String? = null
) {
    companion object {
        fun defaultTitle(): String {
            val stamp = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date())
            return "LongShot_$stamp"
        }
    }
}

class PdfViewModel(application: Application) : AndroidViewModel(application) {

    private val engine = PdfConverterEngine(application)
    private val nextId = AtomicLong(1L)

    private val _uiState = MutableStateFlow(PdfUiState())
    val uiState: StateFlow<PdfUiState> = _uiState.asStateFlow()

    init {
        // Cold start cleans old temp PDFs so private storage never balloons.
        viewModelScope.launch {
            engine.cleanupTempPdfs(maxAgeMs = 0L)
        }
    }

    fun addImages(uris: List<Uri>, advanceToArrange: Boolean = true) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingImages = true, errorMessage = null) }
            val existingUris = _uiState.value.items.map { it.uri }.toSet()
            val freshUris = uris.distinct().filterNot { it in existingUris }

            val newItems = mutableListOf<ImageItem>()
            val newThumbs = mutableMapOf<Long, Bitmap>()
            for (uri in freshUris) {
                val id = nextId.getAndIncrement()
                val inspected = engine.inspectImage(id, uri) ?: continue
                newItems += inspected
                engine.loadPreviewThumbnail(inspected, maxDimPx = 640)?.let { bmp ->
                    newThumbs[id] = bmp
                }
            }

            if (newItems.isEmpty() && _uiState.value.items.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isLoadingImages = false,
                        errorMessage = "Could not read the selected image(s)."
                    )
                }
                return@launch
            }

            _uiState.update { cur ->
                val merged = cur.items + newItems
                val recommended = engine.recommendMode(merged)
                cur.copy(
                    items = merged,
                    thumbnails = cur.thumbnails + newThumbs,
                    recommendedMode = recommended,
                    mode = if (cur.userOverrodeMode) cur.mode else recommended,
                    isLoadingImages = false,
                    step = if (advanceToArrange && merged.isNotEmpty()) FlowStep.ARRANGE else cur.step,
                    errorMessage = null
                )
            }
        }
    }

    fun moveItem(fromIndex: Int, toIndex: Int) {
        _uiState.update { cur ->
            if (fromIndex !in cur.items.indices || toIndex !in cur.items.indices || fromIndex == toIndex) {
                return@update cur
            }
            val list = cur.items.toMutableList()
            val item = list.removeAt(fromIndex)
            list.add(toIndex, item)
            cur.copy(items = list)
        }
    }

    fun removeItem(id: Long) {
        _uiState.update { cur ->
            val updated = cur.items.filterNot { it.id == id }
            val newThumbs = cur.thumbnails.toMutableMap().apply {
                remove(id)?.recycle()
            }
            if (updated.isEmpty()) {
                cur.copy(
                    items = emptyList(),
                    thumbnails = newThumbs,
                    editingIndex = null,
                    step = FlowStep.PICK,
                    userOverrodeMode = false
                )
            } else {
                val recommended = engine.recommendMode(updated)
                cur.copy(
                    items = updated,
                    thumbnails = newThumbs,
                    recommendedMode = recommended,
                    mode = if (cur.userOverrodeMode) cur.mode else recommended,
                    editingIndex = cur.editingIndex?.coerceIn(0, updated.lastIndex)
                )
            }
        }
    }

    fun openEditor(index: Int) {
        if (index in _uiState.value.items.indices) {
            _uiState.update { it.copy(editingIndex = index) }
        }
    }

    fun closeEditor() {
        _uiState.update { it.copy(editingIndex = null) }
    }

    fun navigateEditor(delta: Int) {
        _uiState.update { cur ->
            val idx = cur.editingIndex ?: return@update cur
            val next = (idx + delta).coerceIn(0, (cur.items.size - 1).coerceAtLeast(0))
            cur.copy(editingIndex = next)
        }
    }

    fun rotateClockwise(id: Long) {
        updateItemEdit(id) { it.edit.rotatedClockwise() }
    }

    fun flipHorizontal(id: Long) {
        updateItemEdit(id) { it.edit.toggledFlipHorizontal() }
    }

    fun flipVertical(id: Long) {
        updateItemEdit(id) { it.edit.toggledFlipVertical() }
    }

    fun updateCrop(id: Long, crop: CropRect) {
        updateItemEdit(id) { it.edit.copy(crop = crop.clamped()) }
    }

    fun resetEdit(id: Long) {
        updateItemEdit(id) { it.edit.reset() }
    }

    private fun updateItemEdit(id: Long, transform: (ImageItem) -> com.mrdarksidetm.longshotpdf.domain.ImageEdit) {
        val current = _uiState.value.items.firstOrNull { it.id == id } ?: return
        val updatedItem = current.copy(edit = transform(current))
        _uiState.update { cur ->
            val list = cur.items.map { if (it.id == id) updatedItem else it }
            val recommended = engine.recommendMode(list)
            cur.copy(
                items = list,
                recommendedMode = recommended,
                mode = if (cur.userOverrodeMode) cur.mode else recommended
            )
        }
        viewModelScope.launch {
            engine.loadPreviewThumbnail(updatedItem, maxDimPx = 640)?.let { bmp ->
                _uiState.update { cur ->
                    // Guard against stale update if item was removed or edited again
                    val latest = cur.items.firstOrNull { it.id == id }
                    if (latest == null || latest.edit != updatedItem.edit) {
                        bmp.recycle()
                        cur
                    } else {
                        val old = cur.thumbnails[id]
                        old?.recycle()
                        cur.copy(thumbnails = cur.thumbnails + (id to bmp))
                    }
                }
            }
        }
    }

    suspend fun loadFullEditorPreview(item: ImageItem): Bitmap? {
        // Load oriented (post-rotation/flip), uncropped preview so the crop overlay matches directly
        return engine.loadPreviewThumbnail(item.copy(edit = item.edit.copy(crop = CropRect())), maxDimPx = 1080)
    }

    fun goToStep(step: FlowStep) {
        _uiState.update { it.copy(step = step, errorMessage = null) }
    }

    fun setMode(mode: PdfMode) {
        _uiState.update { it.copy(mode = mode, userOverrodeMode = true) }
    }

    fun setQuality(quality: QualityPreset) {
        _uiState.update { it.copy(quality = quality) }
    }

    fun setTitle(title: String) {
        _uiState.update { it.copy(documentTitle = title) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun generatePdf() {
        val state = _uiState.value
        if (state.items.isEmpty() || state.isConverting) return

        viewModelScope.launch {
            _uiState.update { it.copy(isConverting = true, progress = 0f, errorMessage = null) }
            val outcome = engine.convertToPdf(
                items = state.items,
                title = state.documentTitle,
                mode = state.mode,
                quality = state.quality,
                onProgress = { p ->
                    _uiState.update { it.copy(progress = p) }
                }
            )
            outcome.fold(
                onSuccess = { res ->
                    _uiState.update {
                        it.copy(
                            isConverting = false,
                            progress = 1f,
                            result = res,
                            step = FlowStep.DONE
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isConverting = false,
                            errorMessage = err.localizedMessage ?: "Failed to create PDF."
                        )
                    }
                }
            )
        }
    }

    fun startNewPdf() {
        val thumbs = _uiState.value.thumbnails.values.toList()
        thumbs.forEach { it.recycle() }
        _uiState.value = PdfUiState()
        viewModelScope.launch {
            engine.cleanupTempPdfs(maxAgeMs = 0L)
        }
    }

    override fun onCleared() {
        _uiState.value.thumbnails.values.forEach { it.recycle() }
        super.onCleared()
    }
}
