package uz.lexsim.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object LexColors {
    val Primary = Color(0xFF1E5EFF)
    val PrimaryDark = Color(0xFF0A3FCC)
    val PrimarySoft = Color(0xFFE4ECFF)
    val Navy = Color(0xFF0B2254)
    val Background = Color(0xFFF3F6FE)
    val Surface = Color(0xFFFFFFFF)
    val Field = Color(0xFFEEF2FC)
    val Line = Color(0xFFDDE5F7)
    val Ink = Color(0xFF0E1A33)
    val InkSoft = Color(0xFF526079)
    val Good = Color(0xFF15803D)
    val GoodSoft = Color(0xFFE5F6EB)
    val Warning = Color(0xFFE09B12)
    val Bad = Color(0xFFC62F2F)
    val BadSoft = Color(0xFFFDEBEA)
}

private val scheme = lightColorScheme(
    primary = LexColors.Primary,
    onPrimary = Color.White,
    primaryContainer = LexColors.PrimarySoft,
    onPrimaryContainer = LexColors.Navy,
    secondary = LexColors.Navy,
    onSecondary = Color.White,
    secondaryContainer = LexColors.PrimarySoft,
    onSecondaryContainer = LexColors.Primary,
    background = LexColors.Background,
    onBackground = LexColors.Ink,
    surface = LexColors.Surface,
    onSurface = LexColors.Ink,
    surfaceVariant = LexColors.Field,
    onSurfaceVariant = LexColors.InkSoft,
    outline = LexColors.Line,
    outlineVariant = LexColors.Line,
    error = LexColors.Bad,
)

private fun style(size: Int, line: Int, weight: FontWeight) =
    TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

private val typography = Typography(
    headlineMedium = style(26, 32, FontWeight.Bold),
    headlineSmall = style(22, 28, FontWeight.Bold),
    titleLarge = style(20, 26, FontWeight.Bold),
    titleMedium = style(16, 22, FontWeight.SemiBold),
    titleSmall = style(14, 19, FontWeight.SemiBold),
    bodyLarge = style(16, 24, FontWeight.Normal),
    bodyMedium = style(14, 20, FontWeight.Normal),
    bodySmall = style(13, 18, FontWeight.Normal),
    labelLarge = style(16, 20, FontWeight.SemiBold),
    labelMedium = style(12, 16, FontWeight.Medium),
    labelSmall = style(11, 14, FontWeight.Medium),
)

private val shapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun LexSimTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, shapes = shapes, content = content)
}
