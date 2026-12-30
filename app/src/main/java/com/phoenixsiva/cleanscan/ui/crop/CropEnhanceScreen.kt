package com.phoenixsiva.cleanscan.ui.crop

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.phoenixsiva.cleanscan.R
import com.phoenixsiva.cleanscan.data.storage.CropPoints
import com.phoenixsiva.cleanscan.data.storage.NormalizedPoint
import com.phoenixsiva.cleanscan.data.storage.ScanFilter
import com.phoenixsiva.cleanscan.ui.theme.CameraColors
import com.phoenixsiva.cleanscan.ui.theme.CleanScanTheme
import kotlin.math.hypot
import kotlin.math.min

@Composable
fun CropEnhanceRoute(
    viewModel: CropEnhanceViewModel,
    onSaved: (documentId: String) -> Unit,
    onRetake: () -> Unit,
    modifier: Modifier = Modifier,
    isFromImport: Boolean = false
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val saveErrorMessage = stringResource(R.string.crop_save_error)

    LaunchedEffect(uiState.saveError, saveErrorMessage) {
        if (uiState.saveError) {
            snackbarHostState.showSnackbar(saveErrorMessage)
            viewModel.clearSaveError()
        }
    }

    CropEnhanceScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        isFromImport = isFromImport,
        onCornerChange = viewModel::updateCorner,
        onFilterSelect = viewModel::selectFilter,
        onRotateClick = viewModel::rotate90,
        onResetCropClick = viewModel::resetCrop,
        onRetakeClick = {
            viewModel.discardTempFile()
            onRetake()
        },
        onSaveClick = {
            viewModel.save(context = context, onSaved = onSaved)
        },
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CropEnhanceScreen(
    uiState: CropEnhanceUiState,
    onCornerChange: (index: Int, point: NormalizedPoint) -> Unit,
    onFilterSelect: (ScanFilter) -> Unit,
    onRotateClick: () -> Unit,
    onResetCropClick: () -> Unit,
    onRetakeClick: () -> Unit,
    onSaveClick: () -> Unit,
    modifier: Modifier = Modifier,
    isFromImport: Boolean = false,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
) {
    val spacing = CleanScanTheme.spacing
    val radius = CleanScanTheme.radius

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = CameraColors.Overlay,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.crop_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onRetakeClick,
                        enabled = !uiState.isSaving
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.action_back_cd),
                            tint = Color.White
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onResetCropClick,
                        enabled = !uiState.isLoading && !uiState.loadError && !uiState.isSaving
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_refresh),
                            contentDescription = stringResource(R.string.crop_reset_cd),
                            tint = Color.White
                        )
                    }
                    IconButton(
                        onClick = onRotateClick,
                        enabled = !uiState.isLoading && !uiState.loadError && !uiState.isSaving
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_rotate_right),
                            contentDescription = stringResource(R.string.crop_rotate_cd),
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF0F172A),
                    scrolledContainerColor = Color(0xFF0F172A)
                )
            )
        },
        bottomBar = {
            Surface(
                color = Color(0xFF0F172A),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = spacing.md, vertical = spacing.sm + spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm + spacing.xs)
                ) {
                    // Filter toggles
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm, Alignment.CenterHorizontally)
                    ) {
                        FilterOptionChip(
                            label = stringResource(R.string.filter_original),
                            selected = uiState.selectedFilter == ScanFilter.ORIGINAL,
                            enabled = !uiState.isSaving && !uiState.isLoading && !uiState.loadError,
                            onClick = { onFilterSelect(ScanFilter.ORIGINAL) }
                        )
                        FilterOptionChip(
                            label = stringResource(R.string.filter_bw),
                            selected = uiState.selectedFilter == ScanFilter.BW,
                            enabled = !uiState.isSaving && !uiState.isLoading && !uiState.loadError,
                            onClick = { onFilterSelect(ScanFilter.BW) }
                        )
                        FilterOptionChip(
                            label = stringResource(R.string.filter_enhanced),
                            selected = uiState.selectedFilter == ScanFilter.ENHANCED,
                            enabled = !uiState.isSaving && !uiState.isLoading && !uiState.loadError,
                            onClick = { onFilterSelect(ScanFilter.ENHANCED) }
                        )
                    }

                    // Bottom action buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm + spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onRetakeClick,
                            enabled = !uiState.isSaving,
                            shape = RoundedCornerShape(radius.button),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    if (isFromImport) R.string.action_cancel else R.string.crop_retake
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                        }
                        Button(
                            onClick = onSaveClick,
                            enabled = !uiState.isSaving && !uiState.isLoading && !uiState.loadError,
                            shape = RoundedCornerShape(radius.button),
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                        ) {
                            if (uiState.isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(spacing.sm))
                                Text(
                                    text = stringResource(R.string.crop_saving),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.ic_check),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(spacing.sm))
                                Text(
                                    text = stringResource(R.string.action_save),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(CameraColors.Overlay),
            contentAlignment = Alignment.Center
        ) {
            when {
                uiState.isLoading -> {
                    CircularProgressIndicator(color = CameraColors.CropLine)
                }

                uiState.loadError || uiState.previewBitmap == null -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(spacing.xl)
                    ) {
                        Text(
                            text = stringResource(R.string.crop_load_error),
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(spacing.md))
                        Button(
                            onClick = onRetakeClick,
                            shape = RoundedCornerShape(radius.button)
                        ) {
                            Text(
                                stringResource(
                                    if (isFromImport) R.string.action_cancel else R.string.crop_retake
                                )
                            )
                        }
                    }
                }

                else -> {
                    CropPreviewEditor(
                        bitmap = uiState.previewBitmap,
                        cropPoints = uiState.cropPoints,
                        filter = uiState.selectedFilter,
                        onCornerChange = onCornerChange,
                        enabled = !uiState.isSaving,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(spacing.md)
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterOptionChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge
            )
        },
        shape = RoundedCornerShape(CleanScanTheme.radius.button),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Color(0xFF1E293B),
            labelColor = Color.White.copy(alpha = 0.85f),
            selectedContainerColor = CameraColors.CropLine.copy(alpha = 0.22f),
            selectedLabelColor = CameraColors.CropLine
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = Color.White.copy(alpha = 0.2f),
            selectedBorderColor = CameraColors.CropLine
        )
    )
}

@Composable
private fun CropPreviewEditor(
    bitmap: Bitmap,
    cropPoints: CropPoints,
    filter: ScanFilter,
    onCornerChange: (index: Int, point: NormalizedPoint) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    val colorFilter = remember(filter) {
        filter.toColorMatrix()?.let { androidMatrix ->
            ColorFilter.colorMatrix(
                androidx.compose.ui.graphics.ColorMatrix(androidMatrix.array)
            )
        }
    }

    val currentCropPoints by rememberUpdatedState(cropPoints)
    val currentOnCornerChange by rememberUpdatedState(onCornerChange)
    val currentEnabled by rememberUpdatedState(enabled)

    val density = LocalDensity.current
    val touchRadiusPx = with(density) { 44.dp.toPx() }
    val handleRadiusPx = with(density) { 10.dp.toPx() }
    val lineStrokePx = with(density) { 2.5.dp.toPx() }
    val gridStrokePx = with(density) { 1.dp.toPx() }

    var activeCornerIndex by remember { mutableIntStateOf(-1) }
    var activeCornerPx by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val boxWidthPx = constraints.maxWidth.toFloat()
        val boxHeightPx = constraints.maxHeight.toFloat()

        val imageRect = remember(boxWidthPx, boxHeightPx, bitmap.width, bitmap.height) {
            if (boxWidthPx <= 0f || boxHeightPx <= 0f || bitmap.width <= 0 || bitmap.height <= 0) {
                Rect.Zero
            } else {
                val scale = min(boxWidthPx / bitmap.width.toFloat(), boxHeightPx / bitmap.height.toFloat())
                val drawW = bitmap.width * scale
                val drawH = bitmap.height * scale
                val left = (boxWidthPx - drawW) / 2f
                val top = (boxHeightPx - drawH) / 2f
                Rect(left, top, left + drawW, top + drawH)
            }
        }
        val currentImageRect by rememberUpdatedState(imageRect)

        Image(
            bitmap = imageBitmap,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            colorFilter = colorFilter,
            modifier = Modifier.fillMaxSize()
        )

        if (imageRect.width > 0f && imageRect.height > 0f) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { startOffset ->
                                if (!currentEnabled) return@detectDragGestures
                                val rect = currentImageRect
                                if (rect.width <= 0f || rect.height <= 0f) return@detectDragGestures

                                val corners = currentCropPoints.asList().map { p ->
                                    Offset(rect.left + p.x * rect.width, rect.top + p.y * rect.height)
                                }
                                var nearestIndex = -1
                                var nearestDistance = touchRadiusPx
                                corners.forEachIndexed { idx, cornerOffset ->
                                    val dist = hypot(
                                        startOffset.x - cornerOffset.x,
                                        startOffset.y - cornerOffset.y
                                    )
                                    if (dist <= nearestDistance) {
                                        nearestDistance = dist
                                        nearestIndex = idx
                                    }
                                }
                                activeCornerIndex = nearestIndex
                                if (nearestIndex >= 0) {
                                    activeCornerPx = corners[nearestIndex]
                                }
                            },
                            onDrag = { change, dragAmount ->
                                val idx = activeCornerIndex
                                val rect = currentImageRect
                                if (idx < 0 || !currentEnabled || rect.width <= 0f || rect.height <= 0f) {
                                    return@detectDragGestures
                                }
                                change.consume()

                                val nextPx = Offset(
                                    x = (activeCornerPx.x + dragAmount.x).coerceIn(rect.left, rect.right),
                                    y = (activeCornerPx.y + dragAmount.y).coerceIn(rect.top, rect.bottom)
                                )
                                activeCornerPx = nextPx

                                val normalized = NormalizedPoint(
                                    x = ((nextPx.x - rect.left) / rect.width).coerceIn(0f, 1f),
                                    y = ((nextPx.y - rect.top) / rect.height).coerceIn(0f, 1f)
                                )
                                currentOnCornerChange(idx, normalized)
                            },
                            onDragEnd = { activeCornerIndex = -1 },
                            onDragCancel = { activeCornerIndex = -1 }
                        )
                    }
            ) {
                val corners = cropPoints.asList().map { p ->
                    Offset(
                        x = imageRect.left + p.x * imageRect.width,
                        y = imageRect.top + p.y * imageRect.height
                    )
                }

                // Dim outside selected crop quad
                val maskPath = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(imageRect)
                    moveTo(corners[0].x, corners[0].y)
                    lineTo(corners[1].x, corners[1].y)
                    lineTo(corners[2].x, corners[2].y)
                    lineTo(corners[3].x, corners[3].y)
                    close()
                }
                drawPath(path = maskPath, color = Color.Black.copy(alpha = 0.5f))

                // Optional light grid while actively dragging a corner
                if (activeCornerIndex >= 0) {
                    val gridColor = CameraColors.CropLine.copy(alpha = 0.45f)
                    for (step in listOf(1f / 3f, 2f / 3f)) {
                        val topPoint = lerpOffset(corners[0], corners[1], step)
                        val bottomPoint = lerpOffset(corners[3], corners[2], step)
                        drawLine(gridColor, topPoint, bottomPoint, gridStrokePx)

                        val leftPoint = lerpOffset(corners[0], corners[3], step)
                        val rightPoint = lerpOffset(corners[1], corners[2], step)
                        drawLine(gridColor, leftPoint, rightPoint, gridStrokePx)
                    }
                }

                // Crop outline
                val outlinePath = Path().apply {
                    moveTo(corners[0].x, corners[0].y)
                    lineTo(corners[1].x, corners[1].y)
                    lineTo(corners[2].x, corners[2].y)
                    lineTo(corners[3].x, corners[3].y)
                    close()
                }
                drawPath(
                    path = outlinePath,
                    color = CameraColors.CropLine,
                    style = Stroke(width = lineStrokePx)
                )

                // Draggable corner handles
                corners.forEachIndexed { index, center ->
                    val isDraggingThis = index == activeCornerIndex
                    val r = if (isDraggingThis) handleRadiusPx * 1.25f else handleRadiusPx
                    drawCircle(
                        color = CameraColors.CropHandle,
                        radius = r,
                        center = center
                    )
                    drawCircle(
                        color = CameraColors.CropLine,
                        radius = r,
                        center = center,
                        style = Stroke(width = lineStrokePx)
                    )
                }
            }
        }
    }
}

private fun lerpOffset(start: Offset, end: Offset, fraction: Float): Offset {
    return Offset(
        x = start.x + (end.x - start.x) * fraction,
        y = start.y + (end.y - start.y) * fraction
    )
}
