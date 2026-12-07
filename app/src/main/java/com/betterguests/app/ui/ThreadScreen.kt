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
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.R
import com.betterguests.app.data.ChatMessage
import com.betterguests.app.data.Conversation
import com.betterguests.app.data.clockTime
import com.betterguests.app.data.dayLabel
import com.betterguests.app.data.replyTimeLabel
import com.betterguests.ui.BG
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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.betterguests.app.data.Delivery
import com.betterguests.app.data.MessagePage
import com.betterguests.app.data.ReactionGroup
import com.betterguests.app.data.ReportSubject
import com.betterguests.app.data.reportTarget
import com.betterguests.app.data.Realtime
import com.betterguests.app.data.groupReactions
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val bubbleShape = RoundedCornerShape(18.dp)
private val noteInset = 44.dp
private const val QUOTE_ALPHA = 0.45f
private const val SEND_TINT_ALPHA = 0.72f
private const val FIELD_ALPHA = 0.88f
private const val FAILED_ALPHA = 0.8f
private const val SENDING_NOTE_DELAY_MS = 700L
private const val FLASH_MS = 700
private const val FLASH_SCALE = 0.06f
private const val DOT_MS = 600
private const val DOT_STAGGER_MS = 150
private const val FURTHER_BACK = "Load earlier messages to see it."

private sealed interface ThreadRow {
    val key: String

    data object Earlier : ThreadRow {
        override val key = "earlier"
    }

    data class Day(val label: String) : ThreadRow {
        override val key = "day-$label"
    }

    data class Line(val message: ChatMessage, val endsRun: Boolean) : ThreadRow {
        override val key = message.id
    }

    data object TypingNow : ThreadRow {
        override val key = "typing"
    }
}

private fun threadRows(page: MessagePage, leaving: Set<String>, typing: Boolean): List<ThreadRow> = buildList {
    if (page.hasMore) add(ThreadRow.Earlier)
    val messages = page.messages
    messages.forEachIndexed { index, message ->
        val day = dayLabel(message.createdAt)
        if (index == 0 || dayLabel(messages[index - 1].createdAt) != day) add(ThreadRow.Day(day))
        val next = messages.drop(index + 1).firstOrNull { it.id !in leaving }
        val endsRun = next == null || next.removed || next.senderRole != message.senderRole ||
            dayLabel(next.createdAt) != day
        add(ThreadRow.Line(message, endsRun))
    }
    if (typing) add(ThreadRow.TypingNow)
}

private fun authorName(conversation: Conversation, role: String): String = when (role) {
    "system" -> "Better Guests"
    conversation.role -> "You"
    else -> conversation.counterpartyName
}

@Composable
fun ThreadScreen(
    model: ThreadViewModel,
    realtime: Realtime,
    onBack: () -> Unit,
    onViewStay: (String) -> Unit,
    onOpenListing: (String) -> Unit,
    onNotice: (String) -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val connected by realtime.connected.collectAsStateWithLifecycle()
    val thread = state.thread
    var peopleOpen by remember { mutableStateOf(false) }
    var reporting by rememberSaveable { mutableStateOf(false) }
    var screenOrigin by remember { mutableStateOf(Offset.Zero) }
    var peopleBounds by remember { mutableStateOf(Rect.Zero) }
    BackHandler(enabled = peopleOpen) { peopleOpen = false }
    val toast = rememberBGErrorToast()
    val removal = rememberMessageRemoval(model, toast::show)
    BGErrorToast(toast)
    OneShotErrorToast(state.problem, model::problemShown)
    val composerFocus = remember { FocusRequester() }
    val reported = thread?.conversation
    if (reporting && reported != null) {
        ReportSheet(
            ReportSubject.OfConversation(reported.id, reported.reportTarget()),
            onSend = model::fileReport,
            onClose = { reporting = false },
        )
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    LifecycleStartEffect(model) {
        model.shown()
        onStopOrDispose { model.hidden() }
    }
    LaunchedEffect(model, realtime, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            realtime.frames().collect(model::onFrame)
        }
    }
    LaunchedEffect(state.departures) {
        state.departures.forEach { removal.controller?.leave(it.messageId, it.leavesNote) }
    }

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
            ThreadHeader(thread?.conversation, onBack, onReport = { reporting = true }) { conversation ->
                ConversationPeople(
                    conversation,
                    thread?.cover,
                    open = peopleOpen,
                    onToggle = { peopleOpen = true },
                    onStay = {
                        peopleOpen = false
                        onOpenListing(conversation.listingId)
                    },
                    onPerson = {
                        peopleOpen = false
                        onNotice("Other people's profiles aren't in the app yet.")
                    },
                    modifier = Modifier.onGloballyPositioned { peopleBounds = it.boundsInRoot() },
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(BG.colors.hairline))
            when {
                state.load is Load.Loading -> ThreadSkeleton(Modifier.weight(1f))
                state.load is Load.Failed -> EmptyState(
                    R.drawable.empty_lantern,
                    "Conversation didn’t load",
                    "Check your connection.",
                    Modifier.weight(1f),
                    "Try again",
                    model::load,
                )
                thread == null -> EmptyState(
                    R.drawable.empty_compass,
                    "Conversation not found",
                    modifier = Modifier.weight(1f),
                )
                else -> Box(Modifier.weight(1f)) {
                    val backdrop = rememberHazeState()
                    var composerHeight by remember { mutableStateOf(0) }
                    Messages(
                        thread,
                        state,
                        removal,
                        Modifier.fillMaxSize().hazeSource(backdrop).background(BG.colors.ground),
                        with(LocalDensity.current) { composerHeight.toDp() },
                        onEarlier = model::loadEarlier,
                        onRetry = { model.retry(it.id) },
                        onReact = model::react,
                        onViewStay = if (thread.conversation.isHost) ({ _ -> }) else onViewStay,
                        onNotice = onNotice,
                    )
                    Composer(
                        thread.conversation,
                        state.draft,
                        state.replyingTo,
                        composerFocus,
                        backdrop,
                        Modifier.align(Alignment.BottomCenter).onSizeChanged { composerHeight = it.height },
                        onDraft = model::draftChanged,
                        onCancelReply = { model.replyTo(null) },
                        onSend = model::send,
                    )
                }
            }
        }
        if (thread != null && !connected) {
            Reconnecting(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp))
        }
        if (thread != null) {
            MessageRemovalLayer(
                removal,
                screenOrigin,
                MessageMenuActions(
                    role = thread.conversation.role,
                    onReact = model::react,
                    onReply = {
                        model.replyTo(it)
                        composerFocus.requestFocus()
                    },
                    onRetry = { model.retry(it.id) },
                    onNotice = onNotice,
                ),
            )
        }
    }
}

@Composable
private fun Reconnecting(modifier: Modifier) {
    Row(
        modifier
            .shadow(10.dp, CircleShape)
            .background(BG.colors.primary, CircleShape)
            .padding(start = 14.dp, end = 18.dp, top = 10.dp, bottom = 10.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(Modifier.size(14.dp), color = BG.colors.onPrimary, strokeWidth = 2.dp)
        Text("Reconnecting", style = type(14.sp, BG.colors.onPrimary, FontWeight.Medium))
    }
}

@Composable
private fun ThreadHeader(
    conversation: Conversation?,
    onBack: () -> Unit,
    onReport: () -> Unit,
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
                    .clickable(role = Role.Button, onClick = onReport)
                    .semantics { contentDescription = "Report ${conversation.counterpartyName}" },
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
    state: ThreadState,
    removal: MessageRemoval,
    modifier: Modifier,
    bottomInset: Dp,
    onEarlier: () -> Unit,
    onRetry: (ChatMessage) -> Unit,
    onReact: (ChatMessage, String) -> Unit,
    onViewStay: (String) -> Unit,
    onNotice: (String) -> Unit,
) {
    val conversation = thread.conversation
    val messages = thread.page.messages
    val rows = threadRows(thread.page, removal.vanishing, state.theyAreTyping)
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val pace = replyTimeLabel(conversation.replyMinutes)
    var flashing by remember { mutableStateOf<String?>(null) }

    val keyboardHeight = WindowInsets.ime.getBottom(LocalDensity.current)
    val atEnd by remember { derivedStateOf { !list.canScrollForward } }
    val last = messages.lastOrNull()
    var shownLast by remember { mutableStateOf<String?>(null) }
    var shownFirst by remember { mutableStateOf<String?>(null) }
    val stayAtEnd = atEnd

    suspend fun showEnd() {
        if (rows.isNotEmpty()) list.scrollToItem(rows.lastIndex, Int.MAX_VALUE / 2)
    }

    LaunchedEffect(keyboardHeight, bottomInset) { showEnd() }
    LaunchedEffect(last?.id, last?.reactions?.size, state.theyAreTyping) {
        val sent = last != null && last.id != shownLast && last.delivery == Delivery.Sending
        val first = shownLast == null
        shownLast = last?.id
        if (first || sent || stayAtEnd) showEnd()
    }
    LaunchedEffect(messages.firstOrNull()?.id) {
        val previous = shownFirst
        shownFirst = messages.firstOrNull()?.id
        if (previous != null && previous != shownFirst) {
            val index = rows.indexOfFirst { it.key == previous }
            if (index > 0) list.scrollToItem(index - 1)
        }
    }

    fun jumpTo(id: String) {
        val index = rows.indexOfFirst { it.key == id }
        if (index < 0) {
            onNotice(FURTHER_BACK)
            return
        }
        scope.launch {
            list.animateScrollToItem((index - 1).coerceAtLeast(0))
            flashing = id
        }
    }

    Box(modifier) {
        if (messages.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, bottom = bottomInset),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(painterResource(R.drawable.empty_chat), null, Modifier.size(160.dp, 146.dp))
                Text("No messages yet", style = type(15.sp, BG.colors.ink2))
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().onGloballyPositioned { removal.viewport = it.boundsInRoot() },
                state = list,
                contentPadding = PaddingValues(
                    start = 12.dp,
                    end = 12.dp,
                    top = if (pace.isNotEmpty()) 52.dp else 12.dp,
                    bottom = 12.dp + bottomInset,
                ),
            ) {
                items(rows, key = { it.key }) { row ->
                    when (row) {
                        ThreadRow.Earlier -> Box(Modifier.fillMaxWidth(), Alignment.Center) {
                            BGButton(
                                "Load earlier messages",
                                onEarlier,
                                variant = BGButtonVariant.Ghost,
                                size = BGButtonSize.Sm,
                                loading = state.loadingEarlier,
                            )
                        }
                        is ThreadRow.Day -> {
                            val emptied = messages.none {
                                dayLabel(it.createdAt) == row.label && it.id !in removal.vanishing
                            }
                            Text(
                                row.label,
                                style = type(12.sp, BG.colors.ink2).copy(textAlign = TextAlign.Center),
                                modifier = Modifier
                                    .collapsing(removal.collapse.takeIf { emptied }, fades = true)
                                    .fillMaxWidth()
                                    .padding(top = 12.dp, bottom = 7.dp),
                            )
                        }
                        is ThreadRow.Line -> {
                            val message = row.message
                            val vanishing = message.id in removal.vanishing
                            Box(
                                Modifier
                                    .collapsing(removal.collapse.takeIf { vanishing })
                                    .padding(bottom = 3.dp),
                            ) {
                                when {
                                    message.removed -> Text(
                                        "${authorName(conversation, message.senderRole)} deleted a message",
                                        style = type(13.sp, BG.colors.ink3, lineHeight = 19.sp)
                                            .copy(fontStyle = FontStyle.Italic),
                                        modifier = Modifier.padding(start = noteInset, top = 2.dp, bottom = 2.dp),
                                    )
                                    message.senderRole == "system" -> SystemUpdate(message, onViewStay)
                                    else -> Bubble(
                                        conversation,
                                        message,
                                        row.endsRun,
                                        removal,
                                        flashing = flashing == message.id,
                                        onFlashed = { flashing = null },
                                        onRetry = { onRetry(message) },
                                        onReact = { onReact(message, it) },
                                        onQuote = ::jumpTo,
                                    )
                                }
                            }
                        }
                        ThreadRow.TypingNow -> TypingBubble(conversation)
                    }
                }
            }
        }
        if (pace.isNotEmpty()) {
            ReplyPace(
                "${conversation.counterpartyName} usually replies $pace",
                Modifier.align(Alignment.TopCenter).padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun ReplyPace(text: String, modifier: Modifier) {
    Row(
        modifier
            .padding(horizontal = 16.dp)
            .shadow(2.dp, CircleShape)
            .background(BG.colors.sunken, CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(BG.colors.verified, CircleShape))
        Text(text, style = type(13.sp, BG.colors.ink2), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TypingBubble(conversation: Conversation) {
    val still = rememberStillMotion()
    val wave = rememberInfiniteTransition(label = "typing")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .semantics {
                contentDescription = "${conversation.counterpartyName} is typing"
                liveRegion = LiveRegionMode.Polite
            },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Face(conversation, BGAvatarSize.Sm, Modifier.size(36.dp))
        Row(
            Modifier.background(BG.colors.bubbleReceived, bubbleShape).padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            repeat(3) { index ->
                val lift by wave.animateFloat(
                    0f,
                    1f,
                    infiniteRepeatable(
                        tween(DOT_MS),
                        RepeatMode.Reverse,
                        StartOffset(index * DOT_STAGGER_MS),
                    ),
                    label = "typingDot",
                )
                Box(
                    Modifier
                        .size(7.dp)
                        .graphicsLayer {
                            if (!still) {
                                translationY = -lift * 3.dp.toPx()
                                alpha = 0.5f + lift / 2
                            }
                        }
                        .background(BG.colors.ink3, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun SystemUpdate(message: ChatMessage, onViewStay: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = 320.dp)
                .background(BG.colors.sand, RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(message.body, style = type(14.sp, BG.colors.sandInk).copy(textAlign = TextAlign.Center))
            if (message.bookingId.isNotEmpty()) {
                Text(
                    "View stay",
                    style = type(14.sp, BG.colors.sandInk, FontWeight.SemiBold)
                        .copy(textDecoration = TextDecoration.Underline),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) { onViewStay(message.bookingId) }
                        .padding(6.dp),
                )
            }
            Text(clockTime(message.createdAt), style = type(11.sp, BG.colors.sandInk))
        }
    }
}

@Composable
private fun Bubble(
    conversation: Conversation,
    message: ChatMessage,
    endsRun: Boolean,
    removal: MessageRemoval,
    flashing: Boolean,
    onFlashed: () -> Unit,
    onRetry: () -> Unit,
    onReact: (String) -> Unit,
    onQuote: (String) -> Unit,
) {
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
    fun target(): MenuTarget? {
        val bounds = geometry.bounds() ?: return null
        return MenuTarget(message, mine, bounds) { geometry.snapshot(fill, ink, radius) }
    }
    fun openMenu() {
        removal.menu = target() ?: return
    }
    val latestTarget by rememberUpdatedState(::target)
    DisposableEffect(removal, message.id) {
        removal.targets[message.id] = { latestTarget() }
        onDispose { removal.targets.remove(message.id) }
    }
    val flash = remember(message.id) { Animatable(0f) }
    LaunchedEffect(flashing) {
        if (!flashing) return@LaunchedEffect
        flash.animateTo(1f, tween(FLASH_MS / 2))
        flash.animateTo(0f, tween(FLASH_MS / 2))
        onFlashed()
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
                val author = authorName(conversation, reply.senderRole)
                Text(
                    body.ifEmpty { "Message deleted" },
                    style = type(13.sp, if (quotesMine) BG.colors.bubbleSentInk else BG.colors.ink)
                        .copy(fontStyle = if (body.isEmpty()) FontStyle.Italic else FontStyle.Normal),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = extras
                        .animateContentSize(tween(SWEEP_TOTAL_MS, easing = closeGapEasing))
                        .alpha(QUOTE_ALPHA)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (quotesMine) BG.colors.bubbleSent else BG.colors.bubbleReceived)
                        .clickable(enabled = body.isNotEmpty(), role = Role.Button) { onQuote(reply.messageId) }
                        .semantics { contentDescription = "Replying to $author: ${body.ifEmpty { "message deleted" }}" }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
            Column(
                Modifier
                    .onGloballyPositioned { geometry.bubble = it }
                    .longPress(message.id, onLongPress = ::openMenu)
                    .then(if (vanishing) Modifier.dissolving(removal) else Modifier)
                    .graphicsLayer {
                        val grown = (if (held) 1.02f else 1f) + FLASH_SCALE * flash.value
                        scaleX = grown
                        scaleY = grown
                        alpha = if (message.delivery == Delivery.Failed) FAILED_ALPHA else 1f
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
                    message.shownText,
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
                when (message.delivery) {
                    Delivery.Failed -> Text(
                        "Not sent. Tap to try again",
                        style = type(12.sp, ink, FontWeight.SemiBold)
                            .copy(textDecoration = TextDecoration.Underline),
                        modifier = Modifier.clickable(role = Role.Button, onClick = onRetry).padding(top = 2.dp),
                    )
                    Delivery.Sending -> SendingNote(message.id, ink)
                    null -> Text(
                        clockTime(message.createdAt),
                        style = type(11.sp, ink),
                        modifier = Modifier.alpha(0.75f).onGloballyPositioned { geometry.time.coordinates = it },
                        onTextLayout = { geometry.time.layout = it },
                    )
                }
            }
            val groups = groupReactions(message.reactions, conversation.role)
            if (groups.isNotEmpty()) {
                Row(
                    extras.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    groups.forEach { group -> ReactionChip(group) { onReact(group.emoji) } }
                }
            }
        }
    }
}

@Composable
private fun SendingNote(messageId: String, ink: Color) {
    var late by remember(messageId) { mutableStateOf(false) }
    LaunchedEffect(messageId) {
        delay(SENDING_NOTE_DELAY_MS)
        late = true
    }
    Text("Sending", style = type(11.sp, ink), modifier = Modifier.alpha(if (late) 0.75f else 0f))
}

@Composable
private fun ReactionChip(group: ReactionGroup, onToggle: () -> Unit) {
    val ink = if (group.mine) BG.colors.sandInk else BG.colors.ink
    Row(
        Modifier
            .heightIn(min = 28.dp)
            .clip(CircleShape)
            .background(if (group.mine) BG.colors.sand else BG.colors.card)
            .border(1.dp, BG.colors.hairline, CircleShape)
            .toggleable(group.mine, role = Role.Button) { onToggle() }
            .padding(horizontal = 8.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(group.emoji, style = type(14.sp, ink), maxLines = 1)
        if (group.count > 1) Text("${group.count}", style = type(12.sp, ink, FontWeight.SemiBold), maxLines = 1)
    }
}

@Composable
private fun Composer(
    conversation: Conversation,
    draft: String,
    replyingTo: ChatMessage?,
    focus: FocusRequester,
    backdrop: HazeState,
    modifier: Modifier,
    onDraft: (String) -> Unit,
    onCancelReply: () -> Unit,
    onSend: () -> Unit,
) {
    val canSend = draft.isNotBlank()
    var field by remember { mutableStateOf(TextFieldValue(draft, TextRange(draft.length))) }
    if (field.text != draft) field = TextFieldValue(draft, TextRange(draft.length))
    val fieldShape = RoundedCornerShape(24.dp)
    val tint = BG.colors.bubbleSent.copy(alpha = SEND_TINT_ALPHA)
    val glass = GlassStyle {
        tint(tint)
        shape(CircleShape)
    }
    Column(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (replyingTo != null) ReplyingBanner(conversation, replyingTo, onCancelReply)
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
                field,
                {
                    val changed = it.text != draft
                    field = it
                    if (changed) onDraft(it.text)
                },
                Modifier
                    .weight(1f)
                    .padding(vertical = 9.dp)
                    .focusRequester(focus)
                    .semantics { contentDescription = "Message to ${conversation.counterpartyName}" },
                textStyle = type(15.sp),
                cursorBrush = SolidColor(BG.colors.ink),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                maxLines = 5,
                decorationBox = { input ->
                    if (draft.isEmpty()) Text("Write a message", style = type(15.sp, BG.colors.ink3))
                    input()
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
                    .clickable(enabled = canSend, role = Role.Button, onClick = onSend)
                    .semantics { contentDescription = "Send" },
                Alignment.Center,
            ) {
                Text("↑", style = type(20.sp, BG.colors.bubbleSentInk, FontWeight.SemiBold))
            }
        }
    }
}

@Composable
private fun ReplyingBanner(conversation: Conversation, replyingTo: ChatMessage, onCancel: () -> Unit) {
    val mine = replyingTo.senderRole == conversation.role
    val ink = if (mine) BG.colors.bubbleSentInk else BG.colors.ink2
    val name = if (mine) "yourself" else authorName(conversation, replyingTo.senderRole)
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (mine) BG.colors.bubbleSent else BG.colors.sunken, RoundedCornerShape(12.dp))
            .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Replying to $name", style = type(13.sp, ink, FontWeight.SemiBold))
            Text(replyingTo.body, style = type(13.sp, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onCancel)
                .semantics { contentDescription = "Cancel reply" },
            Alignment.Center,
        ) {
            BGIcon(BGGlyph.Close, size = 18.dp, color = ink)
        }
    }
}
