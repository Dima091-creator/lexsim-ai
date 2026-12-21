package uz.lexsim.app.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.sin
import uz.lexsim.app.R
import uz.lexsim.app.ui.theme.LexColors
import uz.lexsim.app.voice.VoiceController
import uz.lexsim.app.voice.VoicePhase

private const val BARS = 16

/** Высота окна, ниже которой панель сжимается: телефон лежит на боку. */
private const val LOW_HEIGHT_DP = 500

/** Панель над меню: видно, что Мадина слушает, думает или говорит, а экран остаётся доступным. */
@Composable
fun VoicePanel(voice: VoiceController, modifier: Modifier = Modifier) {
    val phase = voice.phase
    if (phase == VoicePhase.IDLE) return
    val listening = phase == VoicePhase.LISTENING
    val low = LocalConfiguration.current.screenHeightDp < LOW_HEIGHT_DP
    val waveHeight = if (low) 60.dp else 88.dp
    Box(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = if (low) 4.dp else 8.dp), Alignment.Center) {
        Surface(
            Modifier.widthIn(max = 560.dp).fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = LexColors.Surface,
            border = BorderStroke(1.dp, LexColors.Line),
            shadowElevation = 3.dp,
        ) {
            Column(
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                Arrangement.spacedBy(8.dp),
                Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(title(phase)),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.titleMedium,
                )
                if (!low) Text(
                    stringResource(hint(voice)),
                    color = LexColors.InkSoft,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                )
                Box(Modifier.fillMaxWidth().height(waveHeight), Alignment.Center) {
                    Wave(voice, Modifier.fillMaxWidth().height(waveHeight))
                    RoundButton(
                        icon = if (listening) R.drawable.ic_check else R.drawable.ic_stop,
                        description = stringResource(if (listening) R.string.voice_finish else R.string.voice_stop),
                        onClick = { if (listening) voice.finishListening() else voice.stop() },
                    )
                }
                if (voice.heard.isNotEmpty() && phase.isInput) Heard(voice.heard, if (low) 48.dp else 96.dp)
                if (phase.isInput) {
                    Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                        SecondaryButton(stringResource(R.string.voice_cancel), voice::stop, Modifier.weight(1f).fillMaxHeight())
                        Button(
                            voice::finishListening,
                            Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp),
                            enabled = listening,
                            shape = RoundedCornerShape(16.dp),
                        ) { Text(stringResource(R.string.voice_done), style = MaterialTheme.typography.titleSmall) }
                    }
                } else {
                    SecondaryButton(stringResource(R.string.voice_stop), voice::stop, icon = R.drawable.ic_stop)
                }
            }
        }
    }
}

private fun title(phase: VoicePhase): Int = when (phase) {
    VoicePhase.PERMISSION -> R.string.voice_permission
    VoicePhase.IDLE, VoicePhase.STARTING -> R.string.voice_starting
    VoicePhase.LISTENING -> R.string.voice_listening
    VoicePhase.PROCESSING -> R.string.voice_processing
    VoicePhase.LOADING -> R.string.voice_loading
    VoicePhase.RECORDING -> R.string.voice_madina
    VoicePhase.READING -> R.string.voice_reading
}

private fun hint(voice: VoiceController): Int = when (voice.phase) {
    VoicePhase.PERMISSION -> R.string.voice_permission_hint
    VoicePhase.IDLE, VoicePhase.STARTING, VoicePhase.LOADING -> R.string.voice_wait
    VoicePhase.LISTENING -> R.string.voice_listening_hint
    VoicePhase.PROCESSING -> R.string.voice_processing_hint
    VoicePhase.RECORDING -> R.string.voice_madina_hint
    VoicePhase.READING -> if (voice.canStopByVoice) R.string.voice_stop_hint else R.string.voice_reading_hint
}

/** Видно последние слова: длинный рассказ прокручивается сам. */
@Composable
private fun Heard(text: String, maxHeight: Dp) {
    val scroll = rememberScrollState()
    LaunchedEffect(text, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Text(
        text,
        Modifier.fillMaxWidth().heightIn(max = maxHeight).verticalScroll(scroll),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyLarge,
    )
}

@Composable
private fun RoundButton(icon: Int, description: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF3B78FF), LexColors.PrimaryDark)))
            .clickable(onClickLabel = description, role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) {
        Icon(painterResource(icon), description, Modifier.size(26.dp), tint = Color.White)
    }
}

/** Кольцо и две зеркальные группы столбиков. Форма и движение повторяют панель из APK друга. */
@Composable
private fun Wave(voice: VoiceController, modifier: Modifier) {
    // Если в Android отключены анимации, волна стоит и меняется только от громкости микрофона.
    val animated = remember { ValueAnimator.areAnimatorsEnabled() }
    var time by remember { mutableFloatStateOf(0f) }
    var smooth by remember { mutableFloatStateOf(0f) }
    if (animated) LaunchedEffect(voice) {
        while (true) withInfiniteAnimationFrameMillis { millis ->
            val now = (millis % 3_600_000L).toFloat()
            val target = voice.level() ?: idleLevel(voice.phase, now)
            // Быстро вверх, медленно вниз: так волна похожа на речь, а не на дрожь.
            smooth += (target - smooth) * if (target > smooth) 0.5f else 0.2f
            time = now
        }
    }
    Canvas(modifier) {
        val shown = if (animated) smooth else voice.level() ?: 0.2f
        val ring = size.height * 0.43f
        drawCircle(LexColors.PrimarySoft.copy(alpha = 0.5f + shown * 0.5f), ring * (0.9f + shown * 0.25f))
        drawCircle(
            LexColors.Primary.copy(alpha = 0.25f + shown * 0.5f),
            ring * (0.9f + shown * 0.25f),
            style = Stroke(2.dp.toPx()),
        )
        bars(shown, time, ring * 1.3f)
    }
}

/** Движение там, где громкость неизвестна: система не сообщает громкость своего голоса. */
private fun idleLevel(phase: VoicePhase, now: Float): Float = when (phase) {
    VoicePhase.READING -> 0.26f + 0.1f * sin(now * 0.007f) * sin(now * 0.0023f)
    VoicePhase.PROCESSING -> 0.08f + 0.05f * sin(now * 0.004f)
    else -> 0.06f + 0.03f * sin(now * 0.003f)
}

private fun DrawScope.bars(level: Float, time: Float, gap: Float) {
    val step = (size.width / 2 - gap) / BARS
    val width = minOf(step * 0.6f, 5.dp.toPx())
    for (index in 0 until BARS) {
        val near = 1f - index / (BARS - 1f)
        val ripple = 0.72f + 0.28f * sin(time * 0.006f + index * 0.62f)
        val height = size.height * 0.86f * (0.06f + 0.94f * level * (0.25f + 0.75f * near) * ripple)
        val color = LexColors.Primary.copy(alpha = 0.3f + 0.7f * near)
        for (side in listOf(-1, 1)) {
            val x = size.width / 2 + side * (gap + step * (index + 0.5f))
            drawRoundRect(
                color,
                Offset(x - width / 2, (size.height - height) / 2),
                Size(width, height),
                CornerRadius(width / 2),
            )
        }
    }
}
