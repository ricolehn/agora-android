package org.agora.app.data

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl
import org.agora.app.data.remote.AgoraApi
import org.agora.app.data.remote.AiChunk
import org.agora.app.data.remote.ApiV2

// The AI assistant - server: backend/routes/ai.js and, from DRAGON BONE CATACOMBS on, routes/aiConversations.js: the
// server then keeps everyone's own conversations, and a question takes pictures and PDFs along. What the assistant can
// do is asked first (GET /api/admin/ai-status); servers of earlier versions say only whether it is on - the chat then is
// the one they know: the whole conversation goes with every question and lives in the app alone.

private const val MB = 1024L * 1024

/** Which files a question may take along (sizes in bytes). */
@Serializable
data class AiFileLimits(
    /** The model reads pictures. */
    val images: Boolean = false,
    /** The model reads PDFs. */
    val pdf: Boolean = false,
    val perQuestion: Int = 5,
    val imageBytes: Long = 7 * MB,
    val pdfBytes: Long = 20 * MB,
    /** All files of a question together. */
    val totalBytes: Long = 20 * MB
)

/** The assistant of this server: whether it is on, keeps the conversations and takes files ([files] null: none). */
@Serializable
data class AiStatus(val enabled: Boolean = false, val conversations: Boolean = false, val files: AiFileLimits? = null)

/** A file of a question, as the server knows it. */
@Serializable
data class AiFile(val id: String = "", val name: String = "", val type: String = "", val size: Long = 0) {
    val isPdf: Boolean get() = type == "application/pdf"
}

/** A stored conversation in the list; [title] is its first question ("": it began with a picture alone). */
@Serializable
data class AiConversation(val id: String = "", val title: String = "", val updatedAt: String = "")

/** A page of the stored conversations, the newest first; [more]: there are older ones. */
@Serializable
data class AiConversationPage(val conversations: List<AiConversation> = emptyList(), val more: Boolean = false)

/** A message of a conversation: a question ([role] "user") with its files, or an answer ("assistant"). */
@Serializable
data class AiMessage(val role: String = "", val content: String = "", val files: List<AiFile> = emptyList())

/** A stored conversation with its messages. */
@Serializable
data class AiStoredChat(val id: String = "", val messages: List<AiMessage> = emptyList())

suspend fun AgoraRepository.aiStatus(): AiStatus =
    // A model that reads neither pictures nor PDFs takes no files at all
    api.get<AiStatus>("/api/admin/ai-status").let { status -> status.copy(files = status.files?.takeIf { it.images || it.pdf }) }

/** Asks in the conversation [conversation] (null: a new one) with the uploaded [files]; the server stores both. */
fun AgoraRepository.askAi(conversation: String?, text: String, files: List<AiFile>): Flow<AiChunk> = api.aiChat(buildJsonObject {
    put("conversation", conversation?.let(::JsonPrimitive) ?: JsonNull)
    putJsonObject("message") {
        put("content", text)
        putJsonArray("files") { files.forEach { add(it.id) } }
    }
})

/** Asks a server that keeps no conversations: the whole one goes along. */
fun AgoraRepository.askAi(conversation: List<AiMessage>): Flow<AiChunk> = api.aiChat(buildJsonObject {
    putJsonArray("messages") { conversation.forEach { addJsonObject { put("role", it.role); put("content", it.content) } } }
})

/** Uploads a picture or PDF for the next question. Never sent, the server forgets it after a day. */
suspend fun AgoraRepository.uploadAiFile(name: String, mime: String, bytes: ByteArray): AiFile =
    api.upload("/api/ai/files", AiFile.serializer()) { addFormDataPart("file", name, AgoraApi.fileBody(bytes, mime)) }

/** Takes an uploaded file back that was not sent. */
suspend fun AgoraRepository.deleteAiFile(id: String) {
    api.delete<JsonObject>("/api/ai/files/${ApiV2.segment(id)}")
}

/** Where a file of a message is; only whoever attached it gets it. */
fun AgoraRepository.aiFileUrl(file: AiFile): HttpUrl = api.url("/api/ai/files/${ApiV2.segment(file.id)}")

/** The person's own stored conversations: the newest, or those before [before] (the `updatedAt` of the last one shown). */
suspend fun AgoraRepository.aiConversations(before: String? = null): AiConversationPage =
    api.get("/api/ai/conversations", if (before != null) mapOf("before" to before) else emptyMap())

suspend fun AgoraRepository.aiConversation(id: String): AiStoredChat = api.get("/api/ai/conversations/${ApiV2.segment(id)}")

/** Deletes a conversation with its pictures and files. */
suspend fun AgoraRepository.deleteAiConversation(id: String) {
    api.delete<JsonObject>("/api/ai/conversations/${ApiV2.segment(id)}")
}

suspend fun AgoraRepository.deleteAiConversations() {
    api.delete<JsonObject>("/api/ai/conversations")
}
