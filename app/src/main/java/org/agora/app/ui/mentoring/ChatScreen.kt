package org.agora.app.ui.mentoring

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.agora.app.R
import org.agora.app.ui.components.AgoraSnackbar
import org.agora.app.ui.components.EmptyState
import org.agora.app.ui.components.FrostScaffold
import org.agora.app.ui.components.LoadingBox
import org.agora.app.ui.components.LocalContainer
import org.agora.app.ui.components.LocalSnackbar
import org.agora.app.ui.components.SubPageHeader
import org.agora.app.ui.components.frostSurface
import org.agora.app.ui.components.frosted
import org.agora.app.ui.components.rememberActionRunner

/** A conversation as its own page (phones; large screens show it beside the conversations, see Messenger.kt). */
@Composable
fun ChatScreen(threadId: String, onBack: () -> Unit) {
    val data by LocalContainer.current.store.data.collectAsStateWithLifecycle()
    val thread = data.threads.firstOrNull { it.id == threadId }
    val chat = rememberOpenChat(threadId)
    val runner = rememberActionRunner()

    FrostScaffold(
        topBar = {
            SubPageHeader(
                title = thread?.partnerName ?: "",
                onBack = onBack,
                subtitle = thread?.let { chatSubtitle(it) },
                leading = if (thread != null) ({ ThreadAvatar(thread, 40.dp) }) else null
            ) {
                if (thread != null) ChatMenu(chat, thread, runner)
            }
        },
        snackbarHost = { SnackbarHost(LocalSnackbar.current) { AgoraSnackbar(it) } },
        bottomBar = {
            Surface(color = Color.Transparent, modifier = Modifier.frosted(tint = frostSurface())) {
                ChatFoot(chat, thread, runner, Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 12.dp, vertical = 8.dp))
            }
        }
    ) { padding ->
        val list = chat.messages
        when {
            list == null -> LoadingBox(Modifier.padding(padding))
            list.isEmpty() -> EmptyState(
                Icons.Outlined.AutoAwesome, stringResource(R.string.mentoring_chat_empty), stringResource(R.string.mentoring_chat_start),
                Modifier.padding(padding)
            )
            else -> ChatMessages(
                list,
                PaddingValues(12.dp, padding.calculateTopPadding() + 12.dp, 12.dp, padding.calculateBottomPadding() + 12.dp),
                Modifier.fillMaxSize()
            )
        }
    }
    ChatSheets(chat, thread, runner)
}
