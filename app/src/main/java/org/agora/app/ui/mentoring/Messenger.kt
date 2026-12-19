package org.agora.app.ui.mentoring

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.agora.app.R
import org.agora.app.data.model.MentoringThread
import org.agora.app.ui.components.EmptyState
import org.agora.app.ui.components.LoadingBox
import org.agora.app.ui.components.Pill
import org.agora.app.ui.components.SearchField
import org.agora.app.ui.components.rememberActionRunner
import org.agora.app.ui.components.screenWidthDp
import org.agora.app.ui.components.softShadow
import org.agora.app.ui.theme.Agora
import org.agora.app.util.Dates

/*
 * Mentoring as a messenger on large screens (as the web app on desktop): the conversations and the open chat side by
 * side in one frame as high as the page. Phones keep the list, and a conversation opens as its own page (ChatScreen).
 */

/** Whether the page has room for the conversations beside the open chat. */
@Composable
fun messengerFits(): Boolean = screenWidthDp() >= 640 && LocalConfiguration.current.screenHeightDp >= 520

/** A conversation another tab asks to open in the messenger (Home's messages); the mentoring tab takes it. */
object MentoringTabRequest {
    var thread by mutableStateOf<String?>(null)
}

/** The frame: the conversations as rows on the left (with the filter above them), the chosen one's chat beside them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MessengerFrame(
    threads: List<MentoringThread>,
    selected: String?,
    onSelect: (String) -> Unit,
    filter: String,
    onFilter: (String) -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(22.dp)
    val shown = threads.filter { filter.isBlank() || it.partnerName.contains(filter.trim(), ignoreCase = true) }
    Row(
        modifier
            .softShadow(Agora.colors.shadow.copy(alpha = 0.10f), blur = 12.dp, shape = shape, offsetY = 3.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, Agora.colors.hairline, shape)
    ) {
        Column(
            Modifier.width(if (screenWidthDp() >= 1000) 340.dp else 300.dp).fillMaxHeight().padding(start = 12.dp, end = 12.dp, top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SearchField(filter, onFilter, stringResource(R.string.filter_contacts))
            PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.weight(1f)) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (threads.isEmpty()) item {
                        EmptyState(Icons.Outlined.Forum, stringResource(R.string.mentoring_no_threads), stringResource(R.string.mentoring_no_threads_hint))
                    }
                    items(shown, key = { it.id }) { thread -> ThreadRow(thread, thread.id == selected) { onSelect(thread.id) } }
                }
            }
        }
        VerticalDivider(color = Agora.colors.hairline)
        ChatPane(threads.firstOrNull { it.id == selected }, Modifier.weight(1f).fillMaxHeight())
    }
}

/**
 * A conversation in the frame's list: the other side's picture with a dot (green while open, grey once ended), the
 * name and the day of the last message, the last message with the unread count. The open one is tinted like the
 * current page in the sidebar; an ended one keeps a pill that says so.
 */
@Composable
private fun ThreadRow(thread: MentoringThread, selected: Boolean, onClick: () -> Unit) {
    val locale = Dates.locale(LocalContext.current)
    val ended = stringResource(R.string.mentoring_sub_closed)
    // The open conversation counts as read at once: its messages are being fetched
    val unread = thread.unreadCount > 0 && !selected
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) Agora.colors.navPill else Color.Transparent)
            .selectable(selected = selected, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            ThreadAvatar(thread, 46.dp)
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 1.dp, bottom = 1.dp)
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(if (thread.isClosed) Color(0xFFA8A29E) else Color(0xFF10B981))
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
            )
        }
        Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    thread.partnerName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (unread) FontWeight.ExtraBold else FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    Dates.chatTime(thread.lastMessage?.created ?: thread.updated, locale),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            if (thread.isClosed) Pill(ended, MaterialTheme.colorScheme.onSurfaceVariant, icon = Icons.Outlined.Lock)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    thread.lastMessage?.text?.ifBlank { null } ?: if (thread.isClosed) ended else stringResource(R.string.mentoring_chat_empty),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (unread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (unread) Badge(containerColor = Agora.colors.success, modifier = Modifier.padding(start = 6.dp)) { Text("${thread.unreadCount}") }
            }
        }
    }
}

/**
 * The open conversation in the frame: the other side's picture, name and what the conversation is, the messages on
 * the page's tint, the field to write in. Until one is chosen, a note says to choose one.
 */
@Composable
internal fun ChatPane(thread: MentoringThread?, modifier: Modifier = Modifier) {
    if (thread == null) {
        Box(modifier.background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
            EmptyState(Icons.Outlined.Forum, stringResource(R.string.mentoring_no_chat_title), stringResource(R.string.mentoring_no_chat_text))
        }
        return
    }
    // Another conversation starts afresh: its messages, its scroll position and its draft
    key(thread.id) {
        Column(modifier) { OpenChatPane(thread) }
    }
}

@Composable
private fun ColumnScope.OpenChatPane(thread: MentoringThread) {
    val chat = rememberOpenChat(thread.id)
    val runner = rememberActionRunner()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ThreadAvatar(thread, 40.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                thread.partnerName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = Agora.colors.heading,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                chatSubtitle(thread),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        ChatMenu(chat, thread, runner, round = true)
    }
    HorizontalDivider(color = Agora.colors.hairline)
    Box(Modifier.weight(1f).fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        val list = chat.messages
        when {
            list == null -> LoadingBox(Modifier.align(Alignment.Center))
            list.isEmpty() -> EmptyState(
                Icons.Outlined.AutoAwesome, stringResource(R.string.mentoring_chat_empty), stringResource(R.string.mentoring_chat_start),
                Modifier.align(Alignment.Center)
            )
            else -> ChatMessages(list, PaddingValues(horizontal = 24.dp, vertical = 18.dp), Modifier.fillMaxSize())
        }
    }
    HorizontalDivider(color = Agora.colors.hairline)
    ChatFoot(chat, thread, runner, Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp))
    ChatSheets(chat, thread, runner)
}
