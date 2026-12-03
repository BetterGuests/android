package com.betterguests.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.R
import com.betterguests.app.data.Arrival
import com.betterguests.app.data.BookingStatus
import com.betterguests.app.data.StepState
import com.betterguests.app.data.TripAction
import com.betterguests.app.data.TripCardModel
import com.betterguests.app.data.TripStep
import com.betterguests.app.data.formatCents
import com.betterguests.app.data.formatMoment
import com.betterguests.app.data.formatDay
import com.betterguests.app.data.tripCard
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGErrorToast
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGTopBar
import com.betterguests.ui.rememberBGErrorToast
import java.net.URLEncoder
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.betterguests.app.data.CancellationOptions
import com.betterguests.app.data.Realtime
import com.betterguests.app.data.TRIP_FRAMES
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge

private const val REFRESH_MS = 60_000L
private const val REVIEWS_STUB = "Reviews aren't in the app yet."
private const val PAY_STUB = "Payments aren't in the app yet."
private const val VERIFY_STUB = "Verify your ID on the website."
private const val REPORT_STUB = "Reporting a problem isn't in the app yet."
private val photoPhases = setOf("checked_in", "checked_out", "completed")
private val earningPhases = setOf("check_in_open", "checked_in")

class TripDetailLinks(
    val onOpenStay: (String) -> Unit,
    val onMessage: (bookingId: String) -> Unit,
    val onCheckout: (bookingId: String) -> Unit,
    val onPhotos: (bookingId: String) -> Unit,
    val onNotice: (String) -> Unit,
    val onBack: () -> Unit,
)

@Composable
fun TripDetailScreen(
    model: LoadViewModel<TripDetail?>,
    actions: TripActionsViewModel,
    realtime: Realtime,
    messaging: Boolean,
    onHostBooking: (String) -> Unit,
    links: TripDetailLinks,
) {
    val load by model.state.collectAsStateWithLifecycle()
    val acting by actions.state.collectAsStateWithLifecycle()
    val detail = (load as? Load.Ready)?.value
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(model, realtime, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            model.reload()
            merge(
                realtime.frames().filter { it.type in TRIP_FRAMES },
                flow<Unit> {
                    while (true) {
                        delay(REFRESH_MS)
                        emit(Unit)
                    }
                },
            ).collect { model.reload() }
        }
    }
    LaunchedEffect(detail?.booking?.isHost) {
        if (detail?.booking?.isHost == true) onHostBooking(detail.booking.id)
    }
    LaunchedEffect(acting.notice) {
        acting.notice?.let {
            links.onNotice(it)
            actions.noticeShown()
        }
    }
    OneShotErrorToast(acting.problem, actions::problemShown)
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = tabBarClearance),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BGTopBar(title = "Your trip", heading = true, onBack = links.onBack)
        when (val state = load) {
            Load.Loading -> TripDetailSkeleton()
            Load.Failed -> EmptyState(
                R.drawable.empty_lantern,
                "This trip didn't load",
                "Check your connection.",
                actionLabel = "Try again",
                onAction = model::refresh,
            )
            is Load.Ready -> {
                val trip = state.value
                when {
                    trip == null -> EmptyState(R.drawable.empty_compass, "Trip not found")
                    trip.booking.isHost -> TripDetailSkeleton()
                    else -> {
                        TripListing(trip) { links.onOpenStay(trip.booking.listingId) }
                        TripCard(
                            trip,
                            tripCard(trip.booking, trip.stay, trip.reviews),
                            busy = acting.busy,
                            messaging = messaging,
                            onCheckIn = {
                                actions.checkIn(
                                    trip.booking.id,
                                    { stay -> model.update { current -> current?.copy(stay = stay) } },
                                    { model.reload() },
                                )
                            },
                            onWithdraw = actions::askToWithdraw,
                            onCancel = actions::askToCancel,
                            onRetry = { model.reload() },
                            links = links,
                        )
                    }
                }
            }
        }
    }
    when (val asked = acting.confirm) {
        TripConfirm.Withdraw -> ConfirmRemoval(
            title = "Cancel this request?",
            message = "Your dates will be released.",
            busy = false,
            error = null,
            onCancel = actions::keep,
            onConfirm = {
                detail?.let { actions.withdraw(it.booking.id) { booking -> model.update { current ->
                    current?.copy(booking = booking)
                } } }
            },
            confirmLabel = "Cancel request",
            cancelLabel = "Keep request",
        )
        is TripConfirm.CancelBooking -> ConfirmRemoval(
            title = "Cancel this booking?",
            message = asked.terms.warning(detail?.stay?.timeZone.orEmpty()),
            busy = acting.busy,
            error = null,
            onCancel = actions::keep,
            onConfirm = {
                detail?.let { actions.cancel(it.booking.id, asked.terms) { model.reload() } }
            },
            confirmLabel = "Cancel booking",
            busyLabel = "Cancelling…",
            cancelLabel = "Keep booking",
        )
        null -> Unit
    }
}

@Composable
private fun TripListing(detail: TripDetail, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(BGRadius.chip)
    val shown = detail.listing != null
    Row(
        Modifier
            .fillMaxWidth()
            .liftedCard(shape)
            .clip(shape)
            .clickable(enabled = shown, role = Role.Button, onClick = onOpen)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RemotePhoto(detail.listing?.cardPhotos?.firstOrNull(), Modifier.size(96.dp).clip(RoundedCornerShape(8.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(detail.booking.listingTitle, style = type(17.sp, weight = FontWeight.SemiBold))
            Text(detail.booking.listingPlace, style = type(14.sp, BG.colors.ink2))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (shown) "View listing" else "Listing unavailable",
                    style = type(14.sp, weight = FontWeight.Medium),
                )
                if (shown) BGIcon(BGGlyph.ChevronRight, size = 14.dp)
            }
        }
    }
}

@Composable
private fun TripCard(
    detail: TripDetail,
    model: TripCardModel,
    busy: Boolean,
    messaging: Boolean,
    onCheckIn: () -> Unit,
    onWithdraw: () -> Unit,
    onCancel: (CancellationOptions) -> Unit,
    onRetry: () -> Unit,
    links: TripDetailLinks,
) {
    val booking = detail.booking
    val shape = RoundedCornerShape(BGRadius.card)
    val address = detail.stay?.address
    val arrival = detail.stay?.arrival?.takeIf {
        booking.status == BookingStatus.Confirmed && detail.stay.phase != "checked_out"
    }
    Column(
        Modifier.fillMaxWidth().liftedCard(shape, 14.dp).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                model.headline,
                style = type(28.sp, weight = FontWeight.Medium, lineHeight = 31.sp).copy(letterSpacing = (-0.04).em),
                modifier = Modifier.semantics { heading() },
            )
            if (model.note.isNotEmpty()) Text(model.note, style = type(15.sp, BG.colors.ink2, lineHeight = 22.sp))
        }

        val actionLabel = when (model.action) {
            TripAction.Pay -> "Pay ${formatCents(booking.totalCents)}"
            TripAction.CheckIn -> "Check in"
            TripAction.Checkout -> if (detail.stay?.phase == "checked_out") "Finish checkout" else "Start checkout"
            TripAction.Review -> "Leave a review"
            TripAction.SeeReviews -> "See reviews"
            TripAction.Rebook ->
                if (booking.status == BookingStatus.Completed) "Book again" else "Try other dates"
            TripAction.None -> null
        }
        if (actionLabel != null) {
            BGButton(
                actionLabel,
                {
                    when (model.action) {
                        TripAction.Pay -> links.onNotice(PAY_STUB)
                        TripAction.CheckIn -> onCheckIn()
                        TripAction.Checkout -> links.onCheckout(booking.id)
                        TripAction.Review, TripAction.SeeReviews -> links.onNotice(REVIEWS_STUB)
                        TripAction.Rebook ->
                            if (detail.listing != null) links.onOpenStay(booking.listingId) else links.onBack()
                        TripAction.None -> Unit
                    }
                },
                variant = if (model.action == TripAction.SeeReviews) {
                    BGButtonVariant.Secondary
                } else {
                    BGButtonVariant.Accent
                },
                size = BGButtonSize.Md,
                loading = busy && model.action == TripAction.CheckIn,
                fullWidth = true,
            )
        }

        if (address != null) {
            val uri = LocalUriHandler.current
            val toast = rememberBGErrorToast()
            BGErrorToast(toast)
            Part("Address") {
                SelectionContainer { Text(address.lines.joinToString("\n"), style = type(15.sp, lineHeight = 22.sp)) }
                Text(
                    "Open in Maps",
                    style = type(15.sp),
                    modifier = Modifier.clickable(role = Role.Button) {
                        val query = URLEncoder.encode(address.lines.joinToString(", "), "UTF-8")
                        runCatching { uri.openUri("https://www.google.com/maps/search/?api=1&query=$query") }
                            .onFailure { toast.show("No app can open maps.") }
                    },
                )
            }
        }

        if (arrival != null) GettingIn(arrival)

        if (model.steps.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Hairline()
                Spacer(Modifier.height(8.dp))
                model.steps.forEach { Step(it) }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Hairline()
            Spacer(Modifier.height(14.dp))
            if (model.steps.isEmpty()) MoneyLine("Dates", "${formatDay(booking.startsOn)} to ${formatDay(booking.endsOn)}")
            MoneyLine(booking.stayLine, formatCents(booking.listedStayCents))
            booking.discount?.let { MoneyLine(it.line, it.amount) }
            if (booking.cleaningFeeCents > 0) {
                MoneyLine("Cleaning fee, back with chore photos", formatCents(booking.cleaningFeeCents))
            }
            MoneyLine(model.totalLabel, formatCents(booking.totalCents), total = true)
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Hairline()
            Spacer(Modifier.height(14.dp))
            BGButton(
                "Message ${booking.hostName}",
                { links.onMessage(booking.id) },
                variant = BGButtonVariant.Secondary,
                size = BGButtonSize.Md,
                enabled = !messaging,
                fullWidth = true,
            )
            if (model.canWithdraw) {
                BGButton(
                    "Cancel request",
                    onWithdraw,
                    variant = BGButtonVariant.Danger,
                    size = BGButtonSize.Md,
                    loading = busy,
                    fullWidth = true,
                )
            }
            TripExtras(detail, onRetry, links.onPhotos, links.onNotice)
            Cancellation(detail, onCancel, onRetry, links.onNotice)
        }
    }
}

@Composable
private fun TripExtras(
    detail: TripDetail,
    onRetry: () -> Unit,
    onPhotos: (bookingId: String) -> Unit,
    onNotice: (String) -> Unit,
) {
    val booking = detail.booking
    val phase = detail.stay?.phase
    val open = booking.status == BookingStatus.Requested || booking.status == BookingStatus.Pending
    if (detail.detailsFailed) {
        BGButton(
            "Load check-in details again",
            onRetry,
            variant = BGButtonVariant.Secondary,
            size = BGButtonSize.Md,
            fullWidth = true,
        )
    }
    when {
        phase in photoPhases -> BGButton(
            "Cash back photos",
            { onPhotos(booking.id) },
            variant = BGButtonVariant.Secondary,
            size = BGButtonSize.Md,
            fullWidth = true,
        )
        phase in earningPhases && detail.maxBackCents > 0 -> BGButton(
            "Get up to ${formatCents(detail.maxBackCents)} back",
            { onPhotos(booking.id) },
            variant = BGButtonVariant.Link,
            size = BGButtonSize.Md,
        )
        open && !booking.guestVerified -> BGButton(
            "Verify your ID to earn money back",
            { onNotice(VERIFY_STUB) },
            variant = BGButtonVariant.Link,
            size = BGButtonSize.Md,
        )
    }
}

@Composable
private fun Cancellation(
    detail: TripDetail,
    onCancel: (CancellationOptions) -> Unit,
    onRetry: () -> Unit,
    onNotice: (String) -> Unit,
) {
    val zone = detail.stay?.timeZone.orEmpty()
    if (detail.cancellationFailed) {
        Part("Cancel and refunds") {
            Text("Refund details didn’t load.", style = type(15.sp, BG.colors.ink2))
            BGButton(
                "Try again",
                onRetry,
                variant = BGButtonVariant.Secondary,
                size = BGButtonSize.Md,
                fullWidth = true,
            )
        }
    }
    val options = detail.cancellation ?: return
    options.cancellation?.let {
        Part(it.headline) { Words(it.outcome(options.viewerIsGuest)) }
    }
    options.report?.let {
        Part(it.title) {
            Words(it.details)
            Words(it.status)
        }
    }
    if (options.canReport && options.reportClosesAt.isNotEmpty()) {
        Part("Something wrong?") {
            Words(
                "Report entry or listing problems by ${formatMoment(options.reportClosesAt, zone)}.",
            )
            BGButton(
                "Report a problem",
                { onNotice(REPORT_STUB) },
                variant = BGButtonVariant.Secondary,
                size = BGButtonSize.Md,
                fullWidth = true,
            )
        }
    }
    if (options.canCancel) {
        BGButton(
            "Cancel booking",
            { onCancel(options) },
            variant = BGButtonVariant.Ghost,
            size = BGButtonSize.Md,
        )
    }
}

@Composable
private fun Words(text: String) {
    Text(text, style = type(15.sp, BG.colors.ink2, lineHeight = 22.sp))
}

@Composable
private fun Hairline() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(BG.colors.hairline))
}

@Composable
private fun Part(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Hairline()
        Spacer(Modifier.height(12.dp))
        Text(title, style = type(16.sp, weight = FontWeight.SemiBold))
        content()
    }
}

@Composable
private fun GettingIn(arrival: Arrival) {
    var leaving by rememberSaveable { mutableStateOf(false) }
    Part("Getting in") {
        if (arrival.entryCode.isNotEmpty()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(BG.colors.sunken, RoundedCornerShape(BGRadius.input))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("Entry code", style = type(13.sp, BG.colors.ink2))
                SelectionContainer {
                    Text(
                        arrival.entryCode,
                        style = type(32.sp, weight = FontWeight.SemiBold).copy(letterSpacing = 0.08.em),
                    )
                }
            }
        }
        if (arrival.entryInstructions.isNotEmpty()) {
            Text(arrival.entryInstructions, style = type(15.sp, lineHeight = 22.sp))
        }
        if (arrival.wifiName.isNotEmpty()) {
            MoneyLine("Wi-Fi", arrival.wifiName)
            if (arrival.wifiPassword.isNotEmpty()) MoneyLine("Password", arrival.wifiPassword)
        }
        if (arrival.checkoutInstructions.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().height(32.dp).clickable(role = Role.Button) { leaving = !leaving },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Before you leave", style = type(15.sp, weight = FontWeight.Medium))
                BGIcon(BGGlyph.ChevronRight, size = 16.dp)
            }
            if (leaving) Text(arrival.checkoutInstructions, style = type(15.sp, lineHeight = 22.sp))
        }
    }
}

@Composable
private fun Step(step: TripStep) {
    Row(
        Modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val mark = Modifier.size(20.dp)
        when (step.state) {
            StepState.Done -> Box(mark.background(BG.colors.verifiedInk, CircleShape), Alignment.Center) {
                BGIcon(BGGlyph.Check, size = 12.dp, color = BG.colors.card, strokeWidth = 3f)
            }
            StepState.Now -> Box(mark.border(6.dp, BG.colors.ink, CircleShape))
            StepState.Todo -> Box(mark.border(2.dp, BG.colors.secondaryBorder, CircleShape))
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                step.label,
                style = type(
                    15.sp,
                    if (step.state == StepState.Todo) BG.colors.ink2 else BG.colors.ink,
                    if (step.state == StepState.Now) FontWeight.SemiBold else FontWeight.Normal,
                    20.sp,
                ),
            )
            if (step.detail.isNotEmpty()) Text(step.detail, style = type(13.sp, BG.colors.ink2))
        }
    }
}

@Composable
private fun MoneyLine(label: String, value: String, total: Boolean = false) {
    val size = if (total) 17.sp else 15.sp
    val weight = if (total) FontWeight.SemiBold else FontWeight.Normal
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            label,
            style = type(size, if (total) BG.colors.ink else BG.colors.ink2, weight),
            modifier = Modifier.weight(1f),
        )
        Text(value, style = type(size, weight = weight), overflow = TextOverflow.Ellipsis)
    }
}
