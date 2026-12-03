package com.betterguests.app.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.betterguests.app.R
import com.betterguests.app.data.MemberSource
import com.betterguests.app.data.Verdict
import com.betterguests.app.data.hostStatusLabel
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.data.Booking
import com.betterguests.app.data.BookingStatus
import com.betterguests.app.data.TripStay
import com.betterguests.app.data.formatCents
import com.betterguests.app.data.formatDay
import com.betterguests.app.data.formatMoment
import com.betterguests.ui.BG
import com.betterguests.ui.BGAvatar
import com.betterguests.ui.BGAvatarSize
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGDivider
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGTopBar

private val panelShape = RoundedCornerShape(BGRadius.card)

@Composable
fun ReservationScreen(
    model: LoadViewModel<Reservation?>,
    decisions: DecisionViewModel,
    member: MemberSource,
    onBack: () -> Unit,
    onSettled: (Booking?) -> Unit,
    messaging: Boolean,
    onMessage: (String) -> Unit,
    onUnavailable: (String) -> Unit,
) {
    val load by model.state.collectAsStateWithLifecycle()
    val decision by decisions.state.collectAsStateWithLifecycle()
    val reservation = (load as? Load.Ready)?.value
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
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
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
            close = true,
        )
        when (load) {
            Load.Loading -> ReservationSkeleton()
            Load.Failed -> EmptyState(
                R.drawable.empty_lantern,
                "This reservation didn't load",
                "Check your connection.",
                actionLabel = "Try again",
                onAction = model::refresh,
            )
            is Load.Ready -> if (reservation == null) {
                EmptyState(R.drawable.empty_compass, "Reservation not found")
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
                        IdLapsed { onUnavailable("Verify your ID on the website.") }
                    }
                } else {
                    message()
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
            GuestTierTag(booking)
            if (!isRequest) Text(booking.hostStatusLabel, style = type(13.sp, BG.colors.ink2))
            GuestRating(member, booking.id, booking.guestName)
        }
    }
}

@Composable
private fun StayTimes(booking: Booking, stay: TripStay?) {
    Column(
        Modifier.fillMaxWidth().raisedPanel(panelShape).padding(16.dp),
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
        Modifier.fillMaxWidth().raisedPanel(panelShape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PriceLine(booking.stayLine, formatCents(booking.listedStayCents))
        booking.discount?.let { PriceLine(it.line, it.amount) }
        BGDivider()
        PriceLine("Total", formatCents(booking.totalCents), FontWeight.SemiBold)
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
        Text("After you approve, the guest pays you directly.", style = type(15.sp, BG.colors.ink2, lineHeight = 22.sp))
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
                    enabled = !locked || busy == Verdict.Accept,
                    loading = busy == Verdict.Accept,
                    fullWidth = true,
                )
            }
        }
    }
}
