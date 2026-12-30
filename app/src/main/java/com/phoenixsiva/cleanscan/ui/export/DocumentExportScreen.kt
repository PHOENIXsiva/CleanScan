package com.phoenixsiva.cleanscan.ui.export

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.phoenixsiva.cleanscan.R
import com.phoenixsiva.cleanscan.data.local.entity.PageEntity
import com.phoenixsiva.cleanscan.data.storage.PdfPageSize
import com.phoenixsiva.cleanscan.data.storage.PdfQuality
import com.phoenixsiva.cleanscan.data.storage.ScanStorage
import com.phoenixsiva.cleanscan.ui.components.LocalFileImage
import com.phoenixsiva.cleanscan.ui.theme.CleanScanTheme
import java.io.File

@Composable
fun DocumentExportRoute(
    viewModel: DocumentExportViewModel,
    onBack: () -> Unit,
    onAddPage: (documentId: String, documentName: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            viewModel.savePdfToUri(context, uri)
        }
    }

    val savedMsg = stringResource(R.string.export_saved_success)
    val errorMsg = stringResource(R.string.export_error)
    val reorderErrorMsg = stringResource(R.string.export_reorder_error)
    val noPagesMsg = stringResource(R.string.export_no_pages)
    val noShareAppMsg = stringResource(R.string.export_no_share_app)
    val shareChooserTitle = stringResource(R.string.export_share_chooser_title)

    LaunchedEffect(uiState.message) {
        val messageText = when (uiState.message) {
            ExportMessage.SAVED_TO_DEVICE -> savedMsg
            ExportMessage.EXPORT_ERROR -> errorMsg
            ExportMessage.REORDER_ERROR -> reorderErrorMsg
            ExportMessage.NO_PAGES -> noPagesMsg
            ExportMessage.NO_SHARE_APP -> noShareAppMsg
            null -> null
        }
        if (messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            viewModel.clearMessage()
        }
    }

    DocumentExportScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onBackClick = onBack,
        onAddPageClick = { onAddPage(uiState.documentId, uiState.documentName) },
        onRenameDocument = viewModel::renameDocument,
        onMovePageLeft = { index -> viewModel.movePage(index, direction = -1) },
        onMovePageRight = { index -> viewModel.movePage(index, direction = 1) },
        onDeletePage = { page ->
            viewModel.deletePage(
                context = context,
                page = page,
                onDocumentDeleted = onBack
            )
        },
        onPageSizeSelect = viewModel::selectPageSize,
        onQualitySelect = viewModel::selectQuality,
        onSharePdfClick = {
            viewModel.exportAndSharePdf(context) { shareIntent ->
                val chooser = Intent.createChooser(shareIntent, shareChooserTitle)
                try {
                    context.startActivity(chooser)
                } catch (_: ActivityNotFoundException) {
                    viewModel.reportNoShareApp()
                }
            }
        },
        onSavePdfToDeviceClick = {
            val fileName = "${ScanStorage.sanitizeFileName(uiState.documentName)}.pdf"
            savePdfLauncher.launch(fileName)
        },
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentExportScreen(
    uiState: DocumentExportUiState,
    onBackClick: () -> Unit,
    onAddPageClick: () -> Unit,
    onRenameDocument: (String) -> Unit,
    onMovePageLeft: (index: Int) -> Unit,
    onMovePageRight: (index: Int) -> Unit,
    onDeletePage: (PageEntity) -> Unit,
    onPageSizeSelect: (PdfPageSize) -> Unit,
    onQualitySelect: (PdfQuality) -> Unit,
    onSharePdfClick: () -> Unit,
    onSavePdfToDeviceClick: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
) {
    val spacing = CleanScanTheme.spacing
    val radius = CleanScanTheme.radius

    var showRenameDialog by remember { mutableStateOf(false) }
    var pendingDeletePage by remember { mutableStateOf<Pair<Int, PageEntity>?>(null) }

    val titleText = uiState.documentName.ifBlank { stringResource(R.string.export_default_title) }
    val controlsEnabled = !uiState.isExporting && !uiState.isReordering

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (uiState.pages.isNotEmpty()) {
                            Text(
                                text = pluralStringResource(
                                    R.plurals.page_count,
                                    uiState.pages.size,
                                    uiState.pages.size
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.action_back_cd)
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showRenameDialog = true }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_edit),
                            contentDescription = stringResource(R.string.export_rename_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onAddPageClick,
                        enabled = controlsEnabled
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_add),
                            contentDescription = stringResource(R.string.export_add_page),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(vertical = spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.lg)
        ) {
            if (!uiState.isLoading && uiState.pages.isEmpty()) {
                EmptyDocumentPages(
                    onAddPageClick = onAddPageClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.xl, vertical = spacing.lg)
                )
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = spacing.md),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm + spacing.xs)
                ) {
                    itemsIndexed(
                        items = uiState.pages,
                        key = { _, page -> page.id }
                    ) { index, page ->
                        ExportPageCard(
                            pageNumber = index + 1,
                            page = page,
                            canMoveLeft = controlsEnabled && index > 0,
                            canMoveRight = controlsEnabled && index < uiState.pages.lastIndex,
                            deleteEnabled = controlsEnabled,
                            onMoveLeftClick = { onMovePageLeft(index) },
                            onMoveRightClick = { onMovePageRight(index) },
                            onDeleteClick = { pendingDeletePage = (index + 1) to page }
                        )
                    }
                    item(key = "add_page_card") {
                        AddPageCard(
                            enabled = controlsEnabled,
                            onClick = onAddPageClick
                        )
                    }
                }
            }

            // Export Settings Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.md),
                shape = RoundedCornerShape(radius.card),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(spacing.md),
                    verticalArrangement = Arrangement.spacedBy(spacing.md)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_pdf),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.export_section_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        Text(
                            text = stringResource(R.string.export_page_size_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            FilterChip(
                                selected = uiState.selectedPageSize == PdfPageSize.A4,
                                onClick = { onPageSizeSelect(PdfPageSize.A4) },
                                enabled = controlsEnabled,
                                label = { Text(stringResource(R.string.export_page_size_a4)) },
                                shape = RoundedCornerShape(radius.button)
                            )
                            FilterChip(
                                selected = uiState.selectedPageSize == PdfPageSize.LETTER,
                                onClick = { onPageSizeSelect(PdfPageSize.LETTER) },
                                enabled = controlsEnabled,
                                label = { Text(stringResource(R.string.export_page_size_letter)) },
                                shape = RoundedCornerShape(radius.button)
                            )
                            FilterChip(
                                selected = uiState.selectedPageSize == PdfPageSize.FIT_IMAGE,
                                onClick = { onPageSizeSelect(PdfPageSize.FIT_IMAGE) },
                                enabled = controlsEnabled,
                                label = { Text(stringResource(R.string.export_page_size_fit)) },
                                shape = RoundedCornerShape(radius.button)
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        Text(
                            text = stringResource(R.string.export_quality_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            FilterChip(
                                selected = uiState.selectedQuality == PdfQuality.STANDARD,
                                onClick = { onQualitySelect(PdfQuality.STANDARD) },
                                enabled = controlsEnabled,
                                label = { Text(stringResource(R.string.export_quality_standard)) },
                                shape = RoundedCornerShape(radius.button)
                            )
                            FilterChip(
                                selected = uiState.selectedQuality == PdfQuality.COMPACT,
                                onClick = { onQualitySelect(PdfQuality.COMPACT) },
                                enabled = controlsEnabled,
                                label = { Text(stringResource(R.string.export_quality_compact)) },
                                shape = RoundedCornerShape(radius.button)
                            )
                        }
                    }
                }
            }

            // Export Actions
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.md),
                verticalArrangement = Arrangement.spacedBy(spacing.sm + spacing.xs)
            ) {
                Button(
                    onClick = onSharePdfClick,
                    enabled = uiState.pages.isNotEmpty() && controlsEnabled,
                    shape = RoundedCornerShape(radius.button),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    if (uiState.isExporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(spacing.sm))
                        Text(
                            text = stringResource(R.string.export_generating),
                            style = MaterialTheme.typography.labelLarge
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_share),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(spacing.sm))
                        Text(
                            text = stringResource(R.string.export_share_pdf),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                OutlinedButton(
                    onClick = onSavePdfToDeviceClick,
                    enabled = uiState.pages.isNotEmpty() && controlsEnabled,
                    shape = RoundedCornerShape(radius.button),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_download),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(spacing.sm))
                    Text(
                        text = stringResource(R.string.export_save_pdf),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }

    if (showRenameDialog) {
        RenameExportDocDialog(
            initialName = uiState.documentName,
            onDismiss = { showRenameDialog = false },
            onConfirm = { newName ->
                onRenameDocument(newName)
                showRenameDialog = false
            }
        )
    }

    pendingDeletePage?.let { (pageNumber, page) ->
        val isLastPage = uiState.pages.size == 1
        AlertDialog(
            onDismissRequest = { pendingDeletePage = null },
            shape = RoundedCornerShape(radius.sheet),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = stringResource(R.string.export_delete_page_title, pageNumber),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(
                        if (isLastPage) {
                            R.string.export_delete_last_page_message
                        } else {
                            R.string.export_delete_page_message
                        }
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePage(page)
                        pendingDeletePage = null
                    }
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePage = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun ExportPageCard(
    pageNumber: Int,
    page: PageEntity,
    canMoveLeft: Boolean,
    canMoveRight: Boolean,
    deleteEnabled: Boolean,
    onMoveLeftClick: () -> Unit,
    onMoveRightClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val radius = CleanScanTheme.radius
    val spacing = CleanScanTheme.spacing
    val imagePath = page.processedPath?.takeIf { File(it).exists() } ?: page.originalPath

    Surface(
        shape = RoundedCornerShape(radius.card),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.size(width = 160.dp, height = 244.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                LocalFileImage(
                    path = imagePath,
                    maxDimension = 512,
                    contentDescription = stringResource(R.string.export_page_number, pageNumber),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    fallback = {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_document),
                                contentDescription = null,
                                modifier = Modifier.size(40.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )

                IconButton(
                    onClick = onDeleteClick,
                    enabled = deleteEnabled,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(spacing.xs)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.export_delete_page_cd, pageNumber),
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = spacing.xs, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onMoveLeftClick,
                    enabled = canMoveLeft,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_left),
                        contentDescription = stringResource(R.string.export_move_left_cd, pageNumber),
                        modifier = Modifier.size(20.dp),
                        tint = if (canMoveLeft) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        }
                    )
                }

                Text(
                    text = stringResource(R.string.export_page_number, pageNumber),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                IconButton(
                    onClick = onMoveRightClick,
                    enabled = canMoveRight,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = stringResource(R.string.export_move_right_cd, pageNumber),
                        modifier = Modifier.size(20.dp),
                        tint = if (canMoveRight) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AddPageCard(
    enabled: Boolean,
    onClick: () -> Unit
) {
    val radius = CleanScanTheme.radius
    val spacing = CleanScanTheme.spacing

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(radius.card),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier.size(width = 132.dp, height = 244.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(modifier = Modifier.height(spacing.sm))
            Text(
                text = stringResource(R.string.export_add_page),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun EmptyDocumentPages(
    onAddPageClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = CleanScanTheme.spacing
    val radius = CleanScanTheme.radius

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.export_empty_doc_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(spacing.xs))
        Text(
            text = stringResource(R.string.export_empty_doc_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(spacing.md))
        Button(
            onClick = onAddPageClick,
            shape = RoundedCornerShape(radius.button)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_camera),
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(spacing.sm))
            Text(stringResource(R.string.export_add_page))
        }
    }
}

@Composable
private fun RenameExportDocDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(initialName) { mutableStateOf(initialName) }
    val radius = CleanScanTheme.radius

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(radius.sheet),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = stringResource(R.string.rename_dialog_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text(stringResource(R.string.rename_field_label)) },
                shape = RoundedCornerShape(radius.button),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text) },
                enabled = text.isNotBlank()
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
private fun DocumentExportScreenPreview() {
    CleanScanTheme {
        DocumentExportScreen(
            uiState = DocumentExportUiState(
                documentId = "doc1",
                documentName = "Lease Agreement",
                pages = listOf(
                    PageEntity(
                        id = "p1",
                        documentId = "doc1",
                        position = 0,
                        originalPath = "",
                        createdAt = 1798500000000L
                    ),
                    PageEntity(
                        id = "p2",
                        documentId = "doc1",
                        position = 1,
                        originalPath = "",
                        createdAt = 1798500001000L
                    )
                ),
                isLoading = false
            ),
            onBackClick = {},
            onAddPageClick = {},
            onRenameDocument = {},
            onMovePageLeft = {},
            onMovePageRight = {},
            onDeletePage = {},
            onPageSizeSelect = {},
            onQualitySelect = {},
            onSharePdfClick = {},
            onSavePdfToDeviceClick = {}
        )
    }
}
