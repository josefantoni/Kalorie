package antoni.kalorie.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withContext

private const val INPUT_MIN_LINES = 5
private const val INPUT_MAX_LINES = 8
private val BADGE_SIZE = 36.dp
private val MIN_TARGET = 48.dp
private val RING_SIZE = 28.dp
private val ACTION_SPACING = 8.dp

data class PromptCardAction(
    val title: String,
    val isDestructive: Boolean = false,
    val isDestructiveSecondary: Boolean = false,
    val onClick: () -> Unit,
)

data class PromptCardInput(
    val placeholder: String,
    val text: String,
    val onTextChange: (String) -> Unit,
    val maxLength: Int? = null,
) {
    // Counted as the use cases and the rules count it: trimmed, in UTF-16 code units.
    val length: Int
        get() = text.trim().length
    val isOverLimit: Boolean
        get() = maxLength != null && length > maxLength
    val isSubmittable: Boolean
        get() = text.isNotBlank() && !isOverLimit
}

data class PromptCardClose(
    val contentDescription: String,
    val onClick: () -> Unit,
)

// MARK: - Body

@Composable
fun PromptCard(
    icon: ImageVector,
    title: String,
    message: String?,
    actionTitle: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    isActionDestructive: Boolean = false,
    isActionDestructiveSecondary: Boolean = false,
    actionDelayMillis: Long? = null,
    secondaryAction: PromptCardAction? = null,
    close: PromptCardClose? = null,
    textFocusRequester: FocusRequester? = null,
    input: PromptCardInput? = null,
    inputFocusRequester: FocusRequester? = null,
) {
    val isDelayed = actionDelayMillis != null
    val actionsAlignment = if (secondaryAction == null && input == null) Alignment.End else Alignment.CenterHorizontally

    SectionCard(
        modifier = modifier,
        color = tintedSurfaceColor(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // The close button is laid over the text, so that merging the text for TalkBack cannot swallow it.
            Box {
                PromptText(
                    icon = icon,
                    title = title,
                    message = message,
                    hasCloseButton = close != null,
                    modifier = if (textFocusRequester == null) {
                        Modifier
                    } else {
                        Modifier.focusRequester(textFocusRequester).focusable().semantics(mergeDescendants = true) {}
                    },
                )
                if (close != null) {
                    IconButton(
                        onClick = close.onClick,
                        enabled = !isDelayed,
                        modifier = Modifier.size(MIN_TARGET).align(Alignment.TopEnd).hiddenIf(isDelayed),
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = close.contentDescription,
                            tint = AppColors.accent,
                        )
                    }
                }
            }
            if (input != null) {
                PromptInputField(input, inputFocusRequester)
            }
            // The counter is laid over the button row, so it adds no height between the field and the button.
            Box {
                if (secondaryAction != null) {
                    // Both buttons share one width: side by side when the longer label fits in half the row, else stacked.
                    EqualWidthActions(modifier = Modifier.fillMaxWidth().hiddenIf(isDelayed)) {
                        SecondaryActionButton(secondaryAction, isDelayed, Modifier.fillMaxWidth())
                        MainActionButton(actionTitle, onAction, isActionDestructive, isActionDestructiveSecondary, isDelayed, input, Modifier.fillMaxWidth())
                    }
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().hiddenIf(isDelayed),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, actionsAlignment),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(modifier = Modifier.heightIn(min = MIN_TARGET), contentAlignment = Alignment.Center) {
                            MainActionButton(actionTitle, onAction, isActionDestructive, isActionDestructiveSecondary, isDelayed, input, Modifier)
                        }
                    }
                }
                if (actionDelayMillis != null) {
                    Box(
                        modifier = Modifier.matchParentSize(),
                        contentAlignment = BiasAlignment(
                            horizontalBias = if (actionsAlignment == Alignment.End) 1f else 0f,
                            verticalBias = 0f,
                        ),
                    ) {
                        CountdownRing(actionDelayMillis, actionTitle)
                    }
                }
                if (input?.maxLength != null) {
                    Text(
                        text = "${input.length} / ${input.maxLength}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (input.isOverLimit) AppColors.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        // Pulled up into the 12 dp gap, which leaves 8 dp under the field.
                        modifier = Modifier.align(Alignment.TopStart).offset(y = (-4).dp),
                    )
                }
            }
        }
    }
}

// MARK: - Sections

@Composable
private fun PromptText(
    icon: ImageVector,
    title: String,
    message: String?,
    hasCloseButton: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier.size(BADGE_SIZE).clip(CircleShape).background(AppColors.accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (hasCloseButton) {
                Spacer(modifier = Modifier.size(MIN_TARGET))
            }
        }
        if (message != null) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SecondaryActionButton(action: PromptCardAction, isDelayed: Boolean, modifier: Modifier) {
    OutlinedButton(
        onClick = action.onClick,
        enabled = !isDelayed,
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = if (action.isDestructive) AppColors.error else MaterialTheme.colorScheme.onSurface,
        ),
        modifier = modifier.defaultMinSize(minHeight = MIN_TARGET),
    ) {
        Text(action.title, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun MainActionButton(
    title: String,
    onClick: () -> Unit,
    isDestructive: Boolean,
    isDestructiveSecondary: Boolean,
    isDelayed: Boolean,
    input: PromptCardInput?,
    modifier: Modifier,
) {
    if (isDestructiveSecondary) {
        OutlinedButton(
            onClick = onClick,
            enabled = !isDelayed && input?.isSubmittable ?: true,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.error),
            modifier = modifier.defaultMinSize(minHeight = MIN_TARGET),
        ) {
            Text(title, fontWeight = FontWeight.Bold)
        }
        return
    }
    Button(
        onClick = onClick,
        enabled = !isDelayed && input?.isSubmittable ?: true,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isDestructive) AppColors.error else AppColors.accent,
            contentColor = Color.White,
        ),
        modifier = modifier.defaultMinSize(minHeight = MIN_TARGET),
    ) {
        Text(title, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun EqualWidthActions(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val gap = ACTION_SPACING.roundToPx()
        val longest = measurables.maxOf { it.maxIntrinsicWidth(Constraints.Infinity) }
        val width = constraints.maxWidth
        val isSideBySide = longest * measurables.size + gap * (measurables.size - 1) <= width
        val itemWidth = if (isSideBySide) (width - gap * (measurables.size - 1)) / measurables.size else width
        val placeables = measurables.map { it.measure(Constraints.fixedWidth(itemWidth)) }
        val height = if (isSideBySide) {
            placeables.maxOf { it.height }
        } else {
            placeables.sumOf { it.height } + gap * (placeables.size - 1)
        }
        layout(width, height) {
            var position = 0
            placeables.forEach { placeable ->
                if (isSideBySide) {
                    placeable.placeRelative(position, 0)
                    position += placeable.width + gap
                } else {
                    placeable.placeRelative(0, position)
                    position += placeable.height + gap
                }
            }
        }
    }
}

@Composable
private fun PromptInputField(input: PromptCardInput, focusRequester: FocusRequester?) {
    TextField(
        value = input.text,
        onValueChange = input.onTextChange,
        placeholder = { Text(input.placeholder) },
        minLines = INPUT_MIN_LINES,
        maxLines = INPUT_MAX_LINES,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        shape = RoundedCornerShape(16.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = AppColors.secondaryGroupedBackground,
            unfocusedContainerColor = AppColors.secondaryGroupedBackground,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (focusRequester == null) Modifier else Modifier.focusRequester(focusRequester)),
    )
}

@Composable
private fun CountdownRing(durationMillis: Long, description: String) {
    val progress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        // The ring shows how long the button stays locked, so the system animator scale must not stretch or skip it.
        withContext(UnscaledMotion) {
            progress.animateTo(1f, tween(durationMillis.toInt(), easing = LinearEasing))
        }
    }

    CircularProgressIndicator(
        progress = { progress.value },
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .size(RING_SIZE)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                disabled()
            },
        color = AppColors.accent,
        strokeWidth = 4.dp,
        trackColor = AppColors.accent.copy(alpha = 0.25f),
        gapSize = 0.dp,
    )
}

// Keeps the element's place in the layout, so the card does not reflow when it appears.
private fun Modifier.hiddenIf(isHidden: Boolean): Modifier = if (isHidden) alpha(0f).clearAndSetSemantics {} else this

private object UnscaledMotion : MotionDurationScale {
    override val scaleFactor = 1f
}
