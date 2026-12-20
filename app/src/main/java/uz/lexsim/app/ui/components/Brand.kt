package uz.lexsim.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import uz.lexsim.app.R
import uz.lexsim.app.ui.theme.LexColors

@Composable
fun LogoMark(size: Dp = 48.dp) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(Brush.linearGradient(listOf(Color(0xFF1B4A9C), LexColors.Navy))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(R.drawable.ic_scale),
            stringResource(R.string.logo_description),
            Modifier.size(size * 0.62f),
            tint = Color.White,
        )
    }
}

private val wall = Color(0xFFD3E0FA)
private val wallLight = Color(0xFFE1EAFD)
private val recess = Color(0xFFB9CDF5)
private val recessDark = Color(0xFF9FB9EC)
private val tile = Color(0xFF93C3E4)
private val tileLight = Color(0xFFB7DAF0)

/** Силуэт Регистана: высокий портал, ребристые бирюзовые купола и минареты. Чисто декоративный. */
@Composable
fun SamarkandSilhouette(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val unit = minOf(size.width / 200f, size.height / 100f)
        val left = size.width - 200f * unit
        val top = size.height - 100f * unit
        fun at(x: Float, y: Float) = Offset(left + x * unit, top + y * unit)

        dome(at(50f, 52f), 13f * unit)
        dome(at(150f, 52f), 13f * unit)
        for (x in listOf(18f, 128f)) {
            block(at(x, 54f), 54f * unit, 46f * unit, wallLight)
            for (column in 0..2) {
                arch(at(x + 4f + column * 17f, 59f), 12f * unit, 16f * unit, recess.copy(alpha = 0.6f))
                arch(at(x + 4f + column * 17f, 80f), 12f * unit, 20f * unit, recess.copy(alpha = 0.6f))
            }
        }
        minaret(at(6f, 20f), unit)
        minaret(at(184f, 20f), unit)

        block(at(68f, 10f), 64f * unit, 90f * unit, wall)
        drawRect(tile, at(68f, 10f), Size(64f * unit, 2.5f * unit))
        drawRect(Color.White.copy(alpha = 0.6f), at(73f, 17f), Size(54f * unit, 1.4f * unit))
        drawRect(Color.White.copy(alpha = 0.6f), at(73f, 17f), Size(1.4f * unit, 83f * unit))
        drawRect(Color.White.copy(alpha = 0.6f), at(125.6f, 17f), Size(1.4f * unit, 83f * unit))
        arch(at(78f, 24f), 44f * unit, 76f * unit, recess)
        arch(at(91f, 64f), 18f * unit, 36f * unit, recessDark)

        drawRect(
            Brush.verticalGradient(
                0.6f to Color.Transparent,
                1f to LexColors.Background,
                startY = top,
                endY = size.height,
            ),
            Offset(left, top),
            Size(200f * unit, 100f * unit),
        )
    }
}

private fun DrawScope.block(topLeft: Offset, width: Float, height: Float, color: Color) {
    drawRect(color, topLeft, Size(width, height))
}

private fun DrawScope.arch(topLeft: Offset, width: Float, height: Float, color: Color) {
    val spring = topLeft.y + minOf(width * 0.62f, height * 0.5f)
    val path = Path().apply {
        moveTo(topLeft.x, topLeft.y + height)
        lineTo(topLeft.x, spring)
        quadraticTo(topLeft.x + width * 0.06f, topLeft.y + width * 0.16f, topLeft.x + width / 2, topLeft.y)
        quadraticTo(topLeft.x + width * 0.94f, topLeft.y + width * 0.16f, topLeft.x + width, spring)
        lineTo(topLeft.x + width, topLeft.y + height)
        close()
    }
    drawPath(path, color)
}

/** Ребристый купол на высоком барабане. [base] — середина нижнего края барабана. */
private fun DrawScope.dome(base: Offset, radius: Float) {
    val drum = radius * 1.1f
    drawRect(wall, Offset(base.x - radius * 0.8f, base.y - drum), Size(radius * 1.6f, drum + radius * 0.2f))
    drawRect(tile, Offset(base.x - radius * 0.8f, base.y - drum * 0.75f), Size(radius * 1.6f, radius * 0.16f))
    val bottom = base.y - drum
    fun side(share: Float) = Path().apply {
        moveTo(base.x + radius * 0.86f * share, bottom)
        cubicTo(
            base.x + radius * 1.12f * share,
            bottom - radius * 0.65f,
            base.x + radius * 0.72f * share,
            bottom - radius * 1.2f,
            base.x,
            bottom - radius * 1.42f,
        )
    }
    val outline = side(-1f).apply {
        cubicTo(
            base.x + radius * 0.72f,
            bottom - radius * 1.2f,
            base.x + radius * 1.12f,
            bottom - radius * 0.65f,
            base.x + radius * 0.86f,
            bottom,
        )
        close()
    }
    drawPath(outline, Brush.horizontalGradient(listOf(tileLight, tile), base.x - radius, base.x + radius))
    for (rib in listOf(-0.66f, -0.33f, 0f, 0.33f, 0.66f)) {
        drawPath(side(rib), Color.White.copy(alpha = 0.45f), style = Stroke(radius * 0.06f))
    }
}

/** Минарет сужается кверху и заканчивается расширенной площадкой. */
private fun DrawScope.minaret(topLeft: Offset, unit: Float) {
    val width = 10f * unit
    val height = 80f * unit
    fun trapezoid(y: Float, h: Float, insetTop: Float, insetBottom: Float, color: Color) {
        val path = Path().apply {
            moveTo(topLeft.x + width * insetTop, y)
            lineTo(topLeft.x + width * (1 - insetTop), y)
            lineTo(topLeft.x + width * (1 - insetBottom), y + h)
            lineTo(topLeft.x + width * insetBottom, y + h)
            close()
        }
        drawPath(path, color)
    }
    trapezoid(topLeft.y, height, 0.2f, 0f, wall)
    trapezoid(topLeft.y - 4f * unit, 5f * unit, 0.02f, 0.2f, tile)
    for (band in 1..4) {
        drawRect(
            recess.copy(alpha = 0.7f),
            Offset(topLeft.x + width * 0.16f, topLeft.y + band * 13f * unit),
            Size(width * 0.68f, 2f * unit),
        )
    }
}
