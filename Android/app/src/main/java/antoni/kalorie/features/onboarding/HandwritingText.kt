package antoni.kalorie.features.onboarding

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val SLANT = 0.45f
private val OVERHANG = 4.dp

// MARK: - Body

@Composable
fun HandwritingText(text: String, style: TextStyle, progress: () -> Float, modifier: Modifier = Modifier) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    BasicText(
        text = text,
        style = style,
        maxLines = 2,
        autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize / 2, maxFontSize = style.fontSize, stepSize = 1.sp),
        onTextLayout = { layout = it },
        modifier = modifier.drawWithContent {
            val result = layout
            when {
                progress() >= 1f -> drawContent()
                result != null -> drawWritten(result, progress())
            }
        },
    )
}

// MARK: - Drawing

private fun ContentDrawScope.drawWritten(layout: TextLayoutResult, progress: Float) {
    val overhang = OVERHANG.toPx()
    val glyphs = layout.layoutInput.text.indices.map { layout.getBoundingBox(it) }
    var remaining = glyphs.sumOf { it.width.toDouble() }.toFloat() * progress
    for (glyph in glyphs) {
        if (remaining <= 0f) return
        val bounds = Rect(glyph.left, glyph.top - overhang, glyph.right, glyph.bottom + overhang)
        clipRect(bounds.left, bounds.top, bounds.right, bounds.bottom) {
            if (remaining < glyph.width) {
                clipPath(penPath(bounds, remaining / glyph.width)) { this@drawWritten.drawContent() }
            } else {
                this@drawWritten.drawContent()
            }
        }
        remaining -= glyph.width
    }
}

private fun penPath(bounds: Rect, fraction: Float): Path {
    val lean = bounds.height * SLANT
    val edge = bounds.left + (bounds.width + lean) * fraction
    return Path().apply {
        moveTo(bounds.left, bounds.top)
        lineTo(edge, bounds.top)
        lineTo(edge - lean, bounds.bottom)
        lineTo(bounds.left, bounds.bottom)
        close()
    }
}
