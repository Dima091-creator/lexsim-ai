package uz.lexsim.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import uz.lexsim.app.data.DemoData

data class SentQuestion(val text: String, val time: String)

enum class Rating { LIKE, DISLIKE }

/** Состояние, которое должно пережить поворот экрана и смену языка. */
class AppViewModel(private val saved: SavedStateHandle = SavedStateHandle()) : ViewModel() {
    /** `null` означает новый пустой разговор. */
    var conversationId: String? by mutableStateOf(DemoData.conversations.first().id)
        private set

    /** Текст в поле чата: то, что набрано или надиктовано, но ещё не отправлено. */
    var draft: String by mutableStateOf(saved["draft"] ?: "")
        private set

    /** Вопрос надиктован, значит и ответить надо голосом. */
    private var isDictated = false

    /** Голосовой вопрос готов: пора показать чат, где бы человек ни находился. */
    var chatRequested by mutableStateOf(false)
        private set

    private var dictationStartsConversation = false

    val ratings = mutableStateMapOf<String, Rating>()
    val favorites = mutableStateListOf<String>()
    private val sent = mutableStateMapOf<String, List<SentQuestion>>()

    fun openConversation(id: String?) {
        conversationId = id
    }

    fun sentIn(id: String?): List<SentQuestion> = sent[id.orEmpty()].orEmpty()

    fun edit(text: String) {
        draft = text
        saved["draft"] = text
        if (text.isBlank()) isDictated = false
    }

    /** С главной голосовой вопрос начинает новый разговор, из чата продолжает открытый. */
    fun startDictation(newConversation: Boolean) {
        dictationStartsConversation = newConversation
    }

    /** Добавляет услышанное к уже набранному тексту, чтобы ничего не потерять. */
    fun dictate(text: String) {
        if (dictationStartsConversation) openConversation(null)
        val before = draft.trimEnd()
        edit(if (before.isEmpty()) text.replaceFirstChar(Char::uppercaseChar) else "$before $text")
        isDictated = true
        chatRequested = true
    }

    fun chatOpened() {
        chatRequested = false
    }

    /** Отправляет текст из поля. Возвращает `true`, если ответ надо прочитать вслух. */
    fun sendDraft(): Boolean {
        val aloud = isDictated
        if (!send(draft)) return false
        edit("")
        return aloud
    }

    /** Возвращает `false`, если вопрос пустой и отправлять нечего. */
    fun send(text: String): Boolean {
        val question = text.trim()
        if (question.isEmpty()) return false
        val time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
        sent[conversationId.orEmpty()] = sentIn(conversationId) + SentQuestion(question, time)
        return true
    }

    fun rate(conversation: String, rating: Rating) {
        if (ratings[conversation] == rating) ratings.remove(conversation) else ratings[conversation] = rating
    }

    fun toggleFavorite(conversation: String) {
        if (!favorites.remove(conversation)) favorites.add(conversation)
    }
}
