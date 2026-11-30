package antoni.kalorie.features.addfoodsheet

import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

@OptIn(ExperimentalGetImage::class)
@Composable
fun DataScannerView(onScannedCode: (String) -> Unit, isSearching: Boolean, modifier: Modifier = Modifier) {
    // MARK: - Properties

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnScannedCode by rememberUpdatedState(onScannedCode)
    val currentIsSearching by rememberUpdatedState(isSearching)
    var lastDeliveredCode by remember { mutableStateOf<String?>(null) }
    var wasSearching by remember { mutableStateOf(false) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember { BarcodeScanning.getClient() }
    val controller = remember { LifecycleCameraController(context) }

    LaunchedEffect(isSearching) {
        if (wasSearching && !isSearching) lastDeliveredCode = null
        wasSearching = isSearching
    }

    DisposableEffect(controller) {
        controller.setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
        controller.imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
        controller.setImageAnalysisAnalyzer(executor) { imageProxy ->
            val mediaImage = imageProxy.image
            if (mediaImage == null || currentIsSearching) {
                imageProxy.close()
                return@setImageAnalysisAnalyzer
            }
            val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
            scanner.process(image)
                .addOnSuccessListener { barcodes ->
                    val code = barcodes.firstNotNullOfOrNull { it.rawValue }
                    if (code != null && code != lastDeliveredCode) {
                        lastDeliveredCode = code
                        currentOnScannedCode(code)
                    }
                }
                .addOnCompleteListener { imageProxy.close() }
        }
        controller.bindToLifecycle(lifecycleOwner)
        onDispose {
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            scanner.close()
            executor.shutdown()
        }
    }

    // MARK: - Body

    AndroidView(
        modifier = modifier,
        factory = { viewContext -> PreviewView(viewContext).also { it.controller = controller } },
    )
}
