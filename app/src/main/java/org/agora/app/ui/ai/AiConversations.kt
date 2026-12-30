package org.agora.app.ui.ai

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.agora.app.R
import org.agora.app.data.AgoraRepository
import org.agora.app.data.AiConversation
import org.agora.app.data.aiConversations
import org.agora.app.data.deleteAiConversation
import org.agora.app.data.deleteAiConversations
import org.agora.app.data.remote.ApiException
import org.agora.app.ui.components.AgoraSheet
import org.agora.app.ui.components.ButtonLabel
import org.agora.app.ui.components.ConfirmSheet
import org.agora.app.ui.components.EmptyState
import org.agora.app.ui.components.LoadingBox
import org.agora.app.ui.components.SecondaryButton
import org.agora.app.ui.components.fullBleed
import org.agora.app.ui.components.rememberSheetController
import org.agora.app.ui.theme.Agora
import org.agora.app.util.Dates
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// The stored conversations (server DRAGON BONE CATACOMBS; web: features/ai/conversations.ts): the list behind the clock
// of the chat's header. Everyone has only their own.

/**
 * The list as it shows: [shown] the newest conversations (null: not loaded yet), [more]: there are older ones.
 * [problem]: what went wrong last - it stands in the list, a snackbar would show behind the sheet. [busy]: what runs, a
 * conversation being opened or deleted (its id), [MORE] or [ALL]; one thing at a time.
 */
data class AiConversationList(
    val shown: List<AiConversation>? = null,
    val more: Boolean = false,
    val problem: AiNotice? = null,
    val busy: String? = null
) {
    companion object {
        const val MORE = "more"
        const val ALL = "all"
    }
}

/** Reads and deletes them. [open] puts one into the chat, [deleted] tells it which one is gone (null: all of them). */
class AiConversations(
    private val repo: AgoraRepository,
    private val scope: CoroutineScope,
    private val open: suspend (String) -> Unit,
    private val deleted: (String?) -> Unit
) {
    private val _list = MutableStateFlow(AiConversationList())
    val list = _list.asStateFlow()
    private var loading: Job? = null

    /** Asks for the newest ones; those shown stay until they are there. */
    fun load() {
        loading?.cancel()
        _list.update { it.copy(problem = null) }
        loading = scope.launch {
            attempt(R.string.ai_conversations_failed) {
                val page = repo.aiConversations()
                _list.update { it.copy(shown = page.conversations, more = page.more) }
            }
        }
    }

    /** The next page: what the server has before the last one shown. */
    fun loadMore() = alone(AiConversationList.MORE) {
        attempt(R.string.ai_conversations_failed) {
            val before = _list.value.shown.orEmpty()
            val page = repo.aiConversations(before.lastOrNull()?.updatedAt)
            _list.update { it.copy(shown = (before + page.conversations).distinctBy(AiConversation::id), more = page.more) }
        }
    }

    /** Opens a conversation in the chat; false: it cannot be opened, the list says why. */
    suspend fun pick(id: String): Boolean {
        if (_list.value.busy != null) return false
        _list.update { it.copy(busy = id, problem = null) }
        try {
            return attempt(R.string.ai_conversation_failed, gone = id) { open(id) }
        } finally {
            _list.update { it.copy(busy = null) }
        }
    }

    fun delete(id: String) = alone(id) {
        attempt(R.string.ai_conversation_not_deleted) {
            try {
                repo.deleteAiConversation(id)
            } catch (e: ApiException) {
                // Gone already: as it should be
                if (e.status != 404) throw e
            }
            takeOut(id)
            deleted(id)
        }
    }

    fun deleteAll() = alone(AiConversationList.ALL) {
        attempt(R.string.ai_conversation_not_deleted) {
            repo.deleteAiConversations()
            _list.update { it.copy(shown = emptyList(), more = false) }
            deleted(null)
        }
    }

    /** A question and its answer were stored: their conversation is the newest one now. */
    fun wentOn(conversation: AiConversation) = _list.update { list ->
        list.copy(shown = list.shown?.let { shown -> listOf(conversation) + shown.filter { it.id != conversation.id } })
    }

    private fun takeOut(id: String) {
        _list.update { list -> list.copy(shown = list.shown?.filter { it.id != id }) }
        // The last one shown, but not the last one there is
        if (_list.value.let { it.more && it.shown?.isEmpty() == true }) load()
    }

    private fun alone(what: String, action: suspend () -> Unit) {
        if (_list.value.busy != null) return
        _list.update { it.copy(busy = what, problem = null) }
        scope.launch {
            try {
                action()
            } finally {
                _list.update { it.copy(busy = null) }
            }
        }
    }

    /** Runs [action]; when it fails the list says why, else [fallback]. [gone]: the conversation that may be deleted. */
    private suspend fun attempt(fallback: Int, gone: String? = null, action: suspend () -> Unit): Boolean = try {
        action()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Deleted on another device
        if (gone != null && (e as? ApiException)?.status == 404) takeOut(gone)
        _list.update { it.copy(problem = failure(e, fallback)) }
        false
    }
}

/** What a conversation is called in the list: its first question - or that it began with a picture. */
@Composable
private fun titleOf(conversation: AiConversation) = conversation.title.ifBlank { stringResource(R.string.ai_picture) }

/** When it went on last: "Today, 14:05", "Yesterday, 09:12", "Dec 24", "Nov 3, 2025". */
internal fun conversationTime(iso: String, context: Context, today: LocalDate = LocalDate.now()): String {
    val day = Dates.chatDate(iso) ?: return ""
    if (!day.isBefore(today.minusDays(1))) return "${Dates.chatDay(day, context)}, ${Dates.chatClock(iso)}"
    val locale = Dates.locale(context)
    val german = locale.language == "de"
    val pattern = if (day.year == today.year) (if (german) "d. MMM" else "MMM d") else if (german) "d. MMM yyyy" else "MMM d, yyyy"
    return day.format(DateTimeFormatter.ofPattern(pattern, locale))
}

/** The list as a sheet: a tap opens a conversation in the chat, the bin deletes it with its pictures and files. */
@Composable
fun AiConversationsSheet(vm: AiChatViewModel, onDismiss: () -> Unit) {
    val conversations = vm.conversations
    val list by conversations.list.collectAsStateWithLifecycle()
    val open by vm.conversation.collectAsStateWithLifecycle()
    val controller = rememberSheetController(onDismiss)
    // Closing the sheet takes back what was tapped: a conversation still on its way does not open any more
    val scope = rememberCoroutineScope()
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = list.shown
    LaunchedEffect(Unit) { conversations.load() }

    AgoraSheet(
        title = stringResource(R.string.ai_conversations),
        subtitle = stringResource(R.string.ai_conversations_private),
        icon = Icons.Outlined.Schedule,
        iconTint = aiColors().accent,
        controller = controller,
        onDismiss = onDismiss,
        actions = if (shown.isNullOrEmpty()) null else ({
            TextButton(
                onClick = { asking = AiConversationList.ALL }, enabled = list.busy != AiConversationList.ALL,
                colors = ButtonDefaults.textButtonColors(contentColor = Agora.colors.danger)
            ) { Text(stringResource(R.string.ai_conversations_delete_all)) }
        })
    ) {
        list.problem?.let { Text(it(LocalResources.current), style = MaterialTheme.typography.bodyMedium, color = Agora.colors.danger) }
        when {
            shown == null && list.problem != null -> SecondaryButton(onClick = conversations::load, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp)) {
                ButtonLabel(stringResource(R.string.fee_retry))
            }
            shown == null -> LoadingBox()
            shown.isEmpty() -> EmptyState(Icons.Outlined.Schedule, stringResource(R.string.ai_conversations_empty), stringResource(R.string.ai_conversations_empty_desc))
            else -> Column(Modifier.fullBleed(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                shown.forEach { conversation ->
                    ConversationRow(
                        conversation, isOpen = conversation.id == open, busy = list.busy == conversation.id,
                        onOpen = {
                            if (conversation.id == open) controller.dismiss()
                            else scope.launch { if (conversations.pick(conversation.id)) controller.dismiss() }
                        },
                        onDelete = { asking = conversation.id }
                    )
                }
                if (list.more) SecondaryButton(
                    onClick = conversations::loadMore, enabled = list.busy != AiConversationList.MORE,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp)
                ) { ButtonLabel(stringResource(R.string.ai_steps_more)) }
            }
        }
    }

    when (val id = asking) {
        null -> Unit
        AiConversationList.ALL -> ConfirmSheet(
            title = stringResource(R.string.ai_conversations_delete_all),
            text = stringResource(R.string.ai_conversations_delete_all_confirm),
            confirmLabel = stringResource(R.string.delete), destructive = true,
            onConfirm = conversations::deleteAll, onDismiss = { asking = null }
        )
        else -> shown?.find { it.id == id }?.let { conversation ->
            ConfirmSheet(
                title = stringResource(R.string.ai_conversation_delete_title),
                text = stringResource(R.string.ai_conversation_delete_confirm, titleOf(conversation)),
                confirmLabel = stringResource(R.string.delete), destructive = true,
                onConfirm = { conversations.delete(id) }, onDismiss = { asking = null }
            )
        }
    }
}

/** A conversation of the list; the one the chat is in stands on a soft tint, one being opened or deleted turns its ring. */
@Composable
private fun ConversationRow(conversation: AiConversation, isOpen: Boolean, busy: Boolean, onOpen: () -> Unit, onDelete: () -> Unit) {
    val title = titleOf(conversation)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (isOpen) Agora.colors.brand.copy(alpha = 0.11f).compositeOver(MaterialTheme.colorScheme.surface) else Color.Transparent)
            .clickable(onClick = onOpen)
            .semantics { selected = isOpen }
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(vertical = 5.dp)) {
            // The server's titles have at most 60 characters: three lines show them whole on every phone
            Text(title, style = MaterialTheme.typography.titleSmall, color = Agora.colors.heading, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(conversationTime(conversation.updatedAt, LocalContext.current), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.height(18.dp))
        }
        if (busy) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) }
        else IconButton(onClick = onDelete) {
            Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.ai_conversation_delete, title), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
