package com.mrdarksidetm.longshotpdf

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrdarksidetm.longshotpdf.ui.screens.AboutScreen
import com.mrdarksidetm.longshotpdf.ui.screens.ArrangeScreen
import com.mrdarksidetm.longshotpdf.ui.screens.DoneScreen
import com.mrdarksidetm.longshotpdf.ui.screens.ExportScreen
import com.mrdarksidetm.longshotpdf.ui.screens.ImageEditorScreen
import com.mrdarksidetm.longshotpdf.ui.screens.PickScreen
import com.mrdarksidetm.longshotpdf.ui.theme.LongShotPdfTheme
import com.mrdarksidetm.longshotpdf.ui.viewmodel.FlowStep
import com.mrdarksidetm.longshotpdf.ui.viewmodel.PdfViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: PdfViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        handleIncomingIntent(intent)

        setContent {
            LongShotPdfTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                var showAbout by remember { mutableStateOf(false) }

                val editingIdx = state.editingIndex
                BackHandler(enabled = showAbout || editingIdx != null || state.step != FlowStep.PICK) {
                    when {
                        showAbout -> showAbout = false
                        editingIdx != null -> viewModel.closeEditor()
                        state.step == FlowStep.EXPORT && !state.isConverting -> viewModel.goToStep(FlowStep.ARRANGE)
                        state.step == FlowStep.ARRANGE -> viewModel.goToStep(FlowStep.PICK)
                        state.step == FlowStep.DONE -> viewModel.startNewPdf()
                    }
                }

                when {
                    showAbout -> AboutScreen(onBack = { showAbout = false })
                    editingIdx != null && editingIdx in state.items.indices -> {
                        val item = state.items[editingIdx]
                        ImageEditorScreen(
                            item = item,
                            index = editingIdx,
                            total = state.items.size,
                            loadPreview = { viewModel.loadFullEditorPreview(it) },
                            onRotate = { viewModel.rotateClockwise(item.id) },
                            onFlipH = { viewModel.flipHorizontal(item.id) },
                            onFlipV = { viewModel.flipVertical(item.id) },
                            onCropChange = { crop -> viewModel.updateCrop(item.id, crop) },
                            onReset = { viewModel.resetEdit(item.id) },
                            onPrev = { viewModel.navigateEditor(-1) },
                            onNext = { viewModel.navigateEditor(+1) },
                            onDone = { viewModel.closeEditor() }
                        )
                    }
                    state.step == FlowStep.PICK -> PickScreen(
                        isLoading = state.isLoadingImages,
                        errorMessage = state.errorMessage,
                        onImagesPicked = { viewModel.addImages(it, advanceToArrange = true) },
                        onDismissError = { viewModel.dismissError() },
                        onNavigateToAbout = { showAbout = true }
                    )
                    state.step == FlowStep.ARRANGE -> ArrangeScreen(
                        items = state.items,
                        thumbnails = state.thumbnails,
                        onAddImages = { viewModel.addImages(it, advanceToArrange = false) },
                        onMoveItem = { from, to -> viewModel.moveItem(from, to) },
                        onRemoveItem = { viewModel.removeItem(it) },
                        onQuickRotate = { viewModel.rotateClockwise(it) },
                        onOpenEditor = { viewModel.openEditor(it) },
                        onBack = { viewModel.goToStep(FlowStep.PICK) },
                        onNext = { viewModel.goToStep(FlowStep.EXPORT) }
                    )
                    state.step == FlowStep.EXPORT -> ExportScreen(
                        items = state.items,
                        documentTitle = state.documentTitle,
                        recommendedMode = state.recommendedMode,
                        selectedMode = state.mode,
                        selectedQuality = state.quality,
                        isConverting = state.isConverting,
                        progress = state.progress,
                        errorMessage = state.errorMessage,
                        onTitleChange = { viewModel.setTitle(it) },
                        onModeSelected = { viewModel.setMode(it) },
                        onQualitySelected = { viewModel.setQuality(it) },
                        onDismissError = { viewModel.dismissError() },
                        onBack = { viewModel.goToStep(FlowStep.ARRANGE) },
                        onCreatePdf = { viewModel.generatePdf() }
                    )
                    state.step == FlowStep.DONE && state.result != null -> DoneScreen(
                        result = state.result!!,
                        onCreateAnother = { viewModel.startNewPdf() }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val imageUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
                }
                if (imageUri != null) viewModel.addImages(listOf(imageUri))
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                if (!uris.isNullOrEmpty()) viewModel.addImages(uris)
            }
        }
    }
}
