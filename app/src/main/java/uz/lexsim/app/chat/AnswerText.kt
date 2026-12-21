package uz.lexsim.app.chat

import android.content.Context
import android.content.res.Configuration
import java.util.Locale
import uz.lexsim.app.R
import uz.lexsim.app.ai.AnswerKind
import uz.lexsim.app.ai.LawAnswer
import uz.lexsim.app.law.LawBase
import uz.lexsim.app.settings.AppLanguage

/** Ответ одним текстом, на языке вопроса, даже если приложение открыто на другом языке. */
class AnswerText(context: Context, private val answer: LawAnswer, private val laws: LawBase?) {
    private val language = if (answer.russian) AppLanguage.RU else AppLanguage.UZ
    private val strings = context.createConfigurationContext(
        Configuration().apply { setLocale(Locale.forLanguageTag(language.tag)) },
    )

    fun adviceNotice(): String = strings.getString(R.string.chat_advice_notice)

    fun forListening(): String = (main(numbered = false) + sources { act, article -> "$act, $article." }).joinToString("\n")

    fun forSharing(question: String): String = (
        listOf(question) + main(numbered = true) +
            sources { act, article -> strings.getString(R.string.source_title, act) + ", " + article } +
            strings.getString(R.string.chat_disclaimer)
        ).joinToString("\n")

    private fun main(numbered: Boolean): List<String> = when (answer.kind) {
        AnswerKind.LOCAL -> listOf(strings.getString(R.string.chat_local_summary), answer.right)
        AnswerKind.ADVICE -> listOf(adviceNotice(), answer.right)
        AnswerKind.NOT_FOUND -> listOf(strings.getString(R.string.chat_no_answer))
        AnswerKind.ARTICLES -> listOf(strings.getString(R.string.chat_only_articles))
        AnswerKind.RATE_LIMITED -> listOf(strings.getString(R.string.chat_rate_limited))
        AnswerKind.UNAVAILABLE -> listOf(strings.getString(R.string.chat_unavailable))
        AnswerKind.ANSWER -> listOf(answer.right) +
            answer.steps.mapIndexed { index, step -> if (numbered) "${index + 1}. $step" else step } +
            listOf(answer.where).filter(String::isNotEmpty)
    }

    private fun sources(line: (String, String) -> String): List<String> =
        answer.sources.mapNotNull { laws?.article(it) }.map {
            line(it.act.short(answer.russian), strings.getString(R.string.article_heading, it.number))
        }
}
