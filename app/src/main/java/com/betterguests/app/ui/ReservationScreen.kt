package com.betterguests.app.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.betterguests.app.R
import com.betterguests.app.data.MAX_REVIEW_NOTE
import com.betterguests.app.data.MemberSource
import com.betterguests.app.data.NOTE_REQUIRED
import com.betterguests.app.data.PhotoDecision
import com.betterguests.app.data.Verdict
import com.betterguests.app.data.hostRequestNote
import com.betterguests.app.data.hostStatusLabel
import com.betterguests.app.data.isApprovable
import com.betterguests.app.data.reviewLede
import com.betterguests.app.data.totalLabel
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.data.Booking
import com.betterguests.app.data.BookingStatus
import com.betterguests.app.data.ChoreTask
import com.betterguests.app.data.HostCashBack
import com.betterguests.app.data.TripStay
import com.betterguests.app.data.formatCents
import com.betterguests.app.data.formatDay
import com.betterguests.app.data.formatMoment
import com.betterguests.ui.BG
import com.betterguests.ui.BGAvatar
import com.betterguests.ui.BGAvatarSize
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGDivider
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGTextField
import com.betterguests.ui.BGTopBar
import java.time.ZoneId

private val panelShape = RoundedCornerShape(BGRadius.actionCard)

@Composable
fun ReservationScreen(
    model: LoadViewModel<Reservation?>,
    decisions: DecisionViewModel,
    photos: PhotoReviewViewModel,
    member: MemberSource,
    onBack: () -> Unit,
    onSettled: (Booking?) -> Unit,
    messaging: Boolean,
    onMessage: (String) -> Unit,
    onUnavailable: (String) -> Unit,
) {
    val load by model.state.collectAsStateWithLifecycle()
    val decision by decisions.state.collectAsStateWithLifecycle()
    val review by photos.state.collectAsStateWithLifecycle()
    val reservation = (load as? Load.Ready)?.value
    LifecycleResumeEffect(model) {
        model.reload { current, fresh -> current?.refreshedBy(fresh) ?: fresh }
        onPauseOrDispose {}
    }
    LaunchedEffect(decision.notice) {
        decision.notice?.let {
            onUnavailable(it)
            decisions.noticeShown()
        }
    }
    OneShotErrorToast(decision.refusal, decisions::refusalShown)
    OneShotErrorToast(review.problem, photos::problemShown)
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = tabBarClearance),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        val booking = reservation?.booking
        BGTopBar(
            title = when {
                booking == null -> "Reservation"
                booking.status == BookingStatus.Requested -> "Booking request"
                else -> booking.guestName
            },
            heading = true,
            onBack = onBack,
        )
        when (load) {
            Load.Loading -> ReservationSkeleton()
            Load.Failed -> EmptyState(
                R.drawable.empty_lantern,
                "This reservation didn't load",
                "Check your connection and try again.",
                actionLabel = "Try again",
                onAction = model::refresh,
            )
            is Load.Ready -> if (reservation == null) {
                EmptyState(R.drawable.empty_compass, "Reservation not found", "It may have been removed.")
            } else {
                Guest(reservation.booking, member)
                GuestReviewSummary(member, reservation.booking.id)
                StayTimes(reservation.booking, reservation.stay)
                Money(reservation.booking)
                val message = @Composable {
                    BGButton(
                        "Message ${reservation.booking.guestName}",
                        { onMessage(reservation.booking.id) },
                        variant = BGButtonVariant.Secondary,
                        enabled = !messaging,
                        fullWidth = true,
                    )
                }
                if (reservation.booking.status == BookingStatus.Requested) {
                    Decide(
                        reservation.booking,
                        decision,
                        onApprove = {
                            decisions.answer(reservation.booking, Verdict.Accept, onSettled = onSettled)
                        },
                        onDeny = { reason ->
                            decisions.answer(reservation.booking, Verdict.Reject, reason, onSettled)
                        },
                    )
                    message()
                    if (decision.idLapsed) {
                        IdLapsed { onUnavailable("Verifying your ID is on the website for now.") }
                    }
                } else {
                    message()
                    when {
                        reservation.cashBackFailed -> EmptyState(
                            R.drawable.empty_lantern,
                            "Chore photos did not load",
                            "Check your connection and try again.",
                            actionLabel = "Try again",
                            onAction = model::refresh,
                        )
                        reservation.cashBack != null && reservation.cashBack.bundles.isNotEmpty() ->
                            PhotoReview(reservation.cashBack, reservation.stay, photos) { submissionId, verdict ->
                                model.update { current ->
                                    current?.let {
                                        if (verdict == null) {
                                            it
                                        } else {
                                            it.copy(cashBack = it.cashBack?.marking(submissionId, verdict))
                                        }
                                    }
                                }
                                model.reload { current, fresh -> current?.refreshedBy(fresh) ?: fresh }
                            }
                    }
                }
            }
        }
    }
}

@Composable
private fun Guest(booking: Booking, member: MemberSource) {
    val isRequest = booking.status == BookingStatus.Requested
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        BGAvatar(booking.guestName, size = if (isRequest) BGAvatarSize.Lg else BGAvatarSize.Md)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                booking.guestName,
                style = type(22.sp, weight = FontWeight.SemiBold).copy(letterSpacing = (-0.02).em),
            )
            if (booking.guestVerified) VerifiedGuest()
            if (!isRequest) Text(booking.hostStatusLabel, style = type(13.sp, BG.colors.ink2))
            GuestRating(member, booking.id, booking.guestName)
        }
    }
}

@Composable
private fun StayTimes(booking: Booking, stay: TripStay?) {
    Column(
        Modifier.fillMaxWidth().raisedPanel(panelShape).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            listOf(booking.listingTitle, booking.listingPlace).filter(String::isNotEmpty).joinToString(" · "),
            style = type(15.sp, weight = FontWeight.Medium),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Moment("Check-in", booking.startsOn, stay?.let { formatMoment(it.checkInAt, it.timeZone) }, Modifier.weight(1f))
            Moment("Checkout", booking.endsOn, stay?.let { formatMoment(it.checkOutAt, it.timeZone) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Moment(label: String, day: String, time: String?, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = type(13.sp, BG.colors.ink2))
        Text(formatDay(day), style = type(16.sp, weight = FontWeight.SemiBold))
        if (!time.isNullOrEmpty()) Text(time, style = type(12.sp, BG.colors.ink2))
    }
}

@Composable
private fun Money(booking: Booking) {
    Column(
        Modifier.fillMaxWidth().raisedPanel(panelShape).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PriceLine(booking.stayLine, formatCents(booking.stayCents))
        if (booking.cleaningFeeCents > 0) {
            PriceLine(
                "Cleaning fee, refunded for chore photos you do not reject",
                formatCents(booking.cleaningFeeCents),
            )
        }
        BGDivider()
        PriceLine(totalLabel(booking), formatCents(booking.totalCents), FontWeight.SemiBold)
    }
}

@Composable
private fun Decide(
    booking: Booking,
    decision: DecisionState,
    onApprove: () -> Unit,
    onDeny: (String) -> Unit,
) {
    var denying by rememberSaveable { mutableStateOf(false) }
    var reason by rememberSaveable { mutableStateOf("") }
    val busy = decision.busy?.verdict
    val locked = busy != null
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(booking.hostRequestNote, style = type(15.sp, BG.colors.ink2, lineHeight = 22.sp))
        if (denying) {
            DenyReason(booking.guestName, reason, enabled = !locked) { reason = it }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BGButton(
                    "Back",
                    { denying = false },
                    Modifier.weight(1f),
                    variant = BGButtonVariant.Ghost,
                    enabled = !locked,
                    fullWidth = true,
                )
                BGButton(
                    "Deny request",
                    { onDeny(reason) },
                    Modifier.weight(1f),
                    variant = BGButtonVariant.Deny,
                    enabled = reason.isNotBlank(),
                    loading = busy == Verdict.Reject,
                    fullWidth = true,
                )
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BGButton(
                    "Deny",
                    { denying = true },
                    Modifier.weight(1f),
                    variant = BGButtonVariant.Deny,
                    enabled = !locked,
                    fullWidth = true,
                )
                BGButton(
                    "Approve",
                    onApprove,
                    Modifier.weight(1f),
                    variant = BGButtonVariant.Approve,
                    enabled = booking.isApprovable && (!locked || busy == Verdict.Accept),
                    loading = busy == Verdict.Accept,
                    fullWidth = true,
                )
            }
        }
    }
}

@Composable
private fun PhotoReview(
    trip: HostCashBack,
    stay: TripStay?,
    photos: PhotoReviewViewModel,
    onSettled: (submissionId: String, decision: PhotoDecision?) -> Unit,
) {
    val state by photos.state.collectAsStateWithLifecycle()
    val deadline = formatMoment(trip.settlesAt, stay?.timeZone ?: ZoneId.systemDefault().id)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        BGDivider()
        Text(
            "Chore photos",
            style = type(22.sp, weight = FontWeight.Medium),
            modifier = Modifier.padding(top = 8.dp).semantics { heading() },
        )
        Text(reviewLede(trip, deadline), style = type(15.sp, BG.colors.ink2, lineHeight = 22.sp))
        state.result?.let { result ->
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append("${result.label}. ") }
                        append(result.text)
                    },
                    style = type(15.sp, BG.colors.ink2, lineHeight = 22.sp),
                )
                BGButton("Dismiss", photos::dismissResult, variant = BGButtonVariant.Ghost, size = BGButtonSize.Sm)
            }
        }
        if (trip.isReviewOpen()) {
            trip.waiting.forEach { waiting ->
                val task = waiting.task
                key(task.submissionId ?: task.key) {
                    TaskPhoto(
                        task,
                        waiting.bundle,
                        busy = state.busyId != null && state.busyId == task.submissionId,
                        locked = state.busyId != null,
                    ) { submissionId, decision, note ->
                        photos.review(submissionId, task.label, decision, note, trip.cleaningFeeCents > 0) { sent ->
                            onSettled(submissionId, decision.takeIf { sent })
                        }
                    }
                }
            }
        }
        PriceLine(
            trip.moneyBackLine,
            "${formatCents(trip.moneyBackCents)} of ${formatCents(trip.capCents)}",
            FontWeight.Medium,
        )
    }
}

@Composable
private fun TaskPhoto(
    task: ChoreTask,
    bundle: String,
    busy: Boolean,
    locked: Boolean,
    onReview: (submissionId: String, decision: PhotoDecision, note: String) -> Unit,
) {
    var rejecting by rememberSaveable { mutableStateOf(false) }
    var note by rememberSaveable { mutableStateOf("") }
    var missingNote by rememberSaveable { mutableStateOf(false) }
    var broken by remember(task.photoUrl) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Box(contentAlignment = Alignment.Center) {
            RemotePhoto(
                task.photoUrl,
                Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(BGRadius.photo)),
                "Guest photo of ${task.label.lowercase()}",
                onError = { broken = true },
            )
            if (task.photoUrl == null || broken) {
                Text("Photo preview is not available.", style = type(14.sp, BG.colors.ink2))
            }
        }
        Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(task.label, style = type(18.sp, weight = FontWeight.SemiBold))
            Text(
                listOf(bundle, task.hint).filter(String::isNotEmpty).joinToString(" · "),
                style = type(14.sp, BG.colors.ink2),
            )
            val submissionId = task.submissionId
            when {
                submissionId == null -> Problem("We cannot review this photo yet. Open this reservation again to retry.")
                rejecting -> {
                    BGTextField(
                        note,
                        {
                            note = it.take(MAX_REVIEW_NOTE)
                            missingNote = false
                        },
                        "Why are you rejecting this photo?",
                        error = if (missingNote) NOTE_REQUIRED else null,
                        enabled = !busy,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        BGButton(
                            "Reject photo",
                            {
                                missingNote = note.isBlank()
                                if (!missingNote) onReview(submissionId, PhotoDecision.Reject, note)
                            },
                            variant = BGButtonVariant.Danger,
                            size = BGButtonSize.Md,
                            enabled = !locked || busy,
                            loading = busy,
                        )
                        BGButton(
                            "Cancel",
                            { rejecting = false },
                            variant = BGButtonVariant.Ghost,
                            size = BGButtonSize.Sm,
                            enabled = !busy,
                        )
                    }
                }
                else -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BGButton(
                        "Accept",
                        { onReview(submissionId, PhotoDecision.Approve, "") },
                        size = BGButtonSize.Md,
                        enabled = !locked || busy,
                        loading = busy,
                    )
                    BGButton(
                        "Reject",
                        {
                            rejecting = true
                            note = ""
                            missingNote = false
                        },
                        variant = BGButtonVariant.Danger,
                        size = BGButtonSize.Md,
                        enabled = !locked,
                    )
                }
            }
        }
    }
}
