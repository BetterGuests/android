package com.betterguests.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.R
import com.betterguests.app.data.Booking
import com.betterguests.app.data.MemberSource
import com.betterguests.app.data.Verdict
import com.betterguests.app.data.formatCents
import com.betterguests.app.data.formatRange
import com.betterguests.app.data.queueOrder
import com.betterguests.app.data.requestsLede
import com.betterguests.app.data.verdictFor
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGTopBar

private const val SETTLE_MS = 220
private const val TILT_PER_DP = 0.04f
private const val LEAVING_SHIFT = 0.4f
private const val LEAVING_TILT = 6f
private const val LEAVING_ALPHA = 0.5f

private val deckShape = RoundedCornerShape(BGRadius.actionCard)

@Composable
fun HostRequestsScreen(
    model: LoadViewModel<List<Booking>>,
    decisions: DecisionViewModel,
    member: MemberSource,
    onBack: () -> Unit,
    onSettled: (Booking?) -> Unit,
    onOpenReservation: (String) -> Unit,
    messaging: Boolean,
    onMessage: (String) -> Unit,
    onUnavailable: (String) -> Unit,
) {
    val load by model.state.collectAsStateWithLifecycle()
    val decision by decisions.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(model) {
        model.reload()
        onPauseOrDispose {}
    }
    LaunchedEffect(decision.notice) {
        decision.notice?.let {
            onUnavailable(it)
            decisions.noticeShown()
        }
    }
    OneShotErrorToast(decision.refusal, decisions::refusalShown)
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = tabBarClearance),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BGTopBar(title = "Booking requests", heading = true, onBack = onBack)
        when (val state = load) {
            Load.Loading -> HostRequestsSkeleton()
            Load.Failed -> EmptyState(
                R.drawable.empty_lantern,
                "Booking requests did not load",
                "Check your connection and try again.",
                actionLabel = "Try again",
                onAction = model::refresh,
            )
            is Load.Ready -> {
                val requests = state.value
                Text(requestsLede(requests.size), style = type(15.sp, BG.colors.ink2, lineHeight = 22.sp))
                if (decision.idLapsed) {
                    IdLapsed { onUnavailable("Verifying your ID is on the website for now.") }
                }
                queueOrder(requests, decision.skipped).firstOrNull()?.let { request ->
                    key(request.id) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                            SwipeRequest(
                                request,
                                member,
                                busy = decision.busy?.takeIf { it.bookingId == request.id }?.verdict,
                                locked = decision.busy != null || messaging,
                                onAccept = { decisions.answer(request, Verdict.Accept, onSettled = onSettled) },
                                onReject = { reason ->
                                    decisions.answer(request, Verdict.Reject, reason, onSettled)
                                },
                                onDetails = { onOpenReservation(request.id) },
                                onMessage = { onMessage(request.id) },
                                onSkip = { decisions.skip(request.id) }.takeIf { requests.size > 1 },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwipeRequest(
    request: Booking,
    member: MemberSource,
    busy: Verdict?,
    locked: Boolean,
    onAccept: () -> Unit,
    onReject: (String) -> Unit,
    onDetails: () -> Unit,
    onMessage: () -> Unit,
    onSkip: (() -> Unit)?,
) {
    var rejecting by rememberSaveable { mutableStateOf(false) }
    var reason by rememberSaveable { mutableStateOf("") }
    var dragging by remember { mutableStateOf(false) }
    var offset by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current.density
    val swipeable = !locked && !rejecting
    val accept by rememberUpdatedState(onAccept)
    val leaning = busy ?: if (dragging) verdictFor(offset / density, width / density) else null
    val direction = when (busy) {
        Verdict.Accept -> 1f
        Verdict.Reject -> -1f
        null -> 0f
    }
    val settle = if (dragging) snap<Float>() else tween(SETTLE_MS)
    val shift by animateFloatAsState(
        if (dragging) offset else direction * width * LEAVING_SHIFT, settle, label = "requestShift",
    )
    val tilt by animateFloatAsState(
        if (dragging) offset / density * TILT_PER_DP else direction * LEAVING_TILT, settle, label = "requestTilt",
    )
    val fade by animateFloatAsState(if (busy == null) 1f else LEAVING_ALPHA, settle, label = "requestFade")

    Box(
        Modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 12.dp)
            .onSizeChanged { width = it.width }
            .pointerInput(swipeable) {
                fun rest() {
                    dragging = false
                    offset = 0f
                }
                rest()
                if (!swipeable) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = {
                        val verdict = verdictFor(offset / density, width / density)
                        rest()
                        when (verdict) {
                            Verdict.Accept -> accept()
                            Verdict.Reject -> rejecting = true
                            null -> Unit
                        }
                    },
                    onDragCancel = { rest() },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        offset += amount
                    },
                )
            },
    ) {
        Box(
            Modifier.graphicsLayer {
                translationX = shift
                rotationZ = tilt
                alpha = fade
            },
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .restingPanel(deckShape)
                    .padding(16.dp)
                    .semantics { contentDescription = "Request from ${request.guestName}" },
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    request.guestName,
                    style = type(24.sp, weight = FontWeight.SemiBold),
                    modifier = Modifier.semantics { heading() },
                )
                if (request.guestVerified) VerifiedGuest()
                GuestRating(member, request.id, request.guestName)
                GuestReviewSummary(member, request.id)
                Text(request.listingTitle, style = type(14.sp, BG.colors.ink2))
                Text(formatRange(request.startsOn, request.endsOn), style = type(18.sp))
                Text(
                    "${request.nights} ${if (request.nights == 1) "night" else "nights"} · " +
                        formatCents(request.totalCents),
                    style = type(14.sp, BG.colors.ink2),
                )
                if (request.cleaningFeeCents > 0) {
                    Text(
                        "Includes a ${formatCents(request.cleaningFeeCents)} cleaning fee, " +
                            "refunded for chore photos you do not reject.",
                        style = type(14.sp, BG.colors.ink2),
                    )
                }
                Column(Modifier.fillMaxWidth().keepingSwipesOut(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (rejecting) {
                        Denial(
                            request.guestName,
                            reason,
                            busy = busy,
                            locked = locked,
                            onReason = { reason = it },
                            onDeny = { onReject(reason) },
                            onBack = { rejecting = false },
                        )
                    } else {
                        Choices(
                            busy = busy,
                            locked = locked,
                            onDeny = { rejecting = true },
                            onAccept = onAccept,
                            onDetails = onDetails,
                            onMessage = onMessage,
                            onSkip = onSkip,
                        )
                    }
                }
            }
            if (leaning != null) {
                VerdictStamp(leaning, Modifier.align(Alignment.TopEnd).padding(18.dp))
            }
        }
    }
}

private fun Modifier.keepingSwipesOut(): Modifier = pointerInput(Unit) {
    detectHorizontalDragGestures { change, _ -> change.consume() }
}

@Composable
private fun Denial(
    guestName: String,
    reason: String,
    busy: Verdict?,
    locked: Boolean,
    onReason: (String) -> Unit,
    onDeny: () -> Unit,
    onBack: () -> Unit,
) {
    Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DenyReason(guestName, reason, enabled = !locked, onChange = onReason)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BGButton(
                "Deny request",
                onDeny,
                variant = BGButtonVariant.Deny,
                size = BGButtonSize.Md,
                enabled = reason.isNotBlank() && (!locked || busy == Verdict.Reject),
                loading = busy == Verdict.Reject,
            )
            BGButton(
                "Back",
                onBack,
                variant = BGButtonVariant.Ghost,
                size = BGButtonSize.Md,
                enabled = !locked,
            )
        }
    }
}

@Composable
private fun Choices(
    busy: Verdict?,
    locked: Boolean,
    onDeny: () -> Unit,
    onAccept: () -> Unit,
    onDetails: () -> Unit,
    onMessage: () -> Unit,
    onSkip: (() -> Unit)?,
) {
    Row(
        Modifier.padding(top = 14.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BGButton(
            "Deny",
            onDeny,
            Modifier.weight(1f),
            variant = BGButtonVariant.Deny,
            size = BGButtonSize.Md,
            enabled = !locked,
            fullWidth = true,
        )
        BGButton(
            "Approve",
            onAccept,
            Modifier.weight(1f),
            variant = BGButtonVariant.Approve,
            size = BGButtonSize.Md,
            enabled = !locked || busy == Verdict.Accept,
            loading = busy == Verdict.Accept,
            fullWidth = true,
        )
    }
    Text(
        "Swipe right to approve, left to deny.",
        style = type(13.sp, BG.colors.ink2).copy(textAlign = TextAlign.Center),
        modifier = Modifier.fillMaxWidth(),
    )
    BGButton(
        "Details",
        onDetails,
        Modifier.padding(top = 8.dp),
        variant = BGButtonVariant.Link,
        size = BGButtonSize.Md,
        enabled = !locked,
    )
    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BGButton(
            "Message",
            onMessage,
            variant = BGButtonVariant.Ghost,
            size = BGButtonSize.Md,
            enabled = !locked,
        )
        if (onSkip != null) {
            BGButton(
                "Skip",
                onSkip,
                variant = BGButtonVariant.Ghost,
                size = BGButtonSize.Md,
                enabled = !locked,
            )
        }
    }
}

@Composable
private fun VerdictStamp(verdict: Verdict, modifier: Modifier) {
    val color = if (verdict == Verdict.Reject) BG.colors.error else BG.colors.ink
    Text(
        if (verdict == Verdict.Accept) "Approve" else "Deny",
        style = type(15.sp, color, FontWeight.SemiBold),
        modifier = modifier
            .border(2.dp, color, RoundedCornerShape(BGRadius.pill))
            .padding(horizontal = 14.dp, vertical = 4.dp),
    )
}
