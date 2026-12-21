package uz.lexsim.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.lexsim.app.ai.AnswerKind
import uz.lexsim.app.ai.LawAnswer
import uz.lexsim.app.chat.Chat
import uz.lexsim.app.chat.ChatHistory
import uz.lexsim.app.chat.ChatStore
import uz.lexsim.app.chat.Exchange
import uz.lexsim.app.law.LawText

enum class Rating { LIKE, DISLIKE }

/** Состояние, которое должно пережить поворот экрана и смену языка. */
class AppViewModel(
    private val saved: SavedStateHandle = SavedStateHandle(),
    private val store: ChatStore? = null,
    private val correctSpeech: (String) -> String = { it },
    /** Отвечает на вопрос с учётом предыдущего. Ходит в сеть и на диск. */
    private val answer: (question: String, previous: String?) -> LawAnswer = { question, _ ->
        LawAnswer(AnswerKind.NOT_FOUND, LawText.isRussian(question))
    },
) : ViewModel() {
    /** Разговоры, новые сверху. */
    val chats = mutableStateListOf<Chat>()

    /** Номера вопросов, ответы на которые человек сохранил. */
    val favorites = mutableStateListOf<String>()

    /** `null` означает новый пустой разговор. */
    var conversationId: String? by mutableStateOf(saved["chat"])
        private set

    /** Текст в поле чата: то, что набрано или надиктовано, но ещё не отправлено. */
    var draft: String by mutableStateOf(saved["draft"] ?: "")
        private set

    /** Вопрос надиктован, значит и ответить надо голосом. */
    private var isDictated = false
    private var revision = 0L
    private var originalDraft by mutableStateOf<String?>(saved["originalDraft"])
    val canUndoCorrection get() = originalDraft != null
    var checkingSpeech by mutableStateOf(false)
        private set

    fun undoCorrection() {
        originalDraft?.let(::edit)
    }

    private fun invalidateCorrection() {
        revision++
        checkingSpeech = false
        originalDraft = null
        saved.remove<String>("originalDraft")
    }

    /** Ответ на голосовой вопрос, который пора прочитать. */
    var toSpeak: LawAnswer? by mutableStateOf(null)
        private set

    /** Голосовой вопрос готов: пора показать чат, где бы человек ни находился. */
    var chatRequested by mutableStateOf(false)
        private set

    /** По одной записи за раз, иначе старая история могла бы лечь поверх новой. */
    private val saving = Dispatchers.IO.limitedParallelism(1)

    private var dictationStartsConversation = false

    val ratings = mutableStateMapOf<String, Rating>()

    init {
        store?.load()?.let {
            chats += it.chats
            favorites += it.favorites
        }
        if (chats.none { it.id == conversationId }) conversationId = null
    }

    fun openConversation(id: String?) {
        if (conversationId != id) invalidateCorrection()
        conversationId = id
        saved["chat"] = id
    }

    fun exchangesIn(id: String?): List<Exchange> = chats.find { it.id == id }?.exchanges.orEmpty()

    /** Мадина ещё ищет ответ в открытом разговоре. */
    val isAnswering: Boolean get() = exchangesIn(conversationId).any { it.answer == null }

    fun edit(text: String) {
        invalidateCorrection()
        draft = text
        saved["draft"] = text
        if (text.isBlank()) isDictated = false
    }

    /** С главной голосовой вопрос начинает новый разговор, из чата продолжает открытый. */
    fun startDictation(newConversation: Boolean) {
        invalidateCorrection()
        dictationStartsConversation = newConversation
        toSpeak = null
    }

    /** Добавляет услышанное к уже набранному тексту, чтобы ничего не потерять. */
    fun dictate(text: String, cloudUzbek: Boolean = false) {
        if (dictationStartsConversation) openConversation(null)
        val before = draft.trimEnd()
        fun appendSpeech(part: String) = if (before.isEmpty()) part.replaceFirstChar(Char::uppercaseChar) else "$before $part"
        edit(appendSpeech(text))
        isDictated = true
        chatRequested = true
        if (!cloudUzbek) return
        val expected = revision
        checkingSpeech = true
        viewModelScope.launch {
            val corrected = withContext(Dispatchers.IO) { correctSpeech(text) }
            if (revision != expected) return@launch
            checkingSpeech = false
            val replacement = appendSpeech(corrected)
            if (corrected.isBlank() || replacement == draft) return@launch
            val original = draft
            edit(replacement)
            originalDraft = original
            saved["originalDraft"] = original
        }
    }

    fun chatOpened() {
        chatRequested = false
    }

    fun sendDraft() {
        if (send(draft, isDictated)) edit("")
    }

    /** Возвращает `false`, если отправлять нечего или предыдущий ответ ещё готовится. */
    fun send(text: String, aloud: Boolean = false): Boolean {
        val question = text.trim()
        if (question.isEmpty() || isAnswering) return false
        val chat = conversationId ?: UUID.randomUUID().toString().also(::openConversation)
        val previous = exchangesIn(chat).lastOrNull()?.question
        val exchange = Exchange(UUID.randomUUID().toString(), question, System.currentTimeMillis())
        replace(chat, exchangesIn(chat) + exchange)
        requestAnswer(chat, exchange, previous, aloud)
        return true
    }

    fun retry(id: String) {
        val chat = conversationId ?: return
        if (isAnswering) return
        val history = exchangesIn(chat)
        val index = history.indexOfFirst { it.id == id }
        val exchange = history.getOrNull(index) ?: return
        val pending = exchange.copy(answer = null)
        replace(chat, history.map { if (it.id == id) pending else it })
        requestAnswer(chat, pending, history.getOrNull(index - 1)?.question, false)
    }

    private fun requestAnswer(chat: String, exchange: Exchange, previous: String?, aloud: Boolean) {
        viewModelScope.launch {
            val reply = withContext(Dispatchers.IO) { answer(exchange.question, previous) }
            replace(chat, exchangesIn(chat).map { if (it.id == exchange.id) it.copy(answer = reply) else it })
            save()
            if (aloud) toSpeak = reply
        }
    }

    fun spoken() {
        toSpeak = null
    }

    fun rate(exchange: String, rating: Rating) {
        if (ratings[exchange] == rating) ratings.remove(exchange) else ratings[exchange] = rating
    }

    fun toggleFavorite(exchange: String) {
        if (!favorites.remove(exchange)) favorites.add(0, exchange)
        save()
    }

    /** Разговор, в котором был сохранённый вопрос. */
    fun chatOf(exchange: String): Chat? = chats.find { chat -> chat.exchanges.any { it.id == exchange } }

    private fun replace(id: String, exchanges: List<Exchange>) {
        chats.removeAll { it.id == id }
        chats.add(0, Chat(id, exchanges))
    }

    private fun save() {
        val history = ChatHistory(chats.toList(), favorites.toList())
        viewModelScope.launch(saving) { store?.save(history) }
    }
}
