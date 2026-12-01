package com.betterguests.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import com.betterguests.ui.BGErrorToast
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.rememberBGErrorToast
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.hazeGlass
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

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
fun MessagesScreen(
    model: LoadViewModel<Inbox>,
    onOpen: (String) -> Unit,
    onFindStay: () -> Unit,
    onDelete: suspend (String) -> Unit,
    onUnavailable: (String) -> Unit,
) {
    val removal = rememberConversationRemoval(model, onDelete)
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
                    "Messages didn't load",
                    "Check your connection and try again.",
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
                            Column {
                                Text("Hidden · ${hidden.size}", style = type(15.sp, BG.colors.ink2, FontWeight.Medium))
                                Text("Past and canceled stays", style = type(13.sp, BG.colors.ink2))
                            }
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
    ConversationRemovalLayer(removal, screenOrigin, onUnavailable)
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

@Composable
fun ThreadScreen(
    model: LoadViewModel<Thread?>,
    onDelete: suspend (String) -> Unit,
    onBack: () -> Unit,
    onViewStay: (String) -> Unit,
    onOpenListing: (String) -> Unit,
    onOpenReservation: (String) -> Unit,
    onUnavailable: (String) -> Unit,
) {
    val load by model.state.collectAsStateWithLifecycle()
    val thread = (load as? Load.Ready)?.value
    var peopleOpen by remember { mutableStateOf(false) }
    var screenOrigin by remember { mutableStateOf(Offset.Zero) }
    var peopleBounds by remember { mutableStateOf(Rect.Zero) }
    BackHandler(enabled = peopleOpen) { peopleOpen = false }
    val toast = rememberBGErrorToast()
    val removal = rememberMessageRemoval(model, onDelete, toast::show)
    BGErrorToast(toast)

    Box(Modifier.fillMaxSize().onGloballyPositioned { screenOrigin = it.positionInRoot() }) {
    Column(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (!peopleBounds.contains(down.position + screenOrigin)) peopleOpen = false
                }
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        ThreadHeader(thread?.conversation, onBack, onUnavailable) { conversation ->
            ConversationPeople(
                conversation,
                thread?.cover,
                open = peopleOpen,
                onToggle = { peopleOpen = true },
                onStay = {
                    peopleOpen = false
                    val booking = conversation.stay?.bookingId
                    if (conversation.isHost && booking != null) {
                        onOpenReservation(booking)
                    } else {
                        onOpenListing(conversation.listingId)
                    }
                },
                onPerson = {
                    peopleOpen = false
                    onUnavailable("Other people's profiles aren't in the app yet.")
                },
                modifier = Modifier.onGloballyPositioned { peopleBounds = it.boundsInRoot() },
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(BG.colors.hairline))
        when {
            load is Load.Loading -> ThreadSkeleton(Modifier.weight(1f))
            load is Load.Failed -> EmptyState(
                R.drawable.empty_lantern,
                "This conversation didn't load",
                "Check your connection and try again.",
                Modifier.weight(1f),
                "Try again",
                model::refresh,
            )
            thread == null -> EmptyState(R.drawable.empty_compass, "Conversation not found", "It may have been deleted.", Modifier.weight(1f))
            else -> Box(Modifier.weight(1f)) {
                val backdrop = rememberHazeState()
                var composerHeight by remember { mutableStateOf(0) }
                Messages(
                    thread,
                    removal,
                    Modifier.fillMaxSize().hazeSource(backdrop).background(BG.colors.ground),
                    with(LocalDensity.current) { composerHeight.toDp() },
                    onViewStay,
                    onUnavailable,
                )
                Composer(
                    thread.conversation,
                    backdrop,
                    Modifier.align(Alignment.BottomCenter).onSizeChanged { composerHeight = it.height },
                    onUnavailable,
                )
            }
        }
    }
    MessageRemovalLayer(removal, screenOrigin, onUnavailable)
    }
}

@Composable
private fun ThreadHeader(
    conversation: Conversation?,
    onBack: () -> Unit,
    onUnavailable: (String) -> Unit,
    people: @Composable (Conversation) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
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
            Box(Modifier.weight(1f)) { people(conversation) }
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
    removal: MessageRemoval,
    modifier: Modifier,
    bottomInset: Dp,
    onViewStay: (String) -> Unit,
    onUnavailable: (String) -> Unit,
) {
    val conversation = thread.conversation
    val messages = thread.page.messages
    val list = rememberLazyListState()
    val pace = replyTimeLabel(conversation.replyMinutes)

    val keyboardHeight = WindowInsets.ime.getBottom(LocalDensity.current)

    var shownCount by remember { mutableStateOf(0) }
    var shownKeyboard by remember { mutableStateOf(0) }
    var shownInset by remember { mutableStateOf(0.dp) }

    LaunchedEffect(messages.size, keyboardHeight, bottomInset) {
        val grew = messages.size > shownCount || keyboardHeight != shownKeyboard || bottomInset != shownInset
        shownInset = bottomInset
        shownCount = messages.size
        shownKeyboard = keyboardHeight
        if (grew && messages.isNotEmpty()) {
            list.scrollToItem(list.layoutInfo.totalItemsCount.coerceAtLeast(1) - 1)
        }
    }
    val remaining = messages.filter { it.id !in removal.vanishing }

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
                Modifier.fillMaxSize().onGloballyPositioned { removal.viewport = it.boundsInRoot() },
                state = list,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 12.dp,
                    end = 12.dp,
                    top = 12.dp,
                    bottom = 12.dp + bottomInset,
                ),
            ) {
                if (thread.page.hasMore) {
                    item(key = "earlier") {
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
                        item(key = "day-$day") {
                            val emptied = remaining.none { dayLabel(it.createdAt) == day }
                            Text(
                                day,
                                style = type(12.sp, BG.colors.ink2).copy(textAlign = TextAlign.Center),
                                modifier = Modifier
                                    .collapsing(removal.collapse.takeIf { emptied }, fades = true)
                                    .fillMaxWidth()
                                    .padding(top = 12.dp, bottom = 7.dp),
                            )
                        }
                    }
                    val next = messages.drop(index + 1).firstOrNull { it.id !in removal.vanishing }
                    val endsRun = next == null || next.senderRole != message.senderRole ||
                        dayLabel(next.createdAt) != day
                    item(key = message.id) {
                        val vanishing = message.id in removal.vanishing
                        Box(
                            Modifier
                                .collapsing(removal.collapse.takeIf { vanishing })
                                .padding(bottom = 3.dp),
                        ) {
                            if (message.senderRole == "system") {
                                SystemUpdate(message, onViewStay.takeIf { !conversation.isHost })
                            } else {
                                Bubble(conversation, message, endsRun, removal)
                            }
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
private fun Bubble(conversation: Conversation, message: ChatMessage, endsRun: Boolean, removal: MessageRemoval) {
    val mine = message.senderRole == conversation.role
    val ink = if (mine) BG.colors.bubbleSentInk else BG.colors.ink
    val fill = if (mine) BG.colors.bubbleSent else BG.colors.bubbleReceived
    val geometry = remember(message.id) { BubbleGeometry() }
    val radius = with(LocalDensity.current) { 18.dp.toPx() }
    val vanishing = message.id in removal.vanishing
    val held = removal.menu?.message?.id == message.id
    val extras = if (vanishing) {
        Modifier.graphicsLayer {
            val gone = removal.extrasGone
            alpha = 1f - gone
            scaleX = 1f - 0.4f * gone
            scaleY = 1f - 0.4f * gone
        }
    } else {
        Modifier
    }
    fun openMenu() {
        val bounds = geometry.bounds() ?: return
        removal.menu = MenuTarget(message, mine, bounds) { geometry.snapshot(fill, ink, radius) }
    }
    Row(
        Modifier.poppingIn(removal, message.id, mine).fillMaxWidth().padding(bottom = if (endsRun) 6.dp else 0.dp),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        if (!mine) {
            Box(Modifier.size(36.dp).then(extras)) {
                if (endsRun) Face(conversation, BGAvatarSize.Sm, Modifier.size(36.dp))
            }
        }
        Column(
            Modifier.widthIn(max = 280.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
        ) {
            message.replyTo?.let { reply ->
                val body = if (reply.messageId in removal.vanishing && removal.sweeping) "" else reply.body
                val quotesMine = reply.senderRole == conversation.role
                Text(
                    body.ifEmpty { "Message deleted" },
                    style = type(13.sp, if (quotesMine) BG.colors.bubbleSentInk else BG.colors.ink),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = extras
                        .animateContentSize(tween(SWEEP_TOTAL_MS, easing = closeGapEasing))
                        .alpha(QUOTE_ALPHA)
                        .background(
                            if (quotesMine) BG.colors.bubbleSent else BG.colors.bubbleReceived,
                            RoundedCornerShape(16.dp),
                        )
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
            Column(
                Modifier
                    .onGloballyPositioned { geometry.bubble = it }
                    .longPress(message.id, onLongPress = ::openMenu)
                    .then(if (vanishing) Modifier.dissolving(removal) else Modifier)
                    .graphicsLayer {
                        if (held) {
                            scaleX = 1.02f
                            scaleY = 1.02f
                        }
                    }
                    .shadow(if (held) 10.dp else 0.dp, bubbleShape, clip = false)
                    .background(fill, bubbleShape)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .semantics(mergeDescendants = true) {
                        onLongClick("Message actions") {
                            openMenu()
                            true
                        }
                    },
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    message.body,
                    style = type(15.sp, ink, lineHeight = 21.sp),
                    modifier = Modifier.onGloballyPositioned { geometry.body.coordinates = it },
                    onTextLayout = { geometry.body.layout = it },
                )
                if (message.automatic) {
                    Text(
                        if (message.isPrivate) "Automatic · Private stay details" else "Automatic",
                        style = type(11.sp, ink),
                        modifier = Modifier.alpha(0.85f),
                    )
                }
                Text(
                    clockTime(message.createdAt),
                    style = type(11.sp, ink),
                    modifier = Modifier.alpha(0.75f).onGloballyPositioned { geometry.time.coordinates = it },
                    onTextLayout = { geometry.time.layout = it },
                )
            }
            if (message.reactions.isNotEmpty()) {
                Row(
                    extras.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    message.reactions.groupBy { it.emoji }.forEach { (emoji, same) ->
                        Text(
                            if (same.size > 1) "$emoji ${same.size}" else emoji,
                            style = type(13.sp),
                            softWrap = false,
                            maxLines = 1,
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
private fun Composer(
    conversation: Conversation,
    backdrop: HazeState,
    modifier: Modifier,
    onUnavailable: (String) -> Unit,
) {
    var draft by rememberSaveable(conversation.id) { mutableStateOf("") }
    val stub = "Sending isn't in the app yet."
    val canSend = draft.isNotBlank()
    val fieldShape = RoundedCornerShape(24.dp)
    val tint = BG.colors.bubbleSent.copy(alpha = SEND_TINT_ALPHA)
    val glass = GlassStyle {
        tint(tint)
        shape(CircleShape)
    }
    Column(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.background(BG.colors.ground.copy(alpha = FIELD_ALPHA), CircleShape).padding(horizontal = 8.dp)) {
            StubNote(stub)
        }
        Row(
            Modifier
                .fillMaxWidth()
                .background(BG.colors.card.copy(alpha = FIELD_ALPHA), fieldShape)
                .border(1.dp, BG.colors.hairline, fieldShape)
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
                    .alpha(if (canSend) 1f else 0.45f)
                    .shadow(4.dp, CircleShape)
                    .clip(CircleShape)
                    .hazeGlass(input = HazeInput.Sources(backdrop), style = glass)
                    .border(1.dp, BG.colors.glassEdge, CircleShape)
                    .clickable(enabled = canSend, role = Role.Button) { onUnavailable(stub) }
                    .semantics { contentDescription = "Send" },
                Alignment.Center,
            ) {
                Text("↑", style = type(20.sp, BG.colors.bubbleSentInk, FontWeight.SemiBold))
            }
        }
    }
}

private const val QUOTE_ALPHA = 0.45f
private const val SEND_TINT_ALPHA = 0.72f
private const val FIELD_ALPHA = 0.88f
private const val CONVERSATION_PRESS_MS = 500L
private const val CONVERSATION_PRESS_SLOP = 10f
private const val MAX_BODY = 4000
