package antoni.kalorie.features.onboarding

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import antoni.kalorie.R
import kotlinx.coroutines.delay

private const val DRAWING_MILLIS = 2000
private const val WRITING_MILLIS = 1000
private const val HOLD_MILLIS = 1500L
private const val GREETING_SIZE_RATIO = 0.25f
private const val DIM_ALPHA = 0.4f

// MARK: - Body

@Composable
fun OnboardingFarewellView(onFinished: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val isDrawn = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val initial = if (isDrawn) 1f else 0f
    val drawing = remember { Animatable(initial) }
    val writing = remember { Animatable(initial) }
    val currentOnFinished by rememberUpdatedState(onFinished)

    LaunchedEffect(Unit) {
        if (!isDrawn) {
            drawing.animateTo(1f, tween(DRAWING_MILLIS, easing = EaseInOut))
            writing.animateTo(1f, tween(WRITING_MILLIS, easing = LinearEasing))
        }
        delay(HOLD_MILLIS)
        currentOnFinished()
    }

    BackHandler {}
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = DIM_ALPHA))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(modifier = Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            val greetingSize = with(LocalDensity.current) { (maxWidth * GREETING_SIZE_RATIO).toSp() }
            GrainMaskedView(aspectRatio = FROTTAGE_SOURCE_FRAME.width / FROTTAGE_SOURCE_FRAME.height) { sizeDp ->
                val frottage = Frottage(sizeDp)
                return@GrainMaskedView { frottage.draw(this, drawing.value) }
            }
            HandwritingText(
                text = stringResource(R.string.onboarding_finished_greeting),
                style = TextStyle(
                    color = Color.White,
                    fontFamily = AMATIC,
                    fontWeight = FontWeight.Bold,
                    fontSize = greetingSize,
                    textAlign = TextAlign.Center,
                ),
                progress = { writing.value },
                modifier = Modifier.semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
            )
        }
    }
}
