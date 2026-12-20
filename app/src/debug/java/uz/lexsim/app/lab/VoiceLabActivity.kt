package uz.lexsim.app.lab

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import uz.lexsim.app.LexSimApplication
import uz.lexsim.app.ui.components.LexCard
import uz.lexsim.app.ui.components.PrimaryButton
import uz.lexsim.app.ui.components.ScreenColumn
import uz.lexsim.app.ui.components.SecondaryButton
import uz.lexsim.app.ui.components.SectionTitle
import uz.lexsim.app.ui.components.TopBar
import uz.lexsim.app.ui.theme.LexColors
import uz.lexsim.app.ui.theme.LexSimTheme

class VoiceLabModel(app: Application) : AndroidViewModel(app) {
    val lab = VoiceLab(app, (app as LexSimApplication).voiceCore)
}

/** Экран владельца: записать фразы и сравнить движки на своём голосе. Есть только в debug-сборке. */
class VoiceLabActivity : ComponentActivity() {
    private val model: VoiceLabModel by viewModels()
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val app = application as LexSimApplication
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            permission.launch(Manifest.permission.RECORD_AUDIO)
        }
        setContent {
            LexSimTheme {
                Surface(Modifier.safeDrawingPadding(), color = LexColors.Background) {
                    LabScreen(model.lab, app.voiceCore::useSystemRecognition, ::finish)
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) model.lab.stopRecording()
    }
}

@Composable
fun LabScreen(lab: VoiceLab, onSystemRecognition: (Boolean) -> Unit, onBack: () -> Unit) {
    var index by remember { mutableIntStateOf(prompts.indexOfFirst { it.id !in lab.recorded }.coerceAtLeast(0)) }
    var system by remember { mutableStateOf(false) }
    val prompt = prompts[index]
    Column {
        TopBar("Проверка распознавания", onBack)
        ScreenColumn {
            LexCard(Modifier.fillMaxWidth()) {
                Text(
                    "${index + 1} из ${prompts.size} · ${prompt.speech.label}" +
                        if (prompt.id in lab.recorded) " · записано" else "",
                    color = LexColors.InkSoft,
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(prompt.text, style = MaterialTheme.typography.titleLarge)
            }
            if (lab.isRecording) {
                PrimaryButton("Готово", lab::finishRecording)
            } else {
                PrimaryButton(
                    if (prompt.id in lab.recorded) "Записать заново" else "Записать",
                    { lab.record(prompt) { if (index < prompts.lastIndex) index++ } },
                    enabled = !lab.isMeasuring,
                )
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Назад", { if (index > 0 && !lab.isRecording) index-- }, Modifier.weight(1f))
                SecondaryButton("Дальше", { if (index < prompts.lastIndex && !lab.isRecording) index++ }, Modifier.weight(1f))
            }
            Text(lab.status, style = MaterialTheme.typography.bodyMedium)
            PrimaryButton(
                "Распознать всё (${lab.recorded.size})",
                lab::measureAll,
                enabled = lab.recorded.isNotEmpty() && !lab.isMeasuring && !lab.isRecording,
            )
            Summary(lab.results)
            SectionTitle("Запасное распознавание")
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Text(
                    "Во всём приложении слушает служба телефона. Звук может уходить в Google. До перезапуска.",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Switch(system, {
                    system = it
                    onSystemRecognition(it)
                })
            }
            SecondaryButton("Удалить записи с планшета", { if (!lab.isMeasuring && !lab.isRecording) lab.deleteRecordings() })
        }
    }
}

@Composable
private fun Summary(results: List<Measured>) {
    results.groupBy { it.prompt.speech to it.engine }.forEach { (key, rows) ->
        val (heard, failed) = rows.partition { it.failure == null }
        val percent = if (heard.isEmpty()) "—" else "${100 * heard.sumOf { it.errors } / heard.sumOf { it.words }} % ошибок"
        Text(
            "${key.first.label} · ${key.second}: $percent" + if (failed.isEmpty()) "" else ", без ответа: ${failed.size}",
            style = MaterialTheme.typography.titleSmall,
        )
    }
    results.forEach {
        LexCard(Modifier.fillMaxWidth()) {
            Text(
                "${it.prompt.id} · ${it.engine} · ошибок ${it.errors} из ${it.words} · ${it.millis} мс",
                color = LexColors.InkSoft,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(it.failure ?: it.heard, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
