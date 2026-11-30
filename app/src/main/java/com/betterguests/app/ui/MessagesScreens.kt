package com.betterguests.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.R
import com.betterguests.app.data.ChatMessage
import com.betterguests.app.data.Conversation
import com.betterguests.app.data.clockTime
import com.betterguests.app.data.dayLabel
import com.betterguests.app.data.replyTimeLabel
import com.betterguests.app.data.shortTime
import com.betterguests.app.data.stayLine
import com.betterguests.ui.BG
import com.betterguests.ui.BGAvatar
import com.betterguests.ui.BGAvatarSize
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGSkeleton

private val rowShape = RoundedCornerShape(18.dp)
private val bubbleShape = RoundedCornerShape(18.dp)

@Composable
private fun Face(conversation: Conversation, size: BGAvatarSize, modifier: Modifier = Modifier) {
    val url = conversation.counterpartyAvatarUrl
    BGAvatar(
        conversation.counterpartyName,
        modifier,
        size,
        photo = url?.let { { RemotePhoto(it, Modifier.fillMaxSize()) } },
    )
}

@Composable
fun MessagesScreen(model: LoadViewModel<Inbox>, onOpen: (String) -> Unit, onFindStay: () -> Unit) {
    val load by model.state.collectAsStateWithLifecycle()
    var showHidden by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 16.dp,
            bottom = tabBarClearance,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                "Messages",
                style = type(32.sp, weight = FontWeight.Medium).copy(letterSpacing = (-0.05).em),
                modifier = Modifier.padding(bottom = 12.dp).semantics { heading() },
            )
        }
        when (val state = load) {
            Load.Loading -> items(3) { BGSkeleton(Modifier.fillMaxWidth().height(72.dp), radius = 18.dp) }
            Load.Failed -> item {
                StateScreen(
                    "Messages didn't load",
                    "Check your connection and try again.",
                    Modifier.height(360.dp),
                    "Try again",
                    model::refresh,
                )
            }
            is Load.Ready -> {
                val all = state.value.conversations
                if (all.isEmpty()) {
                    item {
                        EmptyState(
                            R.drawable.empty_guests,
                            "No messages yet",
                            "Conversations with your hosts and guests will show up here.",
                            actionLabel = "Find a stay",
                            onAction = onFindStay,
                        )
                    }
                }
                val pinned = all.filter { it.pinned }
                val current = all.filter { !it.pinned && !it.stayEnded }
                val hidden = all.filter { !it.pinned && it.stayEnded }
                items(pinned + current, key = { it.id }) { conversation ->
                    ConversationRow(conversation, state.value.covers[conversation.listingId]) { onOpen(conversation.id) }
                }
                if (hidden.isNotEmpty()) {
                    item {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(role = Role.Button) { showHidden = !showHidden }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BGIcon(BGGlyph.ChevronRight, size = 16.dp, color = BG.colors.ink2)
                            Column {
                                Text("Hidden · ${hidden.size}", style = type(15.sp, BG.colors.ink2, FontWeight.Medium))
                                Text("Past and canceled stays", style = type(13.sp, BG.colors.ink2))
                            }
                        }
                    }
                    if (showHidden) {
                        items(hidden, key = { it.id }) { conversation ->
                            ConversationRow(conversation, state.value.covers[conversation.listingId]) {
                                onOpen(conversation.id)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationRow(conversation: Conversation, cover: String?, onClick: () -> Unit) {
    val unread = conversation.unreadCount > 0
    Row(
        Modifier
            .fillMaxWidth()
            .background(BG.colors.card, rowShape)
            .clip(rowShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (cover != null) {
            Box(Modifier.size(64.dp)) {
                RemotePhoto(cover, Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)))
                Face(
                    conversation,
                    BGAvatarSize.Sm,
                    Modifier.align(Alignment.BottomEnd).size(32.dp),
                )
            }
        } else {
            Face(conversation, BGAvatarSize.Md)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (conversation.pinned) {
                    BGIcon(BGGlyph.Pin, Modifier.semantics { contentDescription = "Pinned" }, 14.dp, BG.colors.accent)
                }
                Text(
                    conversation.counterpartyName,
                    style = type(15.sp, weight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    shortTime(conversation.lastMessageAt),
                    style = type(
                        13.sp,
                        if (unread) BG.colors.ink else BG.colors.ink2,
                        if (unread) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                )
            }
            Line(conversation.listingTitle)
            Line(stayLine(conversation.stay))
            Text(
                conversation.lastMessagePreview.ifEmpty { "No messages yet. Say hello." },
                style = type(
                    15.sp,
                    if (unread) BG.colors.ink else BG.colors.ink2,
                    if (unread) FontWeight.SemiBold else FontWeight.Normal,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (unread) {
            Box(
                Modifier
                    .heightIn(min = 22.dp)
                    .widthIn(min = 22.dp)
                    .background(BG.colors.accent, CircleShape)
                    .padding(horizontal = 6.dp)
                    .semantics { contentDescription = "${conversation.unreadCount} unread" },
                contentAlignment = Alignment.Center,
            ) {
                Text("${conversation.unreadCount}", style = type(12.sp, BG.colors.onAccent, FontWeight.SemiBold))
            }
        }
    }
}

@Composable
private fun Line(text: String) {
    Text(text, style = type(13.sp, BG.colors.ink2), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun ThreadScreen(
    model: LoadViewModel<Thread?>,
    onBack: () -> Unit,
    onViewStay: (String) -> Unit,
    onUnavailable: (String) -> Unit,
) {
    val load by model.state.collectAsStateWithLifecycle()
    val thread = (load as? Load.Ready)?.value

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        ThreadHeader(thread?.conversation, onBack, onUnavailable)
        Box(Modifier.fillMaxWidth().height(1.dp).background(BG.colors.hairline))
        when {
            load is Load.Loading -> Column(
                Modifier.weight(1f).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BGSkeleton(Modifier.size(220.dp, 56.dp), radius = 18.dp)
                BGSkeleton(Modifier.align(Alignment.End).size(170.dp, 40.dp), radius = 18.dp)
                BGSkeleton(Modifier.size(140.dp, 40.dp), radius = 18.dp)
            }
            load is Load.Failed -> StateScreen(
                "This conversation didn't load",
                "Check your connection and try again.",
                Modifier.weight(1f),
                "Try again",
                model::refresh,
            )
            thread == null -> StateScreen("Conversation not found", "It may have been deleted.", Modifier.weight(1f))
            else -> {
                Messages(thread, Modifier.weight(1f), onViewStay, onUnavailable)
                Composer(thread.conversation, onUnavailable)
            }
        }
    }
}

@Composable
private fun ThreadHeader(conversation: Conversation?, onBack: () -> Unit, onUnavailable: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onBack)
                .semantics { contentDescription = "Back to messages" },
            Alignment.Center,
        ) {
            BGIcon(BGGlyph.Back, size = 22.dp)
        }
        if (conversation != null) {
            Face(conversation, BGAvatarSize.Sm, Modifier.size(40.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    conversation.counterpartyName,
                    style = type(16.sp, weight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Line(conversation.listingTitle)
            }
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { onUnavailable("Reporting isn't in the app yet.") }
                    .semantics { contentDescription = "More options" },
                Alignment.Center,
            ) {
                Text("•••", style = type(14.sp, weight = FontWeight.SemiBold))
            }
        }
    }
}

@Composable
private fun Messages(
    thread: Thread,
    modifier: Modifier,
    onViewStay: (String) -> Unit,
    onUnavailable: (String) -> Unit,
) {
    val conversation = thread.conversation
    val messages = thread.page.messages
    val list = rememberLazyListState()
    val pace = replyTimeLabel(conversation.replyMinutes)

    val keyboardHeight = WindowInsets.ime.getBottom(LocalDensity.current)

    LaunchedEffect(messages.size, keyboardHeight) {
        if (messages.isNotEmpty()) list.scrollToItem(list.layoutInfo.totalItemsCount.coerceAtLeast(1) - 1)
    }

    Column(modifier) {
        if (pace.isNotEmpty()) {
            Text(
                "${conversation.counterpartyName} usually replies $pace",
                style = type(12.sp, BG.colors.ink2).copy(textAlign = TextAlign.Center),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        if (messages.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(painterResource(R.drawable.empty_chat), null, Modifier.size(160.dp, 146.dp))
                Text(
                    "No messages yet. Say hello to ${conversation.counterpartyName.removeSuffix(".")}.",
                    style = type(15.sp, BG.colors.ink2).copy(textAlign = TextAlign.Center),
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                state = list,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                if (thread.page.hasMore) {
                    item {
                        Box(Modifier.fillMaxWidth(), Alignment.Center) {
                            BGButton(
                                "Load earlier messages",
                                { onUnavailable("Earlier messages aren't in the app yet.") },
                                variant = BGButtonVariant.Ghost,
                                size = BGButtonSize.Sm,
                            )
                        }
                    }
                }
                messages.forEachIndexed { index, message ->
                    val day = dayLabel(message.createdAt)
                    if (index == 0 || dayLabel(messages[index - 1].createdAt) != day) {
                        item(key = "day-${message.id}") {
                            Text(
                                day,
                                style = type(12.sp, BG.colors.ink2).copy(textAlign = TextAlign.Center),
                                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
                            )
                        }
                    }
                    val next = messages.getOrNull(index + 1)
                    val endsRun = next == null || next.senderRole != message.senderRole ||
                        dayLabel(next.createdAt) != day
                    item(key = message.id) {
                        if (message.senderRole == "system") {
                            SystemUpdate(message, onViewStay.takeIf { !conversation.isHost })
                        } else {
                            Bubble(conversation, message, endsRun)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemUpdate(message: ChatMessage, onViewStay: ((String) -> Unit)?) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message.body, style = type(13.sp, BG.colors.ink2).copy(textAlign = TextAlign.Center))
        if (message.bookingId.isNotEmpty() && onViewStay != null) {
            Text(
                "View stay",
                style = type(13.sp, weight = FontWeight.SemiBold),
                modifier = Modifier.clickable(role = Role.Button) { onViewStay(message.bookingId) }.padding(6.dp),
            )
        }
        Text(clockTime(message.createdAt), style = type(11.sp, BG.colors.ink3))
    }
}

@Composable
private fun Bubble(conversation: Conversation, message: ChatMessage, endsRun: Boolean) {
    val mine = message.senderRole == conversation.role
    val ink = if (mine) BG.colors.bubbleSentInk else BG.colors.ink
    val fill = if (mine) BG.colors.bubbleSent else BG.colors.bubbleReceived
    Row(
        Modifier.fillMaxWidth().padding(bottom = if (endsRun) 6.dp else 0.dp),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        if (!mine) {
            Box(Modifier.size(36.dp)) {
                if (endsRun) Face(conversation, BGAvatarSize.Sm, Modifier.size(36.dp))
            }
        }
        Column(
            Modifier.widthIn(max = 280.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
        ) {
            message.replyTo?.let { reply ->
                Text(
                    reply.body.ifEmpty { "Message deleted" },
                    style = type(13.sp, BG.colors.ink2),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .background(BG.colors.sunken, RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
            Column(
                Modifier
                    .background(fill, bubbleShape)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(message.body, style = type(15.sp, ink, lineHeight = 21.sp))
                if (message.automatic) {
                    Text(
                        if (message.isPrivate) "Automatic · Private stay details" else "Automatic",
                        style = type(11.sp, ink),
                        modifier = Modifier.alpha(0.85f),
                    )
                }
                Text(clockTime(message.createdAt), style = type(11.sp, ink), modifier = Modifier.alpha(0.75f))
            }
            if (message.reactions.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    message.reactions.groupBy { it.emoji }.forEach { (emoji, same) ->
                        Text(
                            if (same.size > 1) "$emoji ${same.size}" else emoji,
                            style = type(13.sp),
                            modifier = Modifier
                                .background(BG.colors.sunken, CircleShape)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Composer(conversation: Conversation, onUnavailable: (String) -> Unit) {
    var draft by rememberSaveable(conversation.id) { mutableStateOf("") }
    val stub = "Sending isn't in the app yet."
    val canSend = draft.isNotBlank()
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        StubNote(stub)
        Row(
            Modifier
                .fillMaxWidth()
                .background(BG.colors.card, RoundedCornerShape(24.dp))
                .padding(start = 16.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            BasicTextField(
                draft,
                { draft = it.take(MAX_BODY) },
                Modifier
                    .weight(1f)
                    .padding(vertical = 9.dp)
                    .semantics { contentDescription = "Message to ${conversation.counterpartyName}" },
                textStyle = type(15.sp),
                cursorBrush = SolidColor(BG.colors.ink),
                maxLines = 5,
                decorationBox = { field ->
                    if (draft.isEmpty()) Text("Write a message", style = type(15.sp, BG.colors.ink3))
                    field()
                },
            )
            Box(
                Modifier
                    .size(38.dp)
                    .alpha(if (canSend) 1f else 0.35f)
                    .background(BG.colors.bubbleSent, CircleShape)
                    .clip(CircleShape)
                    .clickable(enabled = canSend, role = Role.Button) { onUnavailable(stub) }
                    .semantics { contentDescription = "Send" },
                Alignment.Center,
            ) {
                Text("↑", style = type(20.sp, BG.colors.bubbleSentInk, FontWeight.SemiBold))
            }
        }
    }
}

private const val MAX_BODY = 4000
