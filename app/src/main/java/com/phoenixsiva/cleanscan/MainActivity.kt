package com.phoenixsiva.cleanscan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider
import com.phoenixsiva.cleanscan.data.local.CleanScanDatabase
import com.phoenixsiva.cleanscan.data.storage.ScanStorage
import com.phoenixsiva.cleanscan.ui.camera.CameraCaptureScreen
import com.phoenixsiva.cleanscan.ui.crop.CropEnhanceRoute
import com.phoenixsiva.cleanscan.ui.crop.CropEnhanceViewModel
import com.phoenixsiva.cleanscan.ui.export.DocumentExportRoute
import com.phoenixsiva.cleanscan.ui.export.DocumentExportViewModel
import com.phoenixsiva.cleanscan.ui.home.HomeRoute
import com.phoenixsiva.cleanscan.ui.home.HomeViewModel
import com.phoenixsiva.cleanscan.ui.theme.CleanScanTheme

private const val ROUTE_HOME = "home"
private const val ROUTE_CAMERA = "camera"
private const val ROUTE_CROP = "crop"
private const val ROUTE_EXPORT = "export"

private const val CROP_SOURCE_CAMERA = "camera"
private const val CROP_SOURCE_IMPORT = "import"

class MainActivity : ComponentActivity() {

    private val database: CleanScanDatabase by lazy {
        CleanScanDatabase.getInstance(applicationContext)
    }

    private val homeViewModel: HomeViewModel by viewModels {
        HomeViewModel.factory(database.documentDao())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CleanScanTheme {
                CleanScanApp(
                    database = database,
                    homeViewModel = homeViewModel,
                    activity = this
                )
            }
        }
    }
}

@Composable
private fun CleanScanApp(
    database: CleanScanDatabase,
    homeViewModel: HomeViewModel,
    activity: ComponentActivity
) {
    var currentRoute by rememberSaveable { mutableStateOf(ROUTE_HOME) }
    var activeDocumentId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeDocumentName by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCapturePath by rememberSaveable { mutableStateOf<String?>(null) }
    var cropSource by rememberSaveable { mutableStateOf(CROP_SOURCE_CAMERA) }

    when (currentRoute) {
        ROUTE_HOME -> {
            HomeRoute(
                viewModel = homeViewModel,
                onScanClick = {
                    activeDocumentId = null
                    activeDocumentName = null
                    pendingCapturePath = null
                    cropSource = CROP_SOURCE_CAMERA
                    currentRoute = ROUTE_CAMERA
                },
                onDocumentClick = { document ->
                    activeDocumentId = document.id
                    activeDocumentName = document.name
                    currentRoute = ROUTE_EXPORT
                },
                onSingleImageImported = { copiedPath ->
                    activeDocumentId = null
                    activeDocumentName = null
                    pendingCapturePath = copiedPath
                    cropSource = CROP_SOURCE_IMPORT
                    currentRoute = ROUTE_CROP
                },
                onDocumentImported = { docId, docName ->
                    activeDocumentId = docId
                    activeDocumentName = docName
                    pendingCapturePath = null
                    currentRoute = ROUTE_EXPORT
                }
            )
        }

        ROUTE_CAMERA -> {
            val navigateBackFromCamera = {
                if (activeDocumentId != null) {
                    currentRoute = ROUTE_EXPORT
                } else {
                    currentRoute = ROUTE_HOME
                }
            }
            BackHandler(onBack = navigateBackFromCamera)

            CameraCaptureScreen(
                targetDocumentName = activeDocumentName,
                onImageCaptured = { imagePath ->
                    pendingCapturePath = imagePath
                    cropSource = CROP_SOURCE_CAMERA
                    currentRoute = ROUTE_CROP
                },
                onClose = navigateBackFromCamera
            )
        }

        ROUTE_CROP -> {
            val capturePath = pendingCapturePath
            if (capturePath.isNullOrBlank()) {
                currentRoute = ROUTE_HOME
            } else {
                val isFromImport = cropSource == CROP_SOURCE_IMPORT
                val returnBack = {
                    ScanStorage.deleteFileQuietly(capturePath)
                    pendingCapturePath = null
                    currentRoute = if (isFromImport) ROUTE_HOME else ROUTE_CAMERA
                }
                BackHandler(onBack = returnBack)

                val cropViewModel = remember(capturePath, activeDocumentId) {
                    val factory = CropEnhanceViewModel.factory(
                        database = database,
                        tempImagePath = capturePath,
                        targetDocumentId = activeDocumentId
                    )
                    ViewModelProvider(activity.viewModelStore, factory)[
                        "crop_${capturePath}_${activeDocumentId.orEmpty()}",
                        CropEnhanceViewModel::class.java
                    ]
                }

                CropEnhanceRoute(
                    viewModel = cropViewModel,
                    isFromImport = isFromImport,
                    onSaved = { savedDocumentId ->
                        pendingCapturePath = null
                        activeDocumentId = savedDocumentId
                        currentRoute = ROUTE_EXPORT
                    },
                    onRetake = returnBack
                )
            }
        }

        ROUTE_EXPORT -> {
            val docId = activeDocumentId
            if (docId.isNullOrBlank()) {
                currentRoute = ROUTE_HOME
            } else {
                val returnHome = {
                    activeDocumentId = null
                    activeDocumentName = null
                    currentRoute = ROUTE_HOME
                }
                BackHandler(onBack = returnHome)

                val exportViewModel = remember(docId) {
                    val factory = DocumentExportViewModel.factory(
                        database = database,
                        documentId = docId
                    )
                    ViewModelProvider(activity.viewModelStore, factory)[
                        "export_$docId",
                        DocumentExportViewModel::class.java
                    ]
                }

                DocumentExportRoute(
                    viewModel = exportViewModel,
                    onBack = returnHome,
                    onAddPage = { targetId, targetName ->
                        activeDocumentId = targetId
                        activeDocumentName = targetName
                        pendingCapturePath = null
                        cropSource = CROP_SOURCE_CAMERA
                        currentRoute = ROUTE_CAMERA
                    }
                )
            }
        }
    }
}
