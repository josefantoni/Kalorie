package antoni.kalorie.features.addfoodsheet

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import antoni.kalorie.R
import antoni.kalorie.components.AppColors
import antoni.kalorie.components.BarcodeScannerOverlay
import antoni.kalorie.components.FoodItemFormBarcodeRow
import antoni.kalorie.components.FoodItemFormSections
import antoni.kalorie.components.PromptAlert
import antoni.kalorie.components.PromptCardAction
import antoni.kalorie.components.bottomOnly
import antoni.kalorie.components.excludingBottom
import antoni.kalorie.components.rememberScannerAccess
import antoni.kalorie.core.extensions.KeyboardDoneContainer
import antoni.kalorie.core.extensions.LocalKeyboardDoneClearance
import antoni.kalorie.core.utils.AlertItem
import antoni.kalorie.core.utils.CameraAccess
import antoni.kalorie.core.utils.isLoading
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewItemPromptContent(viewModel: AddFoodSheetViewModel, onDismiss: () -> Unit, modePicker: @Composable () -> Unit) {
    val cameraAccess by viewModel.cameraAccess.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scannerAccess = rememberScannerAccess(
        onGranted = viewModel::onNutritionLabelPromptTapped,
        onDenied = viewModel::onNutritionLabelCameraAccessDenied,
    )

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.onScenePhaseActive(scannerAccess.isAvailable())
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // MARK: - Body

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.addFood_navigationTitle_newItem)) },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = null)
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding.excludingBottom())) {
            modePicker()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(innerPadding.bottomOnly())
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                when (cameraAccess) {
                    CameraAccess.AUTHORIZED, CameraAccess.NOT_DETERMINED -> {
                        Text(
                            text = stringResource(R.string.addFood_nutritionLabel_promptBody),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Button(onClick = scannerAccess.open, modifier = Modifier.padding(top = 16.dp)) {
                            Text(stringResource(R.string.addFood_button_scanNutritionLabel))
                        }
                    }
                    CameraAccess.DENIED -> {
                        Text(
                            text = stringResource(R.string.addFood_nutritionLabel_deniedMessage),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Button(
                            onClick = {
                                context.startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                                )
                            },
                            modifier = Modifier.padding(top = 16.dp),
                        ) {
                            Text(stringResource(R.string.addFood_button_openSettings))
                        }
                    }
                }
                TextButton(onClick = viewModel::onAddManuallyTapped, modifier = Modifier.padding(top = 16.dp)) {
                    Text(stringResource(R.string.addFood_button_addManually))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewItemReviewContent(viewModel: AddFoodSheetViewModel, onBack: () -> Unit) {
    // MARK: - Properties

    val formInput by viewModel.formInput.collectAsState()
    val recognizedFields by viewModel.recognizedFields.collectAsState()
    val pendingPhotoRequest by viewModel.pendingPhotoRequest.collectAsState()
    val rejectionReason by viewModel.rejectionReasonBeingEdited.collectAsState()
    val isSubmissionConfirmationVisible by viewModel.isSubmissionConfirmationVisible.collectAsState()
    val isMissingBarcodeConfirmationVisible by viewModel.isMissingBarcodeConfirmationVisible.collectAsState()
    val isBarcodeRescanVisible by viewModel.isBarcodeRescanVisible.collectAsState()
    val rescannedBarcode by viewModel.rescannedBarcode.collectAsState()
    val state by viewModel.state.collectAsState()
    val scope = rememberCoroutineScope()
    val scannerAccess = rememberScannerAccess(
        onGranted = viewModel::onBarcodeRescanTapped,
        onDenied = { viewModel.alertItem.value = AlertItem(titleRes = R.string.addFood_camera_permissionAlert) },
    )

    LaunchedEffect(rescannedBarcode) { viewModel.onBarcodeRescanned() }

    // MARK: - Body

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.addFood_navigationTitle_newItem)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    TextButton(
                        enabled = !state.isLoading,
                        onClick = { scope.launch { viewModel.onCreateFoodItem() } },
                    ) {
                        Text(stringResource(R.string.addFood_button_add))
                    }
                },
            )
        },
    ) { innerPadding ->
        KeyboardDoneContainer(modifier = Modifier.fillMaxSize().padding(innerPadding.excludingBottom()).consumeWindowInsets(innerPadding).imePadding()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding() + LocalKeyboardDoneClearance.current),
            ) {
                rejectionReason?.let { reason ->
                    item {
                        Text(
                            text = stringResource(R.string.addFood_submission_rejectedReason, reason),
                            color = AppColors.error,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                item {
                    FoodItemFormSections(
                        formInput = formInput,
                        onFormInputChange = { viewModel.formInput.value = it },
                        highlightedFields = recognizedFields,
                        onFieldEdited = viewModel::onFormFieldEdited,
                        pendingPhotoRequest = pendingPhotoRequest,
                        onPendingPhotoRequestChange = { viewModel.pendingPhotoRequest.value = it },
                        barcodeRow = if (viewModel.isEditingSubmission) {
                            FoodItemFormBarcodeRow.Locked
                        } else {
                            FoodItemFormBarcodeRow.Editable(onScanTapped = scannerAccess.open)
                        },
                    )
                }
            }
        }
    }

    if (isBarcodeRescanVisible) {
        Dialog(
            onDismissRequest = { viewModel.isBarcodeRescanVisible.value = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
        ) {
            BarcodeScannerOverlay(
                onScannedCode = { viewModel.rescannedBarcode.value = it },
                isSearching = false,
            ) {
                viewModel.isBarcodeRescanVisible.value = false
            }
        }
    }

    if (isSubmissionConfirmationVisible) {
        PromptAlert(
            icon = Icons.Filled.Check,
            title = stringResource(R.string.addFood_submission_submitted),
            message = stringResource(R.string.addFood_submission_submittedMessage),
            primary = PromptCardAction(stringResource(R.string.common_ok), onClick = viewModel::onSubmissionConfirmationDismissed),
        )
    }

    if (isMissingBarcodeConfirmationVisible) {
        PromptAlert(
            icon = Icons.Filled.QuestionMark,
            title = stringResource(R.string.addFood_confirm_missingBarcode),
            primary = PromptCardAction(stringResource(R.string.common_button_yes)) {
                scope.launch { viewModel.onMissingBarcodeConfirmed() }
            },
            secondary = PromptCardAction(stringResource(R.string.common_button_no)) {
                viewModel.isMissingBarcodeConfirmationVisible.value = false
            },
        )
    }
}
