package antoni.kalorie.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import antoni.kalorie.R
import antoni.kalorie.core.foodphoto.PendingPhotoRequest
import antoni.kalorie.core.models.FoodMeasure
import antoni.kalorie.features.addfoodsheet.FoodItemFormInput
import antoni.kalorie.textkit.parseDecimalInput
import antoni.kalorie.textkit.sanitizeDecimalInput
import java.math.BigDecimal

sealed interface FoodItemFormNameFields {
    data object Single : FoodItemFormNameFields
    data class AllLanguages(val originalLanguage: String?) : FoodItemFormNameFields
}

sealed interface FoodItemFormBarcodeRow {
    data object Hidden : FoodItemFormBarcodeRow
    data object Locked : FoodItemFormBarcodeRow
    data class Editable(val onScanTapped: () -> Unit) : FoodItemFormBarcodeRow
}

@Composable
fun FoodItemFormSections(
    formInput: FoodItemFormInput,
    onFormInputChange: (FoodItemFormInput) -> Unit,
    modifier: Modifier = Modifier,
    barcodeRow: FoodItemFormBarcodeRow = FoodItemFormBarcodeRow.Hidden,
    highlightedFields: Set<FoodItemFormField> = emptySet(),
    showsAlcoholByVolumeField: Boolean = false,
    nameFields: FoodItemFormNameFields = FoodItemFormNameFields.Single,
    onNutritionLabelScanTapped: (() -> Unit)? = null,
    onFieldEdited: (FoodItemFormField) -> Unit = {},
    pendingPhotoRequest: PendingPhotoRequest? = null,
    onPendingPhotoRequestChange: (PendingPhotoRequest?) -> Unit = {},
) {
    // MARK: - Body

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SectionStackSpacing)) {
        FoodPortionsSection(
            portions = formInput.portions,
            onPortionsChange = { onFormInputChange(formInput.copy(portions = it)) },
            measure = formInput.measure,
        )
        SectionCard {
            when (nameFields) {
                FoodItemFormNameFields.Single -> FloatingLabelTextField(
                    title = stringResource(R.string.addFood_field_name_title),
                    text = formInput.name,
                    onTextChange = {
                        onFormInputChange(formInput.withName(it))
                        onFieldEdited(FoodItemFormField.NAME)
                    },
                    placeholder = stringResource(R.string.addFood_field_name_placeholder),
                    isHighlighted = FoodItemFormField.NAME in highlightedFields,
                    modifier = Modifier.fillMaxWidth(),
                )
                is FoodItemFormNameFields.AllLanguages -> {
                    LanguageNameField(
                        language = "cs",
                        title = stringResource(R.string.addFood_field_czechName_title),
                        text = formInput.czName,
                        originalLanguage = nameFields.originalLanguage,
                        scanTargetLanguage = nameFields.originalLanguage ?: formInput.nameLanguage,
                        isHighlighted = FoodItemFormField.NAME in highlightedFields,
                        onFieldEdited = onFieldEdited,
                    ) { onFormInputChange(formInput.copy(czName = it)) }
                    LanguageNameField(
                        language = "sk",
                        title = stringResource(R.string.addFood_field_slovakName_title),
                        text = formInput.skName,
                        originalLanguage = nameFields.originalLanguage,
                        scanTargetLanguage = nameFields.originalLanguage ?: formInput.nameLanguage,
                        isHighlighted = FoodItemFormField.NAME in highlightedFields,
                        onFieldEdited = onFieldEdited,
                    ) { onFormInputChange(formInput.copy(skName = it)) }
                    LanguageNameField(
                        language = "en",
                        title = stringResource(R.string.addFood_field_englishName_title),
                        text = formInput.engName,
                        originalLanguage = nameFields.originalLanguage,
                        scanTargetLanguage = nameFields.originalLanguage ?: formInput.nameLanguage,
                        isHighlighted = FoodItemFormField.NAME in highlightedFields,
                        onFieldEdited = onFieldEdited,
                    ) { onFormInputChange(formInput.copy(engName = it)) }
                }
            }
            when (barcodeRow) {
                FoodItemFormBarcodeRow.Hidden -> Unit
                FoodItemFormBarcodeRow.Locked -> FloatingLabelTextField(
                    title = stringResource(R.string.addFood_field_barcode_title),
                    text = formInput.scannedCode,
                    onTextChange = {},
                    message = if (formInput.scannedCode.isEmpty()) {
                        FloatingLabelTextFieldMessage.Hint(stringResource(R.string.addFood_field_barcode_missingLabel))
                    } else {
                        null
                    },
                    keyboardType = KeyboardType.Number,
                    enabled = false,
                    modifier = Modifier.fillMaxWidth(),
                )
                is FoodItemFormBarcodeRow.Editable -> FloatingLabelTextField(
                    title = stringResource(R.string.addFood_field_barcode_title),
                    text = formInput.scannedCode,
                    onTextChange = { onFormInputChange(formInput.copy(scannedCode = it.filter { char -> char in '0'..'9' })) },
                    message = if (formInput.scannedCode.isEmpty()) {
                        FloatingLabelTextFieldMessage.Hint(stringResource(R.string.addFood_warning_missingBarcode))
                    } else {
                        null
                    },
                    keyboardType = KeyboardType.Number,
                    trailingButton = {
                        BadgeButton(
                            icon = BarcodeIcon,
                            onClick = barcodeRow.onScanTapped,
                            contentDescription = stringResource(R.string.addFood_nutritionLabel_barcodeScanAccessibility),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        FoodPhotoPicker(
            photo = formInput.photo,
            onPhotoChange = { onFormInputChange(formInput.copy(photo = it)) },
            isMissing = FoodItemFormField.PHOTO in highlightedFields,
            onChanged = { onFieldEdited(FoodItemFormField.PHOTO) },
            pendingPhotoRequest = pendingPhotoRequest,
            onPendingPhotoRequestChange = onPendingPhotoRequestChange,
        )
        SectionCard {
            onNutritionLabelScanTapped?.let { onScanTapped ->
                TextButton(onClick = onScanTapped, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(stringResource(R.string.addFood_button_scanNutritionLabel))
                }
                SectionCardDivider()
            }
            FoodItemFormFields(
                formInput = formInput,
                onFormInputChange = onFormInputChange,
                highlightedFields = highlightedFields,
                showsAlcoholByVolumeField = showsAlcoholByVolumeField,
                onFieldEdited = onFieldEdited,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodItemFormFields(
    formInput: FoodItemFormInput,
    onFormInputChange: (FoodItemFormInput) -> Unit,
    modifier: Modifier = Modifier,
    highlightedFields: Set<FoodItemFormField> = emptySet(),
    showsAlcoholByVolumeField: Boolean = false,
    onFieldEdited: (FoodItemFormField) -> Unit = {},
) {
    // MARK: - Properties

    val measures = FoodMeasure.entries
    fun edit(field: FoodItemFormField, transform: FoodItemFormInput.() -> FoodItemFormInput) {
        onFormInputChange(formInput.transform())
        onFieldEdited(field)
    }
    fun isHighlighted(field: FoodItemFormField) = field in highlightedFields

    // MARK: - Body

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.addFood_field_measure),
                fontWeight = highlightWeight(isHighlighted(FoodItemFormField.MEASURE)),
                modifier = Modifier.weight(1f),
            )
            Text(text = "100", modifier = Modifier.padding(end = 8.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.width(180.dp)) {
                measures.forEachIndexed { index, measure ->
                    SegmentedButton(
                        selected = formInput.measure == measure,
                        onClick = { edit(FoodItemFormField.MEASURE) { copy(measure = measure) } },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = measures.size),
                        colors = appSegmentedButtonColors(),
                        icon = {},
                    ) {
                        Text(
                            stringResource(measure.unitSymbolRes),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = MaterialTheme.typography.labelMedium.fontSize),
                        )
                    }
                }
            }
        }
        val grams = stringResource(R.string.common_unit_grams)
        SectionCardDivider()
        FormDoubleRow(stringResource(R.string.addFood_field_energyKJ), stringResource(R.string.common_unit_kilojoules), formInput.energyKJ, isHighlighted(FoodItemFormField.ENERGY_KJ)) {
            edit(FoodItemFormField.ENERGY_KJ) { copy(energyKJ = it) }
        }
        SectionCardDivider()
        FormDoubleRow(
            title = stringResource(
                if (formInput.measure == FoodMeasure.GRAMS) R.string.addFood_field_caloriesPer100g else R.string.addFood_field_caloriesPer100ml,
            ),
            unit = stringResource(R.string.common_unit_kcal),
            value = formInput.caloriesPerHundredGrams,
            isHighlighted = isHighlighted(FoodItemFormField.CALORIES),
        ) { edit(FoodItemFormField.CALORIES) { copy(caloriesPerHundredGrams = it) } }
        SectionCardDivider()
        FormDoubleRow(stringResource(R.string.addFood_field_protein), grams, formInput.protein, isHighlighted(FoodItemFormField.PROTEIN)) {
            edit(FoodItemFormField.PROTEIN) { copy(protein = it) }
        }
        SectionCardDivider()
        FormDoubleRow(stringResource(R.string.addFood_field_carbs), grams, formInput.carbohydrate, isHighlighted(FoodItemFormField.CARBOHYDRATE)) {
            edit(FoodItemFormField.CARBOHYDRATE) { copy(carbohydrate = it) }
        }
        SectionCardDivider()
        FormDoubleRow(
            stringResource(R.string.addFood_field_carbsSugar),
            grams,
            formInput.carbohydratePureSugar,
            isHighlighted(FoodItemFormField.CARBOHYDRATE_SUGAR),
        ) { edit(FoodItemFormField.CARBOHYDRATE_SUGAR) { copy(carbohydratePureSugar = it) } }
        SectionCardDivider()
        FormDoubleRow(stringResource(R.string.addFood_field_fiber), grams, formInput.fiber ?: 0.0, isHighlighted(FoodItemFormField.FIBER)) {
            edit(FoodItemFormField.FIBER) { copy(fiber = it) }
        }
        SectionCardDivider()
        FormDoubleRow(stringResource(R.string.addFood_field_fat), grams, formInput.fat, isHighlighted(FoodItemFormField.FAT)) {
            edit(FoodItemFormField.FAT) { copy(fat = it) }
        }
        SectionCardDivider()
        FormDoubleRow(
            stringResource(R.string.addFood_field_fatSaturated),
            grams,
            formInput.fatSaturated ?: 0.0,
            isHighlighted(FoodItemFormField.FAT_SATURATED),
        ) { edit(FoodItemFormField.FAT_SATURATED) { copy(fatSaturated = it) } }
        SectionCardDivider()
        FormDoubleRow(
            stringResource(R.string.addFood_field_fatUnsaturated),
            grams,
            formInput.fatUnsaturatedFattyAcids,
            isHighlighted(FoodItemFormField.FAT_UNSATURATED),
        ) { edit(FoodItemFormField.FAT_UNSATURATED) { copy(fatUnsaturatedFattyAcids = it) } }
        SectionCardDivider()
        FormDoubleRow(stringResource(R.string.addFood_field_salt), grams, formInput.salt, isHighlighted(FoodItemFormField.SALT)) {
            edit(FoodItemFormField.SALT) { copy(salt = it) }
        }
        if (showsAlcoholByVolumeField) {
            SectionCardDivider()
            FormDoubleRow(
                stringResource(R.string.addFood_field_alcoholByVolume),
                "%",
                formInput.alcoholByVolume ?: 0.0,
                isHighlighted(FoodItemFormField.ALCOHOL_BY_VOLUME),
            ) { edit(FoodItemFormField.ALCOHOL_BY_VOLUME) { copy(alcoholByVolume = it) } }
        }
    }
}

@Composable
private fun FormDoubleRow(title: String, unit: String, value: Double, isHighlighted: Boolean, onValueChange: (Double) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = title, modifier = Modifier.weight(1f))
        DecimalTextField(value = value, onValueChange = onValueChange, isHighlighted = isHighlighted, modifier = Modifier.width(100.dp))
        Text(text = unit, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(40.dp))
    }
}

@Composable
private fun DecimalTextField(value: Double, onValueChange: (Double) -> Unit, isHighlighted: Boolean, modifier: Modifier = Modifier) {
    var text by remember { mutableStateOf(formattedDecimal(value)) }

    LaunchedEffect(value) {
        if ((parseDecimalInput(text) ?: 0.0) != value) text = formattedDecimal(value)
    }

    NumericRowTextField(
        value = text,
        onValueChange = { newText ->
            val sanitized = sanitizeDecimalInput(newText)
            text = sanitized
            onValueChange(parseDecimalInput(sanitized) ?: 0.0)
        },
        placeholder = "0",
        fontWeight = highlightWeight(isHighlighted),
        modifier = modifier,
    )
}

private fun formattedDecimal(value: Double): String = if (value == 0.0) "" else BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()

private fun highlightWeight(isHighlighted: Boolean): FontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Normal

@Composable
private fun LanguageNameField(
    language: String,
    title: String,
    text: String,
    originalLanguage: String?,
    scanTargetLanguage: String,
    isHighlighted: Boolean,
    onFieldEdited: (FoodItemFormField) -> Unit,
    onTextChange: (String) -> Unit,
) {
    val isOriginal = language == originalLanguage
    val isScanTarget = language == scanTargetLanguage
    FloatingLabelTextField(
        title = if (isOriginal) stringResource(R.string.addFood_field_originalName_title, title) else title,
        text = text,
        onTextChange = {
            onTextChange(it)
            if (isScanTarget) onFieldEdited(FoodItemFormField.NAME)
        },
        placeholder = stringResource(R.string.addFood_field_name_placeholder),
        isHighlighted = isScanTarget && isHighlighted,
        modifier = Modifier.fillMaxWidth(),
    )
}
