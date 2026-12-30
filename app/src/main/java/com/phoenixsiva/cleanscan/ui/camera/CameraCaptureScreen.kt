package com.phoenixsiva.cleanscan.ui.camera

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.phoenixsiva.cleanscan.R
import com.phoenixsiva.cleanscan.data.storage.ScanStorage
import com.phoenixsiva.cleanscan.ui.theme.CameraColors
import com.phoenixsiva.cleanscan.ui.theme.CleanScanTheme
import kotlinx.coroutines.launch

@Composable
fun CameraCaptureScreen(
    onImageCaptured: (imagePath: String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    targetDocumentName: String? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = LocalView.current

    // Keep system bar icons light over the black camera backdrop, then restore on exit
    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevLightStatus = controller?.isAppearanceLightStatusBars
        val prevLightNav = controller?.isAppearanceLightNavigationBars
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            if (prevLightStatus != null) controller.isAppearanceLightStatusBars = prevLightStatus
            if (prevLightNav != null) controller.isAppearanceLightNavigationBars = prevLightNav
        }
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasRequestedPermission by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasRequestedPermission = true
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission && !hasRequestedPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Re-check permission when returning from app settings
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permanentlyDenied = !hasCameraPermission &&
        hasRequestedPermission &&
        (context.findActivity()?.let { activity ->
            !ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.CAMERA
            )
        } ?: false)

    if (hasCameraPermission) {
        CameraCaptureContent(
            targetDocumentName = targetDocumentName,
            onImageCaptured = onImageCaptured,
            onClose = onClose,
            modifier = modifier
        )
    } else {
        CameraPermissionScreen(
            permanentlyDenied = permanentlyDenied,
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
            onOpenSettings = {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
                context.startActivity(intent)
            },
            onClose = onClose,
            modifier = modifier
        )
    }
}

@Composable
private fun CameraPermissionScreen(
    permanentlyDenied: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = CleanScanTheme.spacing
    val radius = CleanScanTheme.radius

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CameraColors.Overlay)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(spacing.sm)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = stringResource(R.string.action_close_cd),
                tint = Color.White
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(RoundedCornerShape(radius.sheet))
                    .background(Color.White.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_camera),
                    contentDescription = null,
                    modifier = Modifier.size(40.dp),
                    tint = CameraColors.CropLine
                )
            }
            Spacer(modifier = Modifier.height(spacing.lg))
            Text(
                text = stringResource(R.string.camera_permission_title),
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(spacing.sm))
            Text(
                text = stringResource(
                    if (permanentlyDenied) {
                        R.string.camera_permission_denied
                    } else {
                        R.string.camera_permission_rationale
                    }
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.78f),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(spacing.lg))
            Button(
                onClick = if (permanentlyDenied) onOpenSettings else onRequestPermission,
                shape = RoundedCornerShape(radius.button)
            ) {
                Text(
                    text = stringResource(
                        if (permanentlyDenied) {
                            R.string.camera_open_settings
                        } else {
                            R.string.camera_grant_permission
                        }
                    )
                )
            }
            Spacer(modifier = Modifier.height(spacing.sm))
            OutlinedButton(
                onClick = onClose,
                shape = RoundedCornerShape(radius.button),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f))
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun CameraCaptureContent(
    targetDocumentName: String?,
    onImageCaptured: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val spacing = CleanScanTheme.spacing
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var flashMode by rememberSaveable { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var isCapturing by remember { mutableStateOf(false) }
    var initError by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, previewView) {
        var disposed = false
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener(
            {
                if (disposed) return@addListener
                runCatching {
                    val provider = providerFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                        .setFlashMode(flashMode)
                        .build()

                    provider.unbindAll()
                    val camera = provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        capture
                    )
                    cameraProvider = provider
                    boundCamera = camera
                    imageCapture = capture
                    hasFlashUnit = camera.cameraInfo.hasFlashUnit()
                    initError = false
                }.onFailure {
                    initError = true
                }
            },
            mainExecutor
        )

        onDispose {
            disposed = true
            cameraProvider?.unbindAll()
            boundCamera = null
            imageCapture = null
        }
    }

    LaunchedEffect(flashMode, imageCapture) {
        imageCapture?.flashMode = flashMode
    }

    val flashIconRes = when (flashMode) {
        ImageCapture.FLASH_MODE_ON -> R.drawable.ic_flash_on
        ImageCapture.FLASH_MODE_AUTO -> R.drawable.ic_flash_auto
        else -> R.drawable.ic_flash_off
    }
    val flashDescription = stringResource(
        when {
            !hasFlashUnit -> R.string.camera_flash_unavailable
            flashMode == ImageCapture.FLASH_MODE_ON -> R.string.camera_flash_on
            flashMode == ImageCapture.FLASH_MODE_AUTO -> R.string.camera_flash_auto
            else -> R.string.camera_flash_off
        }
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CameraColors.Overlay)
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        DocumentFrameOverlay(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = spacing.lg, vertical = 120.dp)
        )

        if (initError) {
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(spacing.lg),
                shape = RoundedCornerShape(CleanScanTheme.radius.card),
                color = Color.Black.copy(alpha = 0.78f)
            ) {
                Text(
                    text = stringResource(R.string.camera_init_error),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(spacing.md)
                )
            }
        }

        // Top controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(Color.Black.copy(alpha = 0.35f))
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = spacing.sm, vertical = spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onClose,
                enabled = !isCapturing
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.action_close_cd),
                    tint = Color.White
                )
            }

            if (!targetDocumentName.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(CleanScanTheme.radius.button),
                    color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = stringResource(R.string.camera_adding_page_hint, targetDocumentName),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = spacing.sm + spacing.xs, vertical = spacing.xs)
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(48.dp))
            }

            IconButton(
                onClick = {
                    flashMode = when (flashMode) {
                        ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO
                        ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                        else -> ImageCapture.FLASH_MODE_OFF
                    }
                },
                enabled = hasFlashUnit && !isCapturing
            ) {
                Icon(
                    painter = painterResource(flashIconRes),
                    contentDescription = flashDescription,
                    tint = when {
                        !hasFlashUnit -> Color.White.copy(alpha = 0.35f)
                        flashMode == ImageCapture.FLASH_MODE_ON -> CameraColors.CropLine
                        flashMode == ImageCapture.FLASH_MODE_AUTO -> CameraColors.CropLine
                        else -> Color.White
                    }
                )
            }
        }

        // Bottom shutter bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(Color.Black.copy(alpha = 0.45f))
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(top = spacing.md, bottom = spacing.lg, start = spacing.md, end = spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(
                    if (isCapturing) R.string.camera_capturing else R.string.camera_frame_hint
                ),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.88f)
            )
            Spacer(modifier = Modifier.height(spacing.md))

            val shutterCd = stringResource(R.string.camera_shutter_cd)
            Surface(
                onClick = {
                    val capture = imageCapture ?: return@Surface
                    if (isCapturing) return@Surface
                    isCapturing = true

                    val tempFile = ScanStorage.createTempCaptureFile(context)
                    val outputOptions = ImageCapture.OutputFileOptions.Builder(tempFile).build()
                    capture.takePicture(
                        outputOptions,
                        mainExecutor,
                        object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                isCapturing = false
                                onImageCaptured(tempFile.absolutePath)
                            }

                            override fun onError(exception: ImageCaptureException) {
                                ScanStorage.deleteFileQuietly(tempFile.absolutePath)
                                isCapturing = false
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        context.getString(R.string.camera_capture_error)
                                    )
                                }
                            }
                        }
                    )
                },
                enabled = imageCapture != null && !isCapturing && !initError,
                shape = CircleShape,
                color = Color.Transparent,
                modifier = Modifier
                    .size(80.dp)
                    .border(width = 4.dp, color = Color.White, shape = CircleShape)
                    .padding(6.dp)
                    .semantics(mergeDescendants = true) {
                        role = Role.Button
                        contentDescription = shutterCd
                    }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(
                            if (imageCapture != null && !initError) {
                                Color.White
                            } else {
                                Color.White.copy(alpha = 0.4f)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isCapturing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 3.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 148.dp)
        )
    }
}

@Composable
private fun DocumentFrameOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cornerLen = 32.dp.toPx()
        val strokeWidth = 3.dp.toPx()
        val color = CameraColors.CropLine.copy(alpha = 0.85f)

        val w = size.width
        val h = size.height

        // Top-left
        drawLine(color, Offset(0f, 0f), Offset(cornerLen, 0f), strokeWidth, StrokeCap.Round)
        drawLine(color, Offset(0f, 0f), Offset(0f, cornerLen), strokeWidth, StrokeCap.Round)
        // Top-right
        drawLine(color, Offset(w, 0f), Offset(w - cornerLen, 0f), strokeWidth, StrokeCap.Round)
        drawLine(color, Offset(w, 0f), Offset(w, cornerLen), strokeWidth, StrokeCap.Round)
        // Bottom-left
        drawLine(color, Offset(0f, h), Offset(cornerLen, h), strokeWidth, StrokeCap.Round)
        drawLine(color, Offset(0f, h), Offset(0f, h - cornerLen), strokeWidth, StrokeCap.Round)
        // Bottom-right
        drawLine(color, Offset(w, h), Offset(w - cornerLen, h), strokeWidth, StrokeCap.Round)
        drawLine(color, Offset(w, h), Offset(w, h - cornerLen), strokeWidth, StrokeCap.Round)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
