package com.betterguests.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.R
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.betterguests.app.data.INBOX_FRAMES
import com.betterguests.app.data.Realtime
import com.betterguests.ui.BGRadius
import kotlinx.coroutines.flow.filter
import com.betterguests.app.data.Conversation
import com.betterguests.app.data.shortTime
import com.betterguests.app.data.stayLine
import com.betterguests.ui.BG
import com.betterguests.ui.BGAvatar
import com.betterguests.ui.BGAvatarSize
import com.betterguests.ui.BGErrorToast
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.rememberBGErrorToast

private val rowShape = RoundedCornerShape(BGRadius.chip)

@Composable
internal fun Face(conversation: Conversation, size: BGAvatarSize, modifier: Modifier = Modifier) {
    val url = conversation.counterpartyAvatarUrl
    BGAvatar(
        conversation.counterpartyName,
        modifier,
        size,
        photo = url?.let { { RemotePhoto(it, Modifier.fillMaxSize()) } },
    )
}

@Composable
fun MessagesScreen(
    model: LoadViewModel<Inbox>,
    onOpen: (String) -> Unit,
    onFindStay: () -> Unit,
    realtime: Realtime,
    onDelete: suspend (String) -> Unit,
    onPin: suspend (String, Boolean) -> Unit,
) {
    val toast = rememberBGErrorToast()
    val removal = rememberConversationRemoval(model, onDelete, onPin, toast::show)
    BGErrorToast(toast)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(model, realtime, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            model.reload()
            realtime.frames().filter { it.type in INBOX_FRAMES }.collect { model.reload() }
        }
    }
    var screenOrigin by remember { mutableStateOf(Offset.Zero) }
    val load by model.state.collectAsStateWithLifecycle()
    var showHidden by rememberSaveable { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().onGloballyPositioned { screenOrigin = it.positionInRoot() }) {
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
            Load.Loading -> items(4) { ConversationRowSkeleton() }
            Load.Failed -> item {
                EmptyState(
                    R.drawable.empty_lantern,
                    "Messages didn’t load",
                    "Check your connection.",
                    actionLabel = "Try again",
                    onAction = model::refresh,
                )
            }
            is Load.Ready -> {
                val all = state.value.conversations
                if (all.isEmpty()) {
                    item {
                        EmptyState(
                            R.drawable.empty_guests,
                            "No messages yet",
                            actionLabel = "Find a stay",
                            onAction = onFindStay,
                        )
                    }
                }
                val pinned = all.filter { it.pinned }
                val current = all.filter { !it.pinned && !it.stayEnded }
                val hidden = all.filter { !it.pinned && it.stayEnded }
                items(pinned + current, key = { it.id }) { conversation ->
                    ConversationRow(conversation, state.value.covers[conversation.listingId], removal) {
                        onOpen(conversation.id)
                    }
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
                            Text(
                                "Hidden · ${hidden.size}",
                                style = type(15.sp, BG.colors.ink2, FontWeight.Medium),
                            )
                        }
                    }
                    if (showHidden) {
                        items(hidden, key = { it.id }) { conversation ->
                            ConversationRow(conversation, state.value.covers[conversation.listingId], removal) {
                                onOpen(conversation.id)
                            }
                        }
                    }
                }
            }
        }
    }
    ConversationRemovalLayer(removal, screenOrigin)
    }
}

@Composable
private fun ConversationRow(
    conversation: Conversation,
    cover: String?,
    removal: ConversationRemoval,
    onClick: () -> Unit,
) {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    fun openMenu() {
        removal.menu = ConversationTarget(conversation, bounds)
    }
    val unread = conversation.unreadCount > 0
    Row(
        Modifier
            .fillMaxWidth()
            .onGloballyPositioned { bounds = it.boundsInRoot() }
            .longPress(conversation.id, CONVERSATION_PRESS_MS, CONVERSATION_PRESS_SLOP, ::openMenu)
            .background(BG.colors.card, rowShape)
            .clip(rowShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                onLongClick("Conversation actions") {
                    openMenu()
                    true
                }
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (cover != null) {
            Box(Modifier.size(64.dp)) {
                RemotePhoto(cover, Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)))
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
                conversation.lastMessagePreview.ifEmpty { "No messages yet" },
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
                    .background(BG.colors.bubbleSent, CircleShape)
                    .padding(horizontal = 6.dp)
                    .semantics { contentDescription = "${conversation.unreadCount} unread" },
                contentAlignment = Alignment.Center,
            ) {
                Text("${conversation.unreadCount}", style = type(12.sp, BG.colors.bubbleSentInk, FontWeight.SemiBold))
            }
        }
    }
}

@Composable
private fun Line(text: String) {
    Text(text, style = type(13.sp, BG.colors.ink2), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

private const val CONVERSATION_PRESS_MS = 500L
private const val CONVERSATION_PRESS_SLOP = 10f
