package com.betterguests.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.betterguests.app.data.ChatMessage
import com.betterguests.app.data.Delivery
import com.betterguests.app.data.MAX_MESSAGE_LENGTH
import com.betterguests.app.data.MemberSource
import com.betterguests.app.data.ReportRequest
import com.betterguests.app.data.MessagePage
import com.betterguests.app.data.OutgoingMessage
import com.betterguests.app.data.RealtimeFrame
import com.betterguests.app.data.SendOutcome
import com.betterguests.app.data.StaysSource
import com.betterguests.app.data.TYPING_VISIBLE_MS
import com.betterguests.app.data.ThreadEvent
import com.betterguests.app.data.TypingPinger
import com.betterguests.app.data.TypingSignal
import com.betterguests.app.data.conversationTopic
import com.betterguests.app.data.deliver
import com.betterguests.app.data.focus
import com.betterguests.app.data.mergeMessages
import com.betterguests.app.data.pendingMessage
import com.betterguests.app.data.reconcileLatest
import com.betterguests.app.data.threadEvent
import com.betterguests.app.data.toggledReactions
import com.betterguests.app.data.typing
import com.betterguests.app.data.withDelivery
import com.betterguests.app.data.withReactions
import com.betterguests.app.data.withRemovalNote
import com.betterguests.app.data.without
import java.io.IOException
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val EARLIER_FAILED = "Earlier messages did not load. Try again."
private const val REACTION_FAILED = "That reaction did not save. Try again."

data class Departure(val messageId: String, val leavesNote: Boolean)

data class ThreadState(
    val load: Load<Thread?> = Load.Loading,
    val draft: String = "",
    val replyingTo: ChatMessage? = null,
    val theyAreTyping: Boolean = false,
    val loadingEarlier: Boolean = false,
    val problem: String? = null,
    val departures: List<Departure> = emptyList(),
) {
    val thread: Thread? get() = (load as? Load.Ready)?.value
}

interface MessageStore {
    fun requestDelete(messageId: String): Deferred<Boolean>

    fun removeDeleted(messageId: String, leavesNote: Boolean)

    fun removeAfter(request: Deferred<Boolean>, messageId: String)
}

class ThreadViewModel(
    private val member: MemberSource,
    private val stays: StaysSource,
    private val conversationId: String,
    private val drafts: MutableMap<String, String>,
    private val draftKey: String,
) : ViewModel(), MessageStore {
    private val mutableState = MutableStateFlow(ThreadState(draft = drafts[draftKey].orEmpty()))
    val state: StateFlow<ThreadState> = mutableState

    suspend fun fileReport(request: ReportRequest) = member.fileReport(request)

    private val outbox = mutableMapOf<String, OutgoingMessage>()
    private val deleting = mutableSetOf<String>()
    private val pinger = TypingPinger()
    private var theyAreHere = false
    private var typingExpiry: Job? = null

    private val realtime get() = member.realtime
    private val thread get() = mutableState.value.thread

    init {
        load()
    }

    fun load() {
        mutableState.update { it.copy(load = Load.Loading) }
        viewModelScope.launch {
            val loaded = try {
                Load.Ready(loadThread(member, stays, conversationId))
            } catch (_: IOException) {
                Load.Failed
            }
            mutableState.update { it.copy(load = loaded) }
            if ((loaded as? Load.Ready)?.value != null) {
                announce(here = true)
                acknowledge()
            }
        }
    }

    fun shown() {
        if (thread == null) return
        announce(here = true)
        catchUp()
    }

    fun hidden() {
        emit(pinger.stop())
        announce(here = false)
    }

    fun draftChanged(text: String) {
        val draft = text.take(MAX_MESSAGE_LENGTH)
        remember(draft)
        mutableState.update { it.copy(draft = draft) }
        if (theyAreHere) emit(pinger.next(draft, System.currentTimeMillis()))
    }

    fun replyTo(message: ChatMessage?) {
        mutableState.update { it.copy(replyingTo = message) }
    }

    fun send() {
        val current = mutableState.value
        val conversation = current.thread?.conversation ?: return
        val body = current.draft.trim()
        if (body.isEmpty()) return
        val outgoing = OutgoingMessage(UUID.randomUUID().toString(), body, current.replyingTo?.id)
        val pending = pendingMessage(outgoing, conversation.role, current.replyingTo, Instant.now())
        outbox[outgoing.id] = outgoing
        pinger.reset()
        remember("")
        mutableState.update { it.copy(draft = "", replyingTo = null) }
        editMessages { mergeMessages(it, listOf(pending)) }
        start(outgoing)
    }

    fun retry(messageId: String) {
        val outgoing = outbox[messageId] ?: return
        editMessages { it.withDelivery(messageId, Delivery.Sending) }
        start(outgoing)
    }

    private fun start(outgoing: OutgoingMessage) {
        viewModelScope.launch {
            val outcome = deliver(member, conversationId, outgoing) { wait ->
                delay(wait)
                if (outgoing.id !in outbox) throw CancellationException("Message was discarded")
            }
            when (outcome) {
                is SendOutcome.Sent -> {
                    outbox.remove(outgoing.id)
                    editMessages { mergeMessages(it, listOf(outcome.message)) }
                }
                is SendOutcome.Refused -> handBack(outgoing, outcome.reason)
                SendOutcome.Failed -> editMessages { it.withDelivery(outgoing.id, Delivery.Failed) }
            }
        }
    }

    private fun handBack(outgoing: OutgoingMessage, reason: String) {
        outbox.remove(outgoing.id)
        editMessages { messages -> messages.filter { it.id != outgoing.id } }
        if (mutableState.value.draft.isBlank()) {
            remember(outgoing.body)
            mutableState.update { it.copy(draft = outgoing.body) }
        }
        mutableState.update { it.copy(problem = reason) }
    }

    fun react(message: ChatMessage, emoji: String) {
        val role = thread?.conversation?.role ?: return
        if (message.delivery != null) return
        val before = thread?.page?.messages?.firstOrNull { it.id == message.id }?.reactions ?: return
        editMessages { it.withReactions(message.id, toggledReactions(before, emoji, role)) }
        viewModelScope.launch {
            try {
                val saved = member.toggleReaction(conversationId, message.id, emoji)
                editMessages { it.withReactions(message.id, saved) }
            } catch (_: IOException) {
                editMessages { it.withReactions(message.id, before) }
                mutableState.update { it.copy(problem = REACTION_FAILED) }
            }
        }
    }

    fun loadEarlier() {
        val oldest = thread?.page?.messages?.firstOrNull { it.delivery == null } ?: return
        if (mutableState.value.loadingEarlier) return
        mutableState.update { it.copy(loadingEarlier = true) }
        viewModelScope.launch {
            try {
                val earlier = member.messages(conversationId, oldest.createdAt)
                editPage { MessagePage(mergeMessages(it.messages, earlier.messages), earlier.hasMore) }
            } catch (_: IOException) {
                mutableState.update { it.copy(problem = EARLIER_FAILED) }
            } finally {
                mutableState.update { it.copy(loadingEarlier = false) }
            }
        }
    }

    fun problemShown() {
        mutableState.update { it.copy(problem = null) }
    }

    fun onFrame(frame: RealtimeFrame) {
        val role = thread?.conversation?.role ?: return
        when (val event = threadEvent(frame, conversationId, role) ?: return) {
            ThreadEvent.Reconnected -> {
                theyAreHere = false
                pinger.reset()
                announce(here = true)
                catchUp()
            }
            is ThreadEvent.Presence -> {
                theyAreHere = event.here
                pinger.reset()
                if (!event.here) stopTyping()
            }
            is ThreadEvent.Typing -> if (event.idle) stopTyping() else heardTyping()
            is ThreadEvent.Deleted -> depart(event.messageId, role)
            is ThreadEvent.Reacted -> editMessages { it.withReactions(event.messageId, event.reactions) }
            is ThreadEvent.Arrived -> arrived(event.message, role)
        }
    }

    private fun arrived(message: ChatMessage, role: String) {
        val known = thread?.page?.messages?.any { it.id == message.id } == true
        if (known) {
            if (!message.isPrivate) editMessages { mergeMessages(it, listOf(message)) }
            return
        }
        val fromThem = message.senderRole != "system" && message.senderRole != role
        if (fromThem) stopTyping()
        editMessages { mergeMessages(it, listOf(message)) }
        if (fromThem) acknowledge()
        if (message.isPrivate) catchUp()
    }

    private fun depart(messageId: String, role: String) {
        val target = thread?.page?.messages?.firstOrNull { it.id == messageId } ?: return
        if (target.removed || messageId in deleting) return
        val departure = Departure(messageId, leavesNote = target.senderRole != role)
        mutableState.update {
            if (departure in it.departures) it else it.copy(departures = it.departures + departure)
        }
    }

    override fun requestDelete(messageId: String): Deferred<Boolean> {
        deleting += messageId
        return viewModelScope.async {
            withContext(NonCancellable) {
                if (outbox.remove(messageId) != null) return@withContext true
                try {
                    member.deleteMessage(conversationId, messageId)
                    true
                } catch (_: IOException) {
                    deleting -= messageId
                    false
                }
            }
        }
    }

    override fun removeDeleted(messageId: String, leavesNote: Boolean) {
        if (leavesNote) {
            editMessages { it.withRemovalNote(messageId) }
        } else {
            editPage { it.without(messageId) }
        }
        mutableState.update { state ->
            state.copy(
                departures = state.departures.filter { it.messageId != messageId },
                replyingTo = state.replyingTo?.takeIf { it.id != messageId },
            )
        }
    }

    override fun removeAfter(request: Deferred<Boolean>, messageId: String) {
        viewModelScope.launch { if (request.await()) removeDeleted(messageId, leavesNote = false) }
    }

    private fun catchUp() {
        if (thread == null) return
        viewModelScope.launch {
            val latest = try {
                member.messages(conversationId)
            } catch (_: IOException) {
                return@launch
            }
            editMessages { current ->
                val noted = current.filter { it.removed }
                mergeMessages(reconcileLatest(current, latest), noted)
            }
        }
    }

    private fun acknowledge() {
        viewModelScope.launch {
            try {
                member.markRead(conversationId)
            } catch (_: IOException) {
                return@launch
            }
        }
    }

    private fun heardTyping() {
        typingExpiry?.cancel()
        mutableState.update { it.copy(theyAreTyping = true) }
        typingExpiry = viewModelScope.launch {
            delay(TYPING_VISIBLE_MS)
            mutableState.update { it.copy(theyAreTyping = false) }
        }
    }

    private fun stopTyping() {
        typingExpiry?.cancel()
        mutableState.update { it.copy(theyAreTyping = false) }
    }

    private fun announce(here: Boolean) {
        realtime.focus(if (here) conversationTopic(conversationId) else "")
    }

    private fun emit(signal: TypingSignal?) {
        if (signal != null) realtime.typing(conversationId, signal)
    }

    private fun remember(draft: String) {
        if (draft.isEmpty()) drafts.remove(draftKey) else drafts[draftKey] = draft
    }

    private fun editPage(change: (MessagePage) -> MessagePage) {
        mutableState.update { state ->
            val current = state.thread ?: return@update state
            state.copy(load = Load.Ready(current.copy(page = change(current.page))))
        }
    }

    private fun editMessages(change: (List<ChatMessage>) -> List<ChatMessage>) {
        editPage { it.copy(messages = change(it.messages)) }
    }
}
