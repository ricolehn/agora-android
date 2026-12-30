package org.agora.app.ui.ai

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.agora.app.AppContainer
import org.agora.app.R
import org.agora.app.data.AiConversation
import org.agora.app.data.AiFile
import org.agora.app.data.AiMessage
import org.agora.app.data.AiStoredChat
import org.agora.app.data.LocalCopies
import org.agora.app.data.aiConversation
import org.agora.app.data.aiFileUrl
import org.agora.app.data.askAi
import org.agora.app.data.remote.AiChunk
import org.agora.app.data.remote.AiTimeoutException
import org.agora.app.data.remote.ApiException
import java.io.File

/**
 * One message; a question has its [files]. A reply records when it started and, once the first words of the answer
 * came, how long the model thought ([thoughtMs]); [errorText] is the app's own message for a failed reply (else the
 * server's in [content]). [steps]: its work in order - thoughts, notes on the way and, from server CALDERA on, the
 * lookups the server made for it ([lookups] of them); [content] is the text after the last lookup, the answer.
 * [key]: its own number on this page. [fresh]: said just now - it glides in, one of a stored conversation is there.
 */
data class AiEntry(
    val key: Int,
    val role: String,
    val content: String,
    val files: List<AiFile> = emptyList(),
    val steps: List<AiStep> = emptyList(),
    val lookups: Int = 0,
    val streaming: Boolean = false,
    val error: Boolean = false,
    val startedAt: Long = 0,
    val thoughtMs: Long? = null,
    @param:StringRes val errorText: Int? = null,
    val fresh: Boolean = true
)

/** A reply split into the answer and the thought process; [open]: a `<think>` block is still running. */
data class ThinkingSplit(val answer: String, val thinking: String, val open: Boolean)

private val THINK_BLOCK = Regex("<(think|thought)>([\\s\\S]*?)(</\\1>|$)", RegexOption.IGNORE_CASE)
/** The start of a tag cut off at the end of what has come so far ("<thi"), not shown while it streams. */
private val PARTIAL_TAG = Regex("</?(?:think|thought)?$|</?(?:t|th|thi|thin|tho|thou|thoug|though)$", RegexOption.IGNORE_CASE)

/** Separates inline `<think>…</think>` / `<thought>…</thought>` blocks (and reasoning sent apart) from the answer. */
fun splitThinkingFull(content: String, reasoning: String = ""): ThinkingSplit {
    var open = false
    val inline = StringBuilder()
    val answer = THINK_BLOCK.replace(content) { match ->
        inline.append(match.groupValues[2].trim()).append('\n')
        if (match.groupValues[3].isEmpty()) open = true
        ""
    }.replace(PARTIAL_TAG, "").trim()
    val thinking = listOf(reasoning.trim(), inline.toString().trim()).filter { it.isNotBlank() }.joinToString("\n\n")
    return ThinkingSplit(answer, thinking, open)
}

fun splitThinking(content: String): Pair<String, String> = splitThinkingFull(content).let { it.answer to it.thinking }

/**
 * The chat. From server DRAGON BONE CATACOMBS on the server keeps the conversations: a question goes out alone, with
 * the id of the one it belongs to ([conversation]) and its files ([attachments]), and an earlier one opens again
 * ([conversations]). Servers of earlier versions get everything said so far with every question; the conversation then
 * lives in this page alone. [saved]: what is there again after the system closed the app, while the camera was open, say.
 */
class AiChatViewModel(private val c: AppContainer, context: Context, private val saved: SavedStateHandle) : ViewModel() {
    private var keys = 0
    private val _entries = MutableStateFlow<List<AiEntry>>(emptyList())
    val entries = _entries.asStateFlow()
    private val _busy = MutableStateFlow(false)
    /** The AI is answering. */
    val busy = _busy.asStateFlow()
    private val _opening = MutableStateFlow(false)
    /** The conversation of a chat the system had closed is on its way back. */
    val opening = _opening.asStateFlow()
    private val _notices = MutableSharedFlow<AiNotice>(extraBufferCapacity = 4)
    val notices = _notices.asSharedFlow()

    /** The stored conversation the chat is in (null: a new one - it is stored with its first answer). */
    val conversation = saved.getStateFlow<String?>(CONVERSATION, null)

    /** What is typed. */
    var input by mutableStateOf(saved.get<String>(INPUT).orEmpty())
        private set

    val pictures = AiPictures(c.repo)
    val attachments = AiAttachments(c, context, viewModelScope, pictures, saved, ::say)
    val conversations = AiConversations(c.repo, viewModelScope, open = { show(c.repo.aiConversation(it)) }, deleted = ::forget)
    /** The camera's photos and the PDFs that are opened. */
    val copies = LocalCopies(context, c.api, "ai")

    private var job: Job? = null
    /** Counts the chats this page has shown: an answer that belongs to one before has nothing more to say here. */
    private var chat = 0

    init {
        conversation.value?.let(::reopen)
    }

    /** Says something in the snackbar of the page. */
    fun say(notice: AiNotice) {
        _notices.tryEmit(notice)
    }

    fun type(text: String) {
        input = text
        saved[INPUT] = text
    }

    /** Asks what is typed, or [idea] of the start page, with the attached files. */
    fun send(idea: String? = null) {
        val text = (idea ?: input).trim()
        if (_busy.value || _opening.value || (text.isEmpty() && attachments.files.value.isEmpty())) return
        if (attachments.onTheWay) return say { it.getString(R.string.ai_file_wait) }
        val files = attachments.take()
        if (idea == null) type("")
        val before = _entries.value.filter { !it.error }
        val question = AiEntry(++keys, "user", text, files)
        val started = System.currentTimeMillis()
        _entries.value = before + question + AiEntry(++keys, "assistant", "", streaming = true, startedAt = started)
        _busy.value = true
        val keeps = c.store.data.value.ai.conversations
        val own = chat
        // A server that keeps the conversation gets to finish the answer although the page is left meanwhile
        job = (if (keeps) c.appScope else viewModelScope).launch(Dispatchers.Main.immediate) {
            val work = AiReplyWork()
            var thoughtMs: Long? = null
            var drawn = 0L
            // Long thoughts come in many small pieces: the reply is redrawn at most about once per frame
            fun draw(streaming: Boolean) {
                if (thoughtMs == null) {
                    val split = splitThinkingFull(work.content)
                    if (split.answer.isNotEmpty() && !split.open) thoughtMs = System.currentTimeMillis() - started
                }
                _entries.update { list ->
                    val last = list.lastOrNull() ?: return@update list
                    list.dropLast(1) + last.copy(content = work.content, steps = work.steps, lookups = work.lookups, streaming = streaming, thoughtMs = thoughtMs)
                }
                drawn = System.currentTimeMillis()
            }
            try {
                var stored: AiConversation? = null
                var complete = false
                var notStored = false
                val answer = if (keeps) c.repo.askAi(conversation.value, text, files)
                    // The model gets the answers without their thoughts (like the web app)
                    else c.repo.askAi((before + question).map { AiMessage(it.role, if (it.role == "user") it.content else splitThinking(it.content).first) })
                answer.collect { chunk ->
                    when (chunk) {
                        is AiChunk.Stored -> stored = chunk.conversation
                        AiChunk.NotStored -> notStored = true
                        AiChunk.End -> complete = true
                        // A lookup (server CALDERA): what was written before it was a note on the way, the AI works on
                        is AiChunk.Lookup -> {
                            work.add(chunk)
                            thoughtMs = null
                            draw(streaming = true)
                        }
                        else -> {
                            work.add(chunk)
                            if (System.currentTimeMillis() - drawn >= FRAME_MS) draw(streaming = true)
                        }
                    }
                }
                // A model that only thought (or a connection that ended early) gave no answer: say so
                if (splitThinkingFull(work.content).answer.isBlank()) {
                    throw EmptyReply(if (work.steps.isNotEmpty() || splitThinking(work.content).second.isNotBlank()) R.string.ai_only_thought else R.string.ai_no_answer)
                }
                draw(streaming = false)
                val now = stored
                when {
                    !keeps -> Unit
                    now != null -> {
                        saved[CONVERSATION] = now.id
                        conversations.wentOn(now)
                    }
                    notStored || !complete -> say { it.getString(R.string.ai_not_saved) }
                    // Deleted while the AI answered: the next question begins a new conversation
                    else -> saved[CONVERSATION] = null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val known = when (e) {
                    is EmptyReply -> e.text
                    is AiTimeoutException -> R.string.ai_timeout
                    else -> null
                }
                _entries.update { list -> list.dropLast(2) + AiEntry(++keys, "assistant", e.message.orEmpty(), error = true, errorText = known) }
                // The question can be asked again: it is back in the input with its files, before what was typed meanwhile
                type(listOf(text, input).filter { it.isNotBlank() }.joinToString("\n\n"))
                attachments.giveBack(files)
                // The conversation was deleted on another device: the question can begin a new one
                if (keeps && (e as? ApiException)?.status == 404) saved[CONVERSATION] = null
                // The model may read no pictures: the chat then offers to attach none, and the question goes on without
                if (files.isNotEmpty()) viewModelScope.launch {
                    c.store.refreshAi()
                    attachments.dropUnreadable()
                }
            } finally {
                if (own == chat) _busy.value = false
            }
        }
    }

    /** A new chat; an answer still coming in is cancelled. What is typed and attached stays, for the first question. */
    fun clear() {
        begin(null, emptyList())
    }

    private fun begin(id: String?, entries: List<AiEntry>) {
        chat++
        job?.cancel()
        _busy.value = false
        saved[CONVERSATION] = id
        _entries.value = entries
    }

    private fun show(stored: AiStoredChat) =
        begin(stored.id, stored.messages.map { AiEntry(++keys, it.role, it.content, it.files, fresh = false) })

    /** The stored conversation [id] was deleted (null: all of them): the chat that shows it starts anew. */
    private fun forget(id: String?) {
        val open = conversation.value
        if (open != null && (id == null || id == open)) clear()
    }

    private fun reopen(id: String) {
        _opening.value = true
        viewModelScope.launch {
            try {
                show(c.repo.aiConversation(id))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                clear()
                say(failure(e, R.string.ai_conversation_failed))
            } finally {
                _opening.value = false
            }
        }
    }

    /** A PDF of a message on this device, for the viewer and for other apps. */
    suspend fun localCopy(file: AiFile, progress: (Long, Long) -> Unit = { _, _ -> }): File =
        copies.of(file.id, file.name, file.size, c.repo.aiFileUrl(file), progress)

    private class EmptyReply(@param:StringRes val text: Int) : Exception()

    private companion object {
        const val FRAME_MS = 16L
        const val CONVERSATION = "conversation"
        const val INPUT = "input"
    }
}
