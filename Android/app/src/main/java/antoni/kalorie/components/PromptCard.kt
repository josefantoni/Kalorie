package antoni.kalorie.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withContext

data class PromptCardClose(
    val contentDescription: String,
    val onClick: () -> Unit,
)

// MARK: - Body

@Composable
fun PromptCard(
    icon: ImageVector,
    title: String,
    message: String,
    actionTitle: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    actionDelayMillis: Long? = null,
    close: PromptCardClose? = null,
    textFocusRequester: FocusRequester? = null,
) {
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
                    IconButton(onClick = close.onClick, modifier = Modifier.size(MIN_TARGET).align(Alignment.TopEnd)) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = close.contentDescription,
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            Box(modifier = Modifier.align(Alignment.End).heightIn(min = MIN_TARGET), contentAlignment = Alignment.Center) {
                if (actionDelayMillis != null) {
                    CountdownRing(actionDelayMillis, actionTitle)
                } else {
                    Button(
                        onClick = onAction,
                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.accent, contentColor = Color.White),
                        modifier = Modifier.defaultMinSize(minHeight = MIN_TARGET),
                    ) {
                        Text(actionTitle, fontWeight = FontWeight.Bold)
                    }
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
    message: String,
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
                modifier = Modifier.weight(1f),
            )
            if (hasCloseButton) {
                Spacer(modifier = Modifier.size(MIN_TARGET))
            }
        }
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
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

private object UnscaledMotion : MotionDurationScale {
    override val scaleFactor = 1f
}

private val BADGE_SIZE = 36.dp
private val MIN_TARGET = 48.dp
private val RING_SIZE = 28.dp
