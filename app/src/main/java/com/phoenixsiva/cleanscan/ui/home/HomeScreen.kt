package com.phoenixsiva.cleanscan.ui.home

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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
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
import com.phoenixsiva.cleanscan.data.local.dao.DocumentSummary
import com.phoenixsiva.cleanscan.ui.components.LocalFileImage
import com.phoenixsiva.cleanscan.ui.theme.CleanScanTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Composable
fun HomeRoute(
    viewModel: HomeViewModel,
    onScanClick: () -> Unit,
    onDocumentClick: (DocumentSummary) -> Unit,
    onSingleImageImported: (copiedPath: String) -> Unit,
    onDocumentImported: (documentId: String, documentName: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val importPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importImages(
                context = context,
                uris = uris,
                onSingleImageReady = onSingleImageImported,
                onDocumentReady = onDocumentImported
            )
        }
    }

    val importErrorMsg = stringResource(R.string.import_error)
    LaunchedEffect(uiState.importError, importErrorMsg) {
        if (uiState.importError) {
            snackbarHostState.showSnackbar(importErrorMsg)
            viewModel.clearImportError()
        }
    }

    HomeScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onToggleSortOrder = viewModel::toggleSortOrder,
        onToggleViewMode = viewModel::toggleViewMode,
        onScanClick = onScanClick,
        onImportClick = { importPickerLauncher.launch(arrayOf("image/*")) },
        onDocumentClick = onDocumentClick,
        onRenameDocument = viewModel::renameDocument,
        onTogglePin = viewModel::togglePin,
        onDeleteDocument = { documentId: String -> viewModel.deleteDocument(context, documentId) },
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onToggleSortOrder: () -> Unit,
    onToggleViewMode: () -> Unit,
    onScanClick: () -> Unit,
    onImportClick: () -> Unit,
    onDocumentClick: (DocumentSummary) -> Unit,
    onRenameDocument: (documentId: String, newName: String) -> Unit,
    onTogglePin: (DocumentSummary) -> Unit,
    onDeleteDocument: (documentId: String) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
) {
    val spacing = CleanScanTheme.spacing
    val radius = CleanScanTheme.radius

    var pendingRename by remember { mutableStateOf<DocumentSummary?>(null) }
    var pendingDelete by remember { mutableStateOf<DocumentSummary?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                actions = {
                    SortToggleButton(
                        sortOrder = uiState.sortOrder,
                        onClick = onToggleSortOrder
                    )
                    IconButton(onClick = onToggleViewMode) {
                        Icon(
                            painter = painterResource(
                                if (uiState.viewMode == LibraryViewMode.LIST) {
                                    R.drawable.ic_grid_view
                                } else {
                                    R.drawable.ic_view_list
                                }
                            ),
                            contentDescription = stringResource(
                                if (uiState.viewMode == LibraryViewMode.LIST) {
                                    R.string.switch_to_grid_cd
                                } else {
                                    R.string.switch_to_list_cd
                                }
                            ),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        floatingActionButton = {
            val importCd = stringResource(R.string.import_files_action)
            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.sm + spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExtendedFloatingActionButton(
                    onClick = { if (!uiState.isImporting) onImportClick() },
                    shape = RoundedCornerShape(radius.fab),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    elevation = FloatingActionButtonDefaults.elevation(
                        defaultElevation = 3.dp,
                        pressedElevation = 6.dp
                    ),
                    modifier = Modifier.semantics { contentDescription = importCd },
                    icon = {
                        if (uiState.isImporting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_upload_file),
                                contentDescription = null
                            )
                        }
                    },
                    text = {
                        Text(
                            text = stringResource(
                                if (uiState.isImporting) {
                                    R.string.import_in_progress
                                } else {
                                    R.string.import_files_short
                                }
                            ),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                )

                ExtendedFloatingActionButton(
                    onClick = { if (!uiState.isImporting) onScanClick() },
                    shape = RoundedCornerShape(radius.fab),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    elevation = FloatingActionButtonDefaults.elevation(
                        defaultElevation = 4.dp,
                        pressedElevation = 8.dp
                    ),
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_document_scanner),
                            contentDescription = null
                        )
                    },
                    text = {
                        Text(
                            text = stringResource(R.string.scan_action),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (!uiState.isLoading && uiState.documents.isEmpty()) {
                EmptyLibraryState(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = spacing.xl)
                )
            } else if (uiState.documents.isNotEmpty()) {
                when (uiState.viewMode) {
                    LibraryViewMode.LIST -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = spacing.md,
                                end = spacing.md,
                                top = spacing.md,
                                bottom = 96.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            items(
                                items = uiState.documents,
                                key = { it.id }
                            ) { document ->
                                DocumentListCard(
                                    document = document,
                                    onClick = { onDocumentClick(document) },
                                    onRenameClick = { pendingRename = document },
                                    onTogglePinClick = { onTogglePin(document) },
                                    onDeleteClick = { pendingDelete = document }
                                )
                            }
                        }
                    }

                    LibraryViewMode.GRID -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = spacing.md,
                                end = spacing.md,
                                top = spacing.md,
                                bottom = 96.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            items(
                                items = uiState.documents,
                                key = { it.id }
                            ) { document ->
                                DocumentGridCard(
                                    document = document,
                                    onClick = { onDocumentClick(document) },
                                    onRenameClick = { pendingRename = document },
                                    onTogglePinClick = { onTogglePin(document) },
                                    onDeleteClick = { pendingDelete = document }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingRename?.let { document ->
        RenameDocumentDialog(
            initialName = document.name,
            onDismiss = { pendingRename = null },
            onConfirm = { newName ->
                onRenameDocument(document.id, newName)
                pendingRename = null
            }
        )
    }

    pendingDelete?.let { document ->
        DeleteDocumentDialog(
            documentName = document.name,
            onDismiss = { pendingDelete = null },
            onConfirm = {
                onDeleteDocument(document.id)
                pendingDelete = null
            }
        )
    }
}

@Composable
private fun SortToggleButton(
    sortOrder: SortOrder,
    onClick: () -> Unit
) {
    val spacing = CleanScanTheme.spacing
    val radius = CleanScanTheme.radius
    val label = stringResource(
        when (sortOrder) {
            SortOrder.NEWEST_FIRST -> R.string.sort_newest
            SortOrder.OLDEST_FIRST -> R.string.sort_oldest
        }
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(radius.button),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Row(
            modifier = Modifier.padding(horizontal = spacing.sm + spacing.xs, vertical = spacing.xs + 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_sort),
                contentDescription = stringResource(R.string.sort_toggle_cd),
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
private fun EmptyLibraryState(
    modifier: Modifier = Modifier
) {
    val spacing = CleanScanTheme.spacing
    val radius = CleanScanTheme.radius

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(RoundedCornerShape(radius.sheet))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_document_scanner),
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        Spacer(modifier = Modifier.height(spacing.md))
        Text(
            text = stringResource(R.string.empty_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(spacing.sm))
        Text(
            text = stringResource(R.string.empty_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun DocumentListCard(
    document: DocumentSummary,
    onClick: () -> Unit,
    onRenameClick: () -> Unit,
    onTogglePinClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val spacing = CleanScanTheme.spacing
    val radius = CleanScanTheme.radius

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(radius.card),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.sm + spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Thumbnail preview
            Box(
                modifier = Modifier
                    .size(width = 52.dp, height = 68.dp)
                    .clip(RoundedCornerShape(radius.card - 4.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                LocalFileImage(
                    path = document.thumbnailPath,
                    maxDimension = 256,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    fallback = {
                        Icon(
                            painter = painterResource(R.drawable.ic_document),
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
            }

            Spacer(modifier = Modifier.width(spacing.md))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    if (document.pinned) {
                        Icon(
                            painter = painterResource(R.drawable.ic_pin),
                            contentDescription = stringResource(R.string.document_pinned_cd),
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = document.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = formatDocumentMeta(
                        timestampMillis = document.updatedAt,
                        pageCountLabel = pluralStringResource(
                            R.plurals.page_count,
                            document.pageCount,
                            document.pageCount
                        )
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            DocumentOverflowMenu(
                document = document,
                onExportClick = onClick,
                onRenameClick = onRenameClick,
                onTogglePinClick = onTogglePinClick,
                onDeleteClick = onDeleteClick
            )
        }
    }
}

@Composable
private fun DocumentGridCard(
    document: DocumentSummary,
    onClick: () -> Unit,
    onRenameClick: () -> Unit,
    onTogglePinClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val spacing = CleanScanTheme.spacing
    val radius = CleanScanTheme.radius

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(radius.card),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.85f)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                LocalFileImage(
                    path = document.thumbnailPath,
                    maxDimension = 384,
                    contentDescription = null,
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
                                modifier = Modifier.size(44.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )

                if (document.pinned) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(spacing.sm)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(spacing.xs)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_pin),
                            contentDescription = stringResource(R.string.document_pinned_cd),
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(spacing.sm)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
                        .padding(horizontal = spacing.sm, vertical = 2.dp)
                ) {
                    Text(
                        text = pluralStringResource(
                            R.plurals.page_count,
                            document.pageCount,
                            document.pageCount
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = spacing.sm + spacing.xs, top = spacing.sm, bottom = spacing.sm, end = spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = document.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = formatDate(document.updatedAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                DocumentOverflowMenu(
                    document = document,
                    onExportClick = onClick,
                    onRenameClick = onRenameClick,
                    onTogglePinClick = onTogglePinClick,
                    onDeleteClick = onDeleteClick
                )
            }
        }
    }
}

@Composable
private fun DocumentOverflowMenu(
    document: DocumentSummary,
    onExportClick: () -> Unit,
    onRenameClick: () -> Unit,
    onTogglePinClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                painter = painterResource(R.drawable.ic_more_vert),
                contentDescription = stringResource(R.string.document_options_cd, document.name),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_export_pdf)) },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_pdf),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                },
                onClick = {
                    expanded = false
                    onExportClick()
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_rename)) },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_edit),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                },
                onClick = {
                    expanded = false
                    onRenameClick()
                }
            )
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(
                            if (document.pinned) R.string.action_unpin else R.string.action_pin
                        )
                    )
                },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_pin),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                },
                onClick = {
                    expanded = false
                    onTogglePinClick()
                }
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                onClick = {
                    expanded = false
                    onDeleteClick()
                }
            )
        }
    }
}

@Composable
private fun RenameDocumentDialog(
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

@Composable
private fun DeleteDocumentDialog(
    documentName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val radius = CleanScanTheme.radius

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(radius.sheet),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = stringResource(R.string.delete_dialog_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Text(
                text = stringResource(R.string.delete_dialog_message, documentName),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.action_delete),
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

private fun formatDocumentMeta(timestampMillis: Long, pageCountLabel: String): String {
    return "${formatDate(timestampMillis)} · $pageCountLabel"
}

private fun formatDate(timestampMillis: Long): String {
    val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        .withLocale(Locale.getDefault())
    return Instant.ofEpochMilli(timestampMillis)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
        .format(formatter)
}

private val previewDocuments = listOf(
    DocumentSummary(
        id = "1",
        folderId = null,
        name = "Electricity Bill — Dec",
        pinned = true,
        createdAt = 1798500000000L,
        updatedAt = 1798500000000L,
        pageCount = 2,
        thumbnailPath = null
    ),
    DocumentSummary(
        id = "2",
        folderId = null,
        name = "Lease Agreement",
        pinned = false,
        createdAt = 1798200000000L,
        updatedAt = 1798300000000L,
        pageCount = 8,
        thumbnailPath = null
    ),
    DocumentSummary(
        id = "3",
        folderId = null,
        name = "Receipt - Hardware Store",
        pinned = false,
        createdAt = 1797900000000L,
        updatedAt = 1797900000000L,
        pageCount = 1,
        thumbnailPath = null
    )
)

@Preview(showBackground = true)
@Composable
private fun HomeScreenEmptyPreview() {
    CleanScanTheme {
        HomeScreen(
            uiState = HomeUiState(documents = emptyList(), isLoading = false),
            onToggleSortOrder = {},
            onToggleViewMode = {},
            onScanClick = {},
            onImportClick = {},
            onDocumentClick = {},
            onRenameDocument = { _, _ -> },
            onTogglePin = {},
            onDeleteDocument = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenListPreview() {
    CleanScanTheme {
        HomeScreen(
            uiState = HomeUiState(
                documents = previewDocuments,
                sortOrder = SortOrder.NEWEST_FIRST,
                viewMode = LibraryViewMode.LIST,
                isLoading = false
            ),
            onToggleSortOrder = {},
            onToggleViewMode = {},
            onScanClick = {},
            onImportClick = {},
            onDocumentClick = {},
            onRenameDocument = { _, _ -> },
            onTogglePin = {},
            onDeleteDocument = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenGridDarkPreview() {
    CleanScanTheme(darkTheme = true) {
        HomeScreen(
            uiState = HomeUiState(
                documents = previewDocuments,
                sortOrder = SortOrder.OLDEST_FIRST,
                viewMode = LibraryViewMode.GRID,
                isLoading = false
            ),
            onToggleSortOrder = {},
            onToggleViewMode = {},
            onScanClick = {},
            onImportClick = {},
            onDocumentClick = {},
            onRenameDocument = { _, _ -> },
            onTogglePin = {},
            onDeleteDocument = {}
        )
    }
}
