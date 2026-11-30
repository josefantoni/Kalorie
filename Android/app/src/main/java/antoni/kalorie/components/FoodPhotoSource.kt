package antoni.kalorie.components

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import antoni.kalorie.R
import antoni.kalorie.core.foodphoto.FoodPhotoProcessing
import antoni.kalorie.core.foodphoto.PendingCameraCapture
import antoni.kalorie.core.foodphoto.PendingPhotoRequest
import antoni.kalorie.core.foodphoto.acceptsCameraResult
import antoni.kalorie.core.foodphoto.acceptsLibraryResult
import antoni.kalorie.core.utils.AlertItem
import antoni.kalorie.core.utils.Constants
import antoni.kalorie.core.utils.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

// MARK: - Body

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodPhotoSource(
    isPresented: Boolean,
    onDismiss: () -> Unit,
    onProcessingChange: (Boolean) -> Unit = {},
    showAction: (() -> Unit)? = null,
    pendingRequest: PendingPhotoRequest? = null,
    onPendingRequestChange: (PendingPhotoRequest?) -> Unit = {},
    onProcessed: suspend (ByteArray) -> Unit,
) {
    // MARK: - Properties

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentOnProcessed = rememberUpdatedState(onProcessed)
    val currentOnProcessingChange = rememberUpdatedState(onProcessingChange)
    var isCameraDeniedVisible by remember { mutableStateOf(false) }
    var isProcessingFailedVisible by remember { mutableStateOf(false) }
    var pendingCameraFile by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingLibraryToken by rememberSaveable { mutableStateOf<String?>(null) }
    // Never saveable: a restored flag would accept a result this instance did not request, possibly for another food.
    val capture = remember { PendingCameraCapture() }

    fun apply(readBytes: () -> ByteArray) {
        scope.launch {
            currentOnProcessingChange.value(true)
            try {
                val processed = withContext(Dispatchers.Default) { FoodPhotoProcessing.process(readBytes()) }
                currentOnProcessed.value(processed)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.error(error, Constants.LogCategory.STORAGE)
                isProcessingFailedVisible = true
            } finally {
                currentOnProcessingChange.value(false)
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { isSaved ->
        val path = pendingCameraFile
        pendingCameraFile = null
        onPendingRequestChange(null)
        capture.finishCamera(isSaved, path, isRestored = pendingRequest.acceptsCameraResult(path))?.let { file ->
            apply {
                try {
                    file.readBytes()
                } finally {
                    file.delete()
                }
            }
        }
    }
    val libraryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val token = pendingLibraryToken
        pendingLibraryToken = null
        onPendingRequestChange(null)
        val isExpected = capture.finishLibrary() || pendingRequest.acceptsLibraryResult(token)
        if (isExpected && uri != null) {
            apply { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IllegalStateException("Unreadable photo") }
        }
    }
    val scannerAccess = rememberScannerAccess(
        onGranted = {
            if (!capture.finishPermission()) return@rememberScannerAccess
            val file = capture.begin(File(context.cacheDir, Constants.CacheFolder.PHOTOS))
            pendingCameraFile = file.absolutePath
            onPendingRequestChange(PendingPhotoRequest.Camera(file.absolutePath))
            cameraLauncher.launch(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file))
        },
        onDenied = { if (capture.finishPermission()) isCameraDeniedVisible = true },
    )

    // MARK: - Sheet

    if (isPresented) {
        ModalBottomSheet(onDismissRequest = onDismiss, contentWindowInsets = { WindowInsets.safeDrawing }) {
            SheetSystemBarsAppearance()
            Column(modifier = Modifier.padding(bottom = 16.dp)) {
                if (showAction != null) {
                    SheetAction(stringResource(R.string.foodPhoto_action_show)) {
                        onDismiss()
                        showAction()
                    }
                }
                if (context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_ANY)) {
                    SheetAction(stringResource(R.string.foodPhoto_action_take)) {
                        onDismiss()
                        capture.requestPermission()
                        scannerAccess.open()
                    }
                }
                SheetAction(stringResource(R.string.foodPhoto_action_choose)) {
                    onDismiss()
                    capture.beginLibrary()
                    val token = UUID.randomUUID().toString()
                    pendingLibraryToken = token
                    onPendingRequestChange(PendingPhotoRequest.Library(token))
                    libraryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                SheetAction(stringResource(R.string.common_button_cancel), onDismiss)
            }
        }
    }
    if (isCameraDeniedVisible) {
        PromptAlert(
            icon = Icons.Filled.Warning,
            title = stringResource(R.string.addFood_camera_permissionAlert),
            primary = PromptCardAction(stringResource(R.string.addFood_button_openSettings)) {
                isCameraDeniedVisible = false
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            },
            onCancel = {
                isCameraDeniedVisible = false
            },
        )
    }
    if (isProcessingFailedVisible) {
        PromptAlert(item = AlertItem(titleRes = R.string.common_error_unknown)) {
            isProcessingFailedVisible = false
        }
    }
}

@Composable
private fun SheetAction(text: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(text) },
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}
