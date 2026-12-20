package uz.lexsim.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import uz.lexsim.app.R
import uz.lexsim.app.ui.theme.LexColors

/** Большая кнопка «Говорить». Пока открыта голосовая панель, кнопка приглушена: волна и микрофон уже там. */
@Composable
fun MicButton(description: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val phase by rememberInfiniteTransition(label = "wave").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 4_000, easing = LinearEasing)),
        label = "phase",
    )
    val look = modifier.widthIn(max = 420.dp).fillMaxWidth().height(172.dp).alpha(if (enabled) 1f else 0.35f)
    Box(look, contentAlignment = Alignment.Center) {
        if (enabled) Canvas(Modifier.fillMaxWidth().height(96.dp)) {
            val colors = listOf(LexColors.Primary.copy(alpha = 0.45f), LexColors.Primary.copy(alpha = 0.22f))
            colors.forEachIndexed { index, color ->
                val path = Path()
                var x = 0f
                while (x <= size.width) {
                    val share = x / size.width
                    // У краёв экрана волна затухает, за кнопкой её не видно.
                    val envelope = sin(PI * share).toFloat()
                    val angle = 2 * PI * (share * 3 + phase + index * 0.35)
                    val y = size.height / 2 + sin(angle).toFloat() * envelope * size.height * (0.30f - index * 0.08f)
                    if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                    x += 4f
                }
                drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
            }
        }
        Box(Modifier.size(164.dp).clip(CircleShape).background(Color(0xFFE6EDFE)))
        Box(Modifier.size(140.dp).clip(CircleShape).background(Color(0xFFCFDDFE)))
        Box(
            Modifier
                .size(116.dp)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color(0xFF3B78FF), LexColors.PrimaryDark)))
                .clickable(enabled, onClickLabel = description, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_mic), description, Modifier.size(52.dp), tint = Color.White)
        }
    }
}
