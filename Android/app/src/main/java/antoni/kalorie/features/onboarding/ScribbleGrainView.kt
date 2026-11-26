package antoni.kalorie.features.onboarding

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import antoni.kalorie.components.AppColors
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private val SOURCE_FRAME = Rect(offset = Offset(500f, 160f), size = Size(1575f, 780f))
private const val SOURCE_LINE_WIDTH = 115f
private const val TOOTH_SPACING = 1.8f

private val STROKES = listOf(
    Offset(590f, 558f) to Offset(568f, 490f),
    Offset(585f, 560f) to Offset(615f, 440f),
    Offset(590f, 550f) to Offset(685f, 408f),
    Offset(610f, 775f) to Offset(743f, 362f),
    Offset(715f, 708f) to Offset(828f, 314f),
    Offset(745f, 700f) to Offset(910f, 283f),
    Offset(796f, 882f) to Offset(1000f, 318f),
    Offset(862f, 848f) to Offset(1055f, 428f),
    Offset(955f, 866f) to Offset(1160f, 305f),
    Offset(1030f, 822f) to Offset(1218f, 242f),
    Offset(1128f, 826f) to Offset(1298f, 258f),
    Offset(1182f, 815f) to Offset(1355f, 290f),
    Offset(1240f, 795f) to Offset(1442f, 275f),
    Offset(1335f, 808f) to Offset(1520f, 390f),
    Offset(1440f, 745f) to Offset(1612f, 222f),
    Offset(1532f, 785f) to Offset(1728f, 298f),
    Offset(1560f, 732f) to Offset(1776f, 286f),
    Offset(1640f, 612f) to Offset(1865f, 302f),
    Offset(1735f, 684f) to Offset(1868f, 422f),
    Offset(1800f, 655f) to Offset(1928f, 482f),
    Offset(1876f, 684f) to Offset(2014f, 534f),
)

// MARK: - Body

@Composable
fun ScribbleGrainView(progress: () -> Float, modifier: Modifier = Modifier) {
    GrainMaskedView(
        aspectRatio = SOURCE_FRAME.width / SOURCE_FRAME.height,
        modifier = modifier,
    ) { sizeDp ->
        val scribble = Scribble(sizeDp)
        val trimmed = Path()
        return@GrainMaskedView {
            val fraction = progress()
            trimmed.reset()
            scribble.measure.getSegment(0f, scribble.measure.length * fraction, trimmed)
            if (fraction > 0f) {
                drawPath(
                    trimmed,
                    Color.Black,
                    style = Stroke(scribble.lineWidth - 1f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawPath(scribble.teethPath(fraction), Color.Black)
            }
        }
    }
}

// Everything is computed in dp, so the grain has the same density as the iOS points.
@Composable
fun GrainMaskedView(aspectRatio: Float, modifier: Modifier = Modifier, makeMask: (Size) -> DrawScope.() -> Unit) {
    val accent = AppColors.accent
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithCache {
                val sizeDp = Size(size.width / density, size.height / density)
                val drawMask = makeMask(sizeDp)
                val grain = ImageBitmap(ceil(size.width).toInt(), ceil(size.height).toInt())
                CanvasDrawScope().draw(this, layoutDirection, Canvas(grain), size) {
                    scale(density, pivot = Offset.Zero) { drawGrain(sizeDp, accent) }
                }
                onDrawBehind {
                    scale(density, pivot = Offset.Zero) { drawMask() }
                    drawImage(grain, blendMode = BlendMode.SrcIn)
                }
            },
    )
}

// MARK: - Geometry

private data class ScribbleSegment(val start: Offset, val control: Offset, val end: Offset) {

    val length: Float
        get() = (0..24).map { pointAt(it / 24f) }.zipWithNext { a, b -> hypot(b.x - a.x, b.y - a.y) }.sum()

    fun pointAt(fraction: Float): Offset {
        val rest = 1 - fraction
        return start * (rest * rest) + control * (2 * rest * fraction) + end * (fraction * fraction)
    }

    fun normalAngle(fraction: Float): Float {
        val delta = (control - start) * (1 - fraction) + (end - control) * fraction
        return atan2(delta.y, delta.x) + (PI / 2).toFloat()
    }
}

private class Tooth(val travelled: Float, val bounds: Rect)

private class Scribble(size: Size) {

    private val scale = min(size.width / SOURCE_FRAME.width, size.height / SOURCE_FRAME.height)

    val lineWidth = SOURCE_LINE_WIDTH * scale

    private val segments = STROKES.flatMap { (bottom, top) -> listOf(bottom, top) }
        .zipWithNext()
        .mapIndexed { index, (start, end) ->
            val bend = if ((index + 1) % 3 == 0) 18f else -12f
            val control = (start + end) / 2f + Offset(bend, bend / 2)
            ScribbleSegment(convert(start, size), convert(control, size), convert(end, size))
        }

    val measure = PathMeasure().apply {
        val path = Path()
        path.moveTo(segments.first().start.x, segments.first().start.y)
        segments.forEach { path.quadraticTo(it.control.x, it.control.y, it.end.x, it.end.y) }
        setPath(path, false)
    }

    private val totalLength = segments.sumOf { it.length.toDouble() }.toFloat()

    private val teeth = makeTeeth()

    private fun convert(point: Offset, size: Size): Offset = size.center() + (point - SOURCE_FRAME.center) * scale

    private fun Size.center(): Offset = Offset(width / 2, height / 2)

    fun teethPath(progress: Float): Path {
        val reached = totalLength * progress
        val path = Path()
        for (tooth in teeth) {
            if (progress < 1f && tooth.travelled >= reached) break
            path.addOval(tooth.bounds)
        }
        return path
    }

    private fun makeTeeth(): List<Tooth> {
        val radius = (lineWidth - 1) / 2
        val random = Random(11)
        val teeth = mutableListOf<Tooth>()

        fun addTooth(travelled: Float, center: Offset, angle: Float) {
            val isLarge = random.nextInt(5) == 0
            val diameter = if (isLarge) 2.6f else random.between(1.1f, 1.8f)
            val distance = radius + random.between(-0.4f, 0.4f)
            val middle = center + Offset(cos(angle), sin(angle)) * distance
            teeth.add(Tooth(travelled, Rect(middle, diameter / 2)))
        }

        fun addCap(travelled: Float, center: Offset) {
            val count = max((2 * PI * radius / TOOTH_SPACING).toInt(), 1)
            repeat(count) { addTooth(travelled, center, (2 * PI * it / count).toFloat()) }
        }

        var travelled = 0f
        for (segment in segments) {
            val length = segment.length
            addCap(travelled, segment.start)
            val count = max((length / TOOTH_SPACING).toInt(), 1)
            for (step in 0..count) {
                val fraction = step.toFloat() / count
                val center = segment.pointAt(fraction)
                val angle = segment.normalAngle(fraction)
                addTooth(travelled + length * fraction, center, angle)
                addTooth(travelled + length * fraction, center, angle + PI.toFloat())
            }
            travelled += length
        }
        addCap(totalLength, segments.last().end)
        return teeth
    }
}

// MARK: - Grain

private fun DrawScope.drawGrain(area: Size, accent: Color) {
    val random = Random(7)
    fun randomPoint() = Offset(random.between(0f, area.width), random.between(0f, area.height))

    drawRect(accent, size = area)
    repeat((area.width * area.height / 90).toInt()) {
        val start = randomPoint()
        val length = random.between(6f, 40f)
        drawLine(
            color = Color.White.copy(alpha = random.between(0.03f, 0.22f)),
            start = start,
            end = start + Offset(length * 0.45f, -length * 0.89f),
            strokeWidth = random.between(0.3f, 1.3f),
            cap = StrokeCap.Round,
        )
    }
    repeat((area.width * area.height / 45).toInt()) {
        val width = random.between(0.4f, 1.4f)
        val speck = Size(width, width * random.between(0.6f, 1.6f))
        drawOval(Color.White.copy(alpha = random.between(0.2f, 0.75f)), topLeft = randomPoint(), size = speck)
    }
}

fun Random.between(from: Float, until: Float): Float = from + nextFloat() * (until - from)
