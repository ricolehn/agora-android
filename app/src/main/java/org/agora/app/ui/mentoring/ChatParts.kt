package org.agora.app.ui.mentoring

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import org.agora.app.R
import org.agora.app.data.MentoringLimits
import org.agora.app.data.model.ChatMessage
import org.agora.app.data.model.MentoringThread
import org.agora.app.ui.components.ActionRunner
import org.agora.app.ui.components.AgoraTextField
import org.agora.app.ui.components.ConfirmSheet
import org.agora.app.ui.components.LocalContainer
import org.agora.app.ui.components.SecondaryButton
import org.agora.app.ui.components.SendButton
import org.agora.app.ui.components.TextInputSheet
import org.agora.app.ui.components.UserAvatar
import org.agora.app.ui.components.softShadow
import org.agora.app.ui.theme.Agora
import org.agora.app.util.Dates
import java.time.LocalDate

/*
 * The pieces of an open conversation, shared by the chat page (phones) and the messenger's chat pane (large screens):
 * its messages fetched while it shows, the bubbles under the day they were written, the field to write in (or why one
 * cannot), the menu with report, block and end, and the sheets it opens.
 */

/** One open conversation: its messages (null until the first answer) and the sheet its menu opened. */
@Stable
internal class OpenChat(val threadId: String) {
    var messages by mutableStateOf<List<ChatMessage>?>(null)
    var reporting by mutableStateOf(false)
    var blocking by mutableStateOf(false)
}

/**
 * The conversation [threadId] while it shows: its messages are fetched every 3.5 s like the web's open chat (fetching
 * marks them as read), and the store follows when they change, so the conversations' counts and last messages do too.
 */
@Composable
internal fun rememberOpenChat(threadId: String): OpenChat {
    val container = LocalContainer.current
    val chat = remember(threadId) { OpenChat(threadId) }
    var polling by remember { mutableStateOf(false) }
    LifecycleResumeEffect(threadId) {
        polling = true
        onPauseOrDispose { polling = false }
    }
    LaunchedEffect(chat, polling) {
        var first = true
        while (polling) {
            val fresh = runCatching { container.repo.messages(threadId) }.getOrNull()
            if (fresh != null) {
                val changed = fresh.size != chat.messages?.size
                chat.messages = fresh
                if (first || changed) container.store.refreshInBackground()
            }
            first = false
            delay(3_500)
        }
    }
    return chat
}

/** What the header says under the other side's name. */
@Composable
internal fun chatSubtitle(thread: MentoringThread): String = stringResource(
    when {
        thread.isClosed -> R.string.mentoring_sub_closed
        thread.myRole == "mentor" -> R.string.mentoring_sub_seeker
        else -> R.string.mentoring_sub_mentee
    }
)

/** The other side's picture: a seeker stays anonymous behind a shield, a mentor shows their own picture. */
@Composable
internal fun ThreadAvatar(thread: MentoringThread, size: Dp, modifier: Modifier = Modifier) {
    if (thread.myRole != "mentor") {
        UserAvatar(thread.mentor, thread.partnerName, size, modifier = modifier)
        return
    }
    val brand = Agora.colors.brand
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(brand.copy(alpha = 0.12f))
            .border(1.dp, brand.copy(alpha = 0.25f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Outlined.Shield, null, Modifier.size(size * 0.43f), tint = MaterialTheme.colorScheme.primary)
    }
}

/** A day's heading or a message in the list. */
private sealed interface ChatEntry {
    val key: String
}

private class DayEntry(val day: LocalDate, val first: Boolean, before: String) : ChatEntry {
    // Keyed by the message it stands above, so a day can never collide with another one's key
    override val key = "day-$before"
}

private class MessageEntry(val message: ChatMessage, val gap: Dp) : ChatEntry {
    override val key = message.id
}

/**
 * The messages with the day above each day's first one; a run of one side's messages stands close together (4dp), the
 * other side's answer a little apart (12dp).
 */
private fun chatEntries(messages: List<ChatMessage>): List<ChatEntry> = buildList {
    var before: ChatMessage? = null
    var beforeDay: LocalDate? = null
    for (message in messages) {
        val day = Dates.chatDate(message.created)
        val newDay = day != null && day != beforeDay
        if (newDay) add(DayEntry(day, first = isEmpty(), before = message.id))
        val gap = when {
            before == null || newDay -> 0.dp
            before.isMine == message.isMine -> 4.dp
            else -> 12.dp
        }
        add(MessageEntry(message, gap))
        before = message
        if (day != null) beforeDay = day
    }
}

/**
 * The conversation's messages as bubbles: one's own on the right in the brand gradient, the other side's white on the
 * page's tint, the time small in the bubble's corner. Opening shows the latest message, a new one scrolls into view.
 */
@Composable
internal fun ChatMessages(
    messages: List<ChatMessage>,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState()
) {
    val entries = remember(messages) { chatEntries(messages) }
    var shown by remember(state) { mutableStateOf(false) }
    LaunchedEffect(entries.size) {
        if (entries.isEmpty()) return@LaunchedEffect
        if (shown) state.animateScrollToItem(entries.lastIndex) else state.scrollToItem(entries.lastIndex)
        shown = true
    }
    BoxWithConstraints(modifier) {
        val direction = LocalLayoutDirection.current
        val inner = maxWidth - contentPadding.calculateStartPadding(direction) - contentPadding.calculateEndPadding(direction)
        // As on the web: at most 72 % of the width and 560dp, on phones 85 %
        val bubbleWidth = (inner * if (maxWidth < 600.dp) 0.85f else 0.72f).coerceAtMost(560.dp)
        LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = contentPadding) {
            items(entries, key = { it.key }, contentType = { it is DayEntry }) { entry ->
                when (entry) {
                    is DayEntry -> DayChip(entry.day, Modifier.padding(top = if (entry.first) 0.dp else 12.dp, bottom = 8.dp))
                    is MessageEntry -> Bubble(entry.message, bubbleWidth, Modifier.padding(top = entry.gap))
                }
            }
        }
    }
}

/** "Today", "Yesterday" or the date, in the middle above a day's messages. */
@Composable
private fun DayChip(day: LocalDate, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            Dates.chatDay(day, context),
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .softShadow(Agora.colors.shadow.copy(alpha = 0.08f), blur = 2.dp, shape = CircleShape, offsetY = 1.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .semantics { heading() }
        )
    }
}

private val MineShape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp)
private val TheirsShape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)
private val StampSize = 10.5.sp

@Composable
private fun Bubble(message: ChatMessage, maxWidth: Dp, modifier: Modifier = Modifier) {
    val mine = message.isMine
    val shape = if (mine) MineShape else TheirsShape
    val colors = Agora.colors
    val time = remember(message.created) { Dates.chatClock(message.created) }
    Row(modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Box(
            Modifier
                .widthIn(max = maxWidth)
                .then(
                    if (mine) Modifier.softShadow(colors.shadow.copy(alpha = 0.22f), blur = 6.dp, shape = shape, offsetY = 2.dp)
                    else Modifier.softShadow(colors.shadow.copy(alpha = 0.08f), blur = 2.dp, shape = shape, offsetY = 1.dp)
                )
                .clip(shape)
                .then(
                    if (mine) Modifier.background(colors.brandGradient)
                    else Modifier.background(MaterialTheme.colorScheme.surface).border(1.dp, colors.hairline, shape)
                )
        ) {
            Text(
                buildAnnotatedString {
                    append(message.text)
                    // A copy of the time that cannot be seen keeps room for it at the end of the last line (and is
                    // what a screen reader reads after the text)
                    withStyle(SpanStyle(color = Color.Transparent, fontSize = StampSize, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)) {
                        append("\u2002" + time)
                    }
                },
                style = MaterialTheme.typography.bodyLarge,
                color = if (mine) Color.White else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            )
            Text(
                time,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = StampSize, lineHeight = StampSize, fontWeight = FontWeight.Normal, letterSpacing = 0.sp),
                color = if (mine) Color.White.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 5.dp).clearAndSetSemantics {}
            )
        }
    }
}

/**
 * The foot of an open conversation: the field to write in with the send button, or, once the conversation ended, why
 * and "Reopen" for whoever may (a block only for the one who blocked).
 */
@Composable
internal fun ChatFoot(chat: OpenChat, thread: MentoringThread?, runner: ActionRunner, modifier: Modifier = Modifier) {
    val container = LocalContainer.current
    var text by rememberSaveable(chat.threadId) { mutableStateOf("") }
    if (thread?.isClosed == true) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            Icon(if (thread.blocked) Icons.Outlined.Block else Icons.Outlined.Lock, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                stringResource(
                    when {
                        thread.blockedByMe -> R.string.mentoring_chat_blocked_by_me
                        thread.blocked -> R.string.mentoring_chat_blocked
                        else -> R.string.mentoring_chat_closed
                    }
                ),
                Modifier.weight(1f).padding(horizontal = 10.dp), color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!thread.blocked || thread.blockedByMe) SecondaryButton(
                onClick = { runner.run { container.repo.setThreadStatus(chat.threadId, "active"); container.store.refreshAll() } },
                enabled = !runner.busy
            ) {
                Text(stringResource(R.string.mentoring_chat_reopen))
            }
        }
        return
    }
    val canSend = text.isNotBlank() && !runner.busy
    val send = {
        val body = text.trim()
        if (body.isNotEmpty() && !runner.busy) runner.run {
            container.repo.sendMessage(chat.threadId, body)
            text = ""
            chat.messages = container.repo.messages(chat.threadId)
            container.store.refreshInBackground()
        }
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        AgoraTextField(
            value = text, onValueChange = { text = it.take(MentoringLimits.MESSAGE) },
            placeholder = { Text(stringResource(R.string.mentoring_input_placeholder)) },
            maxLines = 5, shape = RoundedCornerShape(24.dp),
            modifier = Modifier.weight(1f).onPreviewKeyEvent { event ->
                if (!event.sends()) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyDown) send()
                // No new line either when there is nothing to send
                true
            }
        )
        SendButton(enabled = canSend, modifier = Modifier.padding(start = 8.dp), onClick = send)
    }
}

/**
 * Enter on a hardware keyboard sends and Shift+Enter makes a new line, as in the web app on computers; a touch
 * keyboard keeps Enter for the new line, Ctrl+Enter (⌘+Enter) sends everywhere.
 */
private fun KeyEvent.sends(): Boolean {
    if (key != Key.Enter && key != Key.NumPadEnter) return false
    if (isShiftPressed) return false
    val touch = nativeKeyEvent.flags and android.view.KeyEvent.FLAG_SOFT_KEYBOARD != 0
    return !touch || isCtrlPressed || isMetaPressed
}

/**
 * ⋮ with report and block (Google Play's rules for what users write) and the end of the conversation; [round] is the
 * messenger's small round button.
 */
@Composable
internal fun ChatMenu(chat: OpenChat, thread: MentoringThread, runner: ActionRunner, round: Boolean = false) {
    val container = LocalContainer.current
    var open by remember { mutableStateOf(false) }
    val options = stringResource(R.string.mentoring_chat_options)
    Box {
        if (round) Surface(
            onClick = { open = true },
            shape = CircleShape,
            color = Agora.colors.surfaceAlt,
            modifier = Modifier.size(36.dp).semantics { contentDescription = options }
        ) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.MoreVert, null, Modifier.size(20.dp)) }
        } else IconButton(onClick = { open = true }) { Icon(Icons.Outlined.MoreVert, options) }
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(16.dp), containerColor = MaterialTheme.colorScheme.surface) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.mentoring_chat_report)) },
                leadingIcon = { Icon(Icons.Outlined.Flag, null) },
                onClick = {
                    open = false
                    chat.reporting = true
                }
            )
            if (!thread.blocked) DropdownMenuItem(
                text = { Text(stringResource(R.string.mentoring_chat_block), color = Agora.colors.danger) },
                leadingIcon = { Icon(Icons.Outlined.Block, null, tint = Agora.colors.danger) },
                onClick = {
                    open = false
                    chat.blocking = true
                }
            )
            if (!thread.isClosed) DropdownMenuItem(
                text = { Text(stringResource(R.string.mentoring_chat_end), color = Agora.colors.danger, fontWeight = FontWeight.Bold) },
                leadingIcon = { Icon(Icons.Outlined.Lock, null, tint = Agora.colors.danger) },
                onClick = {
                    open = false
                    runner.run { container.repo.setThreadStatus(chat.threadId, "closed"); container.store.refreshAll() }
                }
            )
        }
    }
}

/** The sheets the menu opens: the report with the other side's latest messages, and the block's confirmation. */
@Composable
internal fun ChatSheets(chat: OpenChat, thread: MentoringThread?, runner: ActionRunner) {
    val container = LocalContainer.current
    val reported = stringResource(R.string.report_sent)
    val blocked = stringResource(R.string.mentoring_toast_blocked)
    if (chat.reporting && thread != null) TextInputSheet(
        title = stringResource(R.string.mentoring_chat_report),
        subtitle = stringResource(R.string.mentoring_report_hint),
        label = stringResource(R.string.report_reason_optional),
        confirmLabel = stringResource(R.string.report_send),
        icon = Icons.Outlined.Flag,
        iconTint = Agora.colors.danger,
        onDismiss = { chat.reporting = false },
        onConfirm = { reason ->
            // The other side's latest messages go to the admins as evidence
            val partner = chat.messages.orEmpty().filter { !it.isMine }.takeLast(10).joinToString("\n---\n") { it.text }.ifBlank { "(keine Nachrichten)" }
            runner.run(reported) { container.repo.report("chat", partner, reason.trim(), threadId = chat.threadId) }
        }
    )
    if (chat.blocking) ConfirmSheet(
        title = stringResource(R.string.mentoring_chat_block),
        text = stringResource(R.string.mentoring_confirm_block),
        confirmLabel = stringResource(R.string.mentoring_chat_block),
        destructive = true,
        icon = Icons.Outlined.Block,
        onConfirm = { runner.run(blocked) { container.repo.setThreadStatus(chat.threadId, "blocked"); container.store.refreshAll() } },
        onDismiss = { chat.blocking = false }
    )
}
