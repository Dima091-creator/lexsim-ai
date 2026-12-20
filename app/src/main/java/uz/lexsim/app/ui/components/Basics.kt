package uz.lexsim.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import uz.lexsim.app.R
import uz.lexsim.app.ui.theme.LexColors

@Composable
fun LexCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color = LexColors.Surface,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    val border = BorderStroke(1.dp, LexColors.Line.copy(alpha = 0.7f))
    val body: @Composable () -> Unit = { Column(Modifier.padding(padding), content = content) }
    if (onClick == null) {
        Surface(modifier, shape = shape, color = color, border = border, content = body)
    } else {
        Surface(onClick, modifier, shape = shape, color = color, border = border, content = body)
    }
}

/** Прокручиваемый экран: содержимое по центру и не шире удобного для чтения. */
@Composable
fun ScreenColumn(
    modifier: Modifier = Modifier,
    maxWidth: Dp = 720.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier.fillMaxSize().verticalScroll(rememberScrollState()), Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = maxWidth).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
fun TopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = if (onBack == null) 16.dp else 4.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onBack) {
                Icon(painterResource(R.drawable.ic_back), stringResource(R.string.action_back), tint = LexColors.Ink)
            }
        }
        Text(
            title,
            Modifier.weight(1f).padding(vertical = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        actions()
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.padding(top = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
fun IconTile(@DrawableRes icon: Int, size: Dp = 44.dp, tint: Color = LexColors.Primary, color: Color = LexColors.PrimarySoft) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(color),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), null, Modifier.size(size * 0.52f), tint = tint)
    }
}

@Composable
fun Tag(text: String, color: Color = LexColors.PrimarySoft, ink: Color = LexColors.PrimaryDark) {
    Text(
        text,
        Modifier.clip(CircleShape).background(color).padding(horizontal = 10.dp, vertical = 4.dp),
        color = ink,
        style = MaterialTheme.typography.labelMedium,
    )
}

/** Пометка на всём, что ещё не заменено проверенными данными. */
@Composable
fun DemoNote(text: String = stringResource(R.string.demo_note), modifier: Modifier = Modifier) {
    Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_info), null, Modifier.size(16.dp), tint = LexColors.InkSoft)
        Text(text, color = LexColors.InkSoft, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun ProgressLine(done: Int, total: Int, modifier: Modifier = Modifier) {
    val share = if (total == 0) 0f else (done.toFloat() / total).coerceIn(0f, 1f)
    Box(modifier.fillMaxWidth().heightIn(min = 8.dp).clip(CircleShape).background(LexColors.PrimarySoft)) {
        if (share > 0f) {
            Box(Modifier.fillMaxWidth(share).heightIn(min = 8.dp).clip(CircleShape).background(LexColors.Primary))
        }
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick,
        modifier.fillMaxWidth().heightIn(min = 52.dp),
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
    ) {
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
) {
    OutlinedButton(
        onClick,
        modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = LexColors.PrimaryDark),
        border = BorderStroke(1.dp, LexColors.Primary.copy(alpha = 0.4f)),
    ) {
        if (icon != null) {
            Icon(painterResource(icon), null, Modifier.padding(end = 8.dp).size(20.dp))
        }
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall)
    }
}

/** Читает вслух текст рядом с собой. */
@Composable
fun ListenButton(onClick: () -> Unit) {
    IconButton(onClick) {
        Icon(painterResource(R.drawable.ic_sound), stringResource(R.string.voice_listen), tint = LexColors.Primary)
    }
}

/** Строка списка: значок, заголовок, пояснение и стрелка. */
@Composable
fun ListRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    subtitle: String? = null,
    selected: Boolean = false,
    @DrawableRes trailing: Int? = R.drawable.ic_next,
) {
    LexCard(
        modifier.fillMaxWidth(),
        onClick = onClick,
        color = if (selected) LexColors.PrimarySoft else LexColors.Surface,
        padding = PaddingValues(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            if (icon != null) IconTile(icon, color = if (selected) LexColors.Surface else LexColors.PrimarySoft)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (subtitle != null) {
                    Text(subtitle, color = LexColors.InkSoft, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (trailing != null) {
                Icon(painterResource(trailing), null, Modifier.size(20.dp), tint = LexColors.InkSoft)
            }
        }
    }
}

@Composable
fun EmptyState(
    @DrawableRes icon: Int,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterHorizontally,
    ) {
        IconTile(icon, 72.dp)
        Spacer(Modifier.size(4.dp))
        Text(title, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
        Text(
            text,
            Modifier.widthIn(max = 420.dp),
            color = LexColors.InkSoft,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge,
        )
        Box(Modifier.widthIn(max = 420.dp)) { action() }
    }
}
