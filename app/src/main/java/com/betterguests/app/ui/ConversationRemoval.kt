package com.betterguests.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import com.betterguests.app.data.ApiException
import com.betterguests.app.data.Conversation
import com.betterguests.ui.BG
import com.betterguests.ui.BGGlyph
import java.io.IOException
import java.net.HttpURLConnection
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val NOT_DELETED = "That conversation was not deleted. Try again."
private const val NOT_PINNED = "That conversation was not pinned. Try again."
private const val NOT_UNPINNED = "That conversation was not unpinned. Try again."
private val menuShape = RoundedCornerShape(16.dp)

data class ConversationTarget(val conversation: Conversation, val bounds: Rect)

@Stable
class ConversationRemoval(
    private val model: LoadViewModel<Inbox>,
    private val scope: CoroutineScope,
    private val delete: suspend (String) -> Unit,
    private val pin: suspend (String, Boolean) -> Unit,
    private val onProblem: (String) -> Unit,
) {
    var menu by mutableStateOf<ConversationTarget?>(null)
    var pending by mutableStateOf<Conversation?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun togglePin(conversation: Conversation) {
        val next = !conversation.pinned
        showPinned(conversation.id, next)
        scope.launch {
            val saved = model.request { pin(conversation.id, next) }.await()
            if (saved) {
                model.reload()
            } else {
                showPinned(conversation.id, !next)
                onProblem(if (next) NOT_PINNED else NOT_UNPINNED)
            }
        }
    }

    private fun showPinned(conversationId: String, pinned: Boolean) {
        model.update { inbox ->
            inbox.copy(
                conversations = inbox.conversations.map {
                    if (it.id == conversationId) it.copy(pinned = pinned) else it
                },
            )
        }
    }

    fun ask(conversation: Conversation) {
        pending = conversation
        error = null
    }

    fun cancel() {
        pending = null
        error = null
    }

    fun confirm() {
        val target = pending ?: return
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                var failure: IOException? = null
                val request = model.request {
                    try {
                        delete(target.id)
                    } catch (refused: IOException) {
                        failure = refused
                        throw refused
                    }
                }
                if (request.await()) {
                    model.update { inbox ->
                        inbox.copy(conversations = inbox.conversations.filter { it.id != target.id })
                    }
                    pending = null
                } else {
                    error = reason(failure)
                }
            } finally {
                busy = false
            }
        }
    }

    private fun reason(failure: IOException?): String {
        val refusal = failure as? ApiException
        val explained = refusal?.status == HttpURLConnection.HTTP_CONFLICT && !refusal.message.isNullOrEmpty()
        return if (explained) refusal?.message.orEmpty() else NOT_DELETED
    }
}

@Composable
fun rememberConversationRemoval(
    model: LoadViewModel<Inbox>,
    onDelete: suspend (String) -> Unit,
    onPin: suspend (String, Boolean) -> Unit,
    onProblem: (String) -> Unit,
): ConversationRemoval {
    val scope = rememberCoroutineScope()
    val delete by rememberUpdatedState(onDelete)
    val pin by rememberUpdatedState(onPin)
    val problem by rememberUpdatedState(onProblem)
    return remember(model, scope) {
        ConversationRemoval(model, scope, { delete(it) }, { id, pinned -> pin(id, pinned) }) { problem(it) }
    }
}

@Composable
fun ConversationRemovalLayer(removal: ConversationRemoval, origin: Offset) {
    removal.menu?.let { target ->
        BackHandler { removal.menu = null }
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { removal.menu = null } },
        ) {
            Column(
                Modifier
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                        val edge = 12.dp.toPx()
                        val anchor = target.bounds.translate(-origin)
                        val x = (anchor.left + edge * 4).coerceAtMost(constraints.maxWidth - placeable.width - edge)
                        val y = (anchor.center.y).coerceAtMost(constraints.maxHeight - placeable.height - edge)
                        layout(placeable.width, placeable.height) {
                            placeable.place(x.roundToInt(), y.roundToInt())
                        }
                    }
                    .shadow(14.dp, menuShape)
                    .background(BG.colors.card, menuShape)
                    .padding(6.dp)
                    .width(IntrinsicSize.Max)
                    .widthIn(min = 200.dp),
            ) {
                MenuItem(BGGlyph.Pin, if (target.conversation.pinned) "Unpin" else "Pin to top") {
                    removal.menu = null
                    removal.togglePin(target.conversation)
                }
                val allowed = target.conversation.canDelete
                MenuItem(
                    BGGlyph.Trash,
                    "Delete",
                    color = BG.colors.error,
                    enabled = allowed,
                    hint = "After the stay is over".takeIf { !allowed },
                ) {
                    removal.menu = null
                    removal.ask(target.conversation)
                }
            }
        }
    }
    removal.pending?.let { conversation ->
        ConfirmRemoval(
            title = "Delete this conversation?",
            message = "${conversation.counterpartyName} keeps their copy. " +
                "A new message brings it back without the old ones.",
            busy = removal.busy,
            error = removal.error,
            onCancel = removal::cancel,
            onConfirm = removal::confirm,
        )
    }
}
