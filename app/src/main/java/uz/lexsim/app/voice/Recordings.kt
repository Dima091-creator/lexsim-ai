package uz.lexsim.app.voice

import android.content.res.AssetManager
import java.io.FileNotFoundException

/** Записанная фраза Мадины. [levels] — громкость от 0 до 1 через каждые [STEP_MILLIS] мс. */
class Recording(val asset: String, private val levels: List<Float>) {
    fun levelAt(millis: Long): Float {
        val index = (millis / STEP_MILLIS).toInt()
        // Соседние значения сглаживают резкие одиночные пики.
        return at(index) * 0.6f + at(index + 1) * 0.25f + at(index - 1) * 0.15f
    }

    private fun at(index: Int): Float = levels.getOrElse(index) { 0f }

    private companion object {
        const val STEP_MILLIS = 50
    }
}

/**
 * Записи голоса от автора APK «LexSim AI» лежат в `src/debug/assets/madina`.
 *
 * ТОЛЬКО ДЛЯ РАЗРАБОТКИ, НУЖНО РАЗРЕШЕНИЕ АВТОРА. В выпуск они не попадают: там файла нет,
 * [find] возвращает `null`, и тот же текст читает системный голос.
 */
class Recordings(private val assets: AssetManager) {
    fun find(name: String): Recording? = try {
        val levels = assets.open("madina/$name.levels").bufferedReader().use { it.readText() }
        Recording("madina/$name.mp3", levels.trim().split(',').map { it.toInt() / 100f })
    } catch (_: FileNotFoundException) {
        null
    }

    companion object {
        /** Слово в слово `home_greeting_title` и `home_greeting_text` на узбекском. */
        const val GREETING_UZ = "hello"
    }
}
