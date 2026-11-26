package antoni.kalorie.features.onboarding

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import antoni.kalorie.R
import antoni.kalorie.components.PrimaryButton
import kotlinx.coroutines.delay

private const val DRAWING_MILLIS = 2500
private const val WRITING_MILLIS = 1500
private const val PULSE_MILLIS = 350
private const val PULSE_SCALE = 1.08f
private const val CONTENT_DELAY_MILLIS = 1000L
private const val CONTENT_FADE_MILLIS = 1000
private val REFERENCE_SCRIBBLE_WIDTH = 377.dp
private val REFERENCE_GREETING_SIZE = 52.dp
private val REFERENCE_GREETING_PADDING = 32.dp

internal val AMATIC = FontFamily(Font(R.font.amatic_sc_bold, FontWeight.Bold))

// MARK: - Body

@Composable
fun OnboardingIntroView(
    greeting: String,
    message: String,
    footnote: String,
    buttonTitle: String,
    isDrawn: Boolean,
    onDrawn: () -> Unit,
    onContinue: () -> Unit,
) {
    val context = LocalContext.current
    val isFinished = remember {
        isDrawn || Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val initial = if (isFinished) 1f else 0f
    val drawing = remember { Animatable(initial) }
    val writing = remember { Animatable(initial) }
    val pulse = remember { Animatable(1 / PULSE_SCALE) }
    val contentAlpha = remember { Animatable(initial) }
    var isContentVisible by remember { mutableStateOf(isFinished) }
    val currentOnDrawn by rememberUpdatedState(onDrawn)

    LaunchedEffect(Unit) {
        if (isFinished) return@LaunchedEffect
        drawing.animateTo(1f, tween(DRAWING_MILLIS, easing = LinearEasing))
        writing.animateTo(1f, tween(WRITING_MILLIS, easing = LinearEasing))
        pulse.animateTo(1f, tween(PULSE_MILLIS, easing = EaseInOut))
        pulse.animateTo(1 / PULSE_SCALE, tween(PULSE_MILLIS, easing = EaseInOut))
        delay(CONTENT_DELAY_MILLIS)
        isContentVisible = true
        currentOnDrawn()
        contentAlpha.animateTo(1f, tween(CONTENT_FADE_MILLIS, easing = EaseIn))
    }

    val fadedIn = Modifier
        .graphicsLayer { alpha = contentAlpha.value }
        .then(if (isContentVisible) Modifier else Modifier.clearAndSetSemantics {})

    Scaffold(
        bottomBar = {
            PrimaryButton(
                text = buttonTitle,
                onClick = onContinue,
                enabled = isContentVisible,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).then(fadedIn),
            )
        },
    ) { padding ->
        BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
            ) {
                Header(greeting, drawing = { drawing.value }, writing = { writing.value }, scale = { pulse.value })
                Text(
                    message,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp).then(fadedIn),
                )
                Text(
                    footnote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp).then(fadedIn),
                )
            }
        }
    }
}

// MARK: - Sections

@Composable
private fun Header(greeting: String, drawing: () -> Float, writing: () -> Float, scale: () -> Float) {
    BoxWithConstraints(
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .graphicsLayer {
                scaleX = scale()
                scaleY = scale()
            },
        contentAlignment = Alignment.Center,
    ) {
        val widthScale = maxWidth / REFERENCE_SCRIBBLE_WIDTH
        val greetingSize = with(LocalDensity.current) { (REFERENCE_GREETING_SIZE * widthScale).toSp() }
        ScribbleGrainView(progress = drawing)
        HandwritingText(
            text = greeting,
            style = TextStyle(
                color = Color.White,
                fontFamily = AMATIC,
                fontWeight = FontWeight.Bold,
                fontSize = greetingSize,
                textAlign = TextAlign.Center,
            ),
            progress = writing,
            modifier = Modifier.padding(horizontal = REFERENCE_GREETING_PADDING * widthScale).semantics { heading() },
        )
    }
}
