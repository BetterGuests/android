package com.betterguests.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGSkeleton
import com.betterguests.ui.BGTextField
import com.betterguests.ui.BGTopBar
import java.time.ZoneId

private const val MAXIMUM_REASON = 500

private val cardShape = RoundedCornerShape(22.dp)

@Composable
fun ReservationScreen(
    model: LoadViewModel<Reservation?>,
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    onUnavailable: (String) -> Unit,
) {
    val load by model.state.collectAsStateWithLifecycle()
    val reservation = (load as? Load.Ready)?.value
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
            Load.Loading -> BGSkeleton(Modifier.fillMaxWidth().height(420.dp), radius = 22.dp)
            Load.Failed -> StateScreen(
                "This reservation didn't load",
                "Check your connection and try again.",
                Modifier.height(360.dp),
                "Try again",
                model::refresh,
            )
            is Load.Ready -> if (reservation == null) {
                StateScreen("Reservation not found", "It may have been removed.", Modifier.height(360.dp))
            } else {
                Guest(reservation.booking)
                StayTimes(reservation.booking, reservation.stay)
                Money(reservation.booking)
                val message = @Composable {
                    BGButton(
                        "Message ${reservation.booking.guestName}",
                        { onMessage(reservation.booking.id) },
                        variant = BGButtonVariant.Secondary,
                        fullWidth = true,
                    )
                }
                if (reservation.booking.status == BookingStatus.Requested) {
                    Decide(reservation.booking, onUnavailable)
                    message()
                } else {
                    message()
                    when {
                        reservation.cashBackFailed -> StateScreen(
                            "Task photos did not load",
                            "Check your connection and try again.",
                            Modifier.height(280.dp),
                            "Try again",
                            model::refresh,
                        )
                        reservation.cashBack != null && reservation.cashBack.bundles.isNotEmpty() ->
                            PhotoReview(reservation.cashBack, reservation.stay, onUnavailable)
                    }
                }
            }
        }
    }
}

@Composable
private fun Guest(booking: Booking) {
    val isRequest = booking.status == BookingStatus.Requested
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        BGAvatar(booking.guestName, size = if (isRequest) BGAvatarSize.Lg else BGAvatarSize.Md)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(booking.guestName, style = type(19.sp, weight = FontWeight.Medium))
            if (booking.guestVerified) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    BGIcon(BGGlyph.Verified, size = 16.dp, color = BG.colors.verifiedInk)
                    Text("Verified guest", style = type(13.sp, BG.colors.verifiedInk, FontWeight.Medium))
                }
            }
            if (!isRequest) Text(booking.status.tripLabel, style = type(13.sp, BG.colors.ink2))
        }
    }
}

@Composable
private fun StayTimes(booking: Booking, stay: TripStay?) {
    Column(
        Modifier.fillMaxWidth().liftedCard(cardShape).padding(16.dp),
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
        Modifier.fillMaxWidth().liftedCard(cardShape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val nightsWord = if (booking.nights == 1) "night" else "nights"
        PriceLine(
            "${formatCents(booking.nightlyPriceCents)} × ${booking.nights} $nightsWord",
            formatCents(booking.nightlyPriceCents * booking.nights),
        )
        if (booking.cleaningFeeCents > 0) {
            PriceLine(
                "Cleaning fee, refunded for chore photos you do not reject",
                formatCents(booking.cleaningFeeCents),
            )
        }
        BGDivider()
        PriceLine("Total", formatCents(booking.totalCents), FontWeight.SemiBold)
    }
}

@Composable
private fun Decide(booking: Booking, onUnavailable: (String) -> Unit) {
    var denying by rememberSaveable { mutableStateOf(false) }
    var reason by rememberSaveable { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (denying) {
            Text("Why are you denying ${booking.guestName}?", style = type(15.sp, weight = FontWeight.Medium))
            BasicTextField(
                reason,
                { reason = it.take(MAXIMUM_REASON) },
                textStyle = type(15.sp),
                cursorBrush = SolidColor(BG.colors.ink),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 110.dp)
                    .background(BG.colors.sunken, RoundedCornerShape(BGRadius.input))
                    .padding(14.dp)
                    .semantics { contentDescription = "Reason" },
            )
            Text(
                "${booking.guestName} will see this. Their card hold is released.",
                style = type(13.sp, BG.colors.ink2),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BGButton("Back", { denying = false }, Modifier.weight(1f), variant = BGButtonVariant.Ghost, fullWidth = true)
                BGButton(
                    "Send denial",
                    { onUnavailable("Denying is not connected yet. Nothing was sent to ${booking.guestName}.") },
                    Modifier.weight(1f),
                    variant = BGButtonVariant.Deny,
                    enabled = reason.isNotBlank(),
                    fullWidth = true,
                )
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BGButton("Deny", { denying = true }, Modifier.weight(1f), variant = BGButtonVariant.Deny, fullWidth = true)
                BGButton(
                    "Approve",
                    { onUnavailable("Approving is not connected yet. The request is unchanged.") },
                    Modifier.weight(1f),
                    fullWidth = true,
                )
            }
        }
        StubNote("Answers aren't sent from the app yet.")
    }
}

private fun reviewLede(trip: HostCashBack, timeZone: String): String {
    val deadline = formatMoment(trip.settlesAt, timeZone)
    if (!trip.isReviewOpen()) return "Review closed on $deadline."
    if (trip.waiting.isEmpty()) return if (trip.hasReviewed) "Photos already reviewed." else "No photos sent yet."
    val outcome = if (trip.cleaningFeeCents > 0) {
        "share of the cleaning fee goes back to your guest."
    } else {
        "cash back comes out of your payout."
    }
    return "Reject anything not done by $deadline. After that, every photo you have not rejected counts and its $outcome"
}

@Composable
private fun PhotoReview(trip: HostCashBack, stay: TripStay?, onUnavailable: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Task photos", style = type(19.sp, weight = FontWeight.Medium), modifier = Modifier.semantics { heading() })
        Text(
            reviewLede(trip, stay?.timeZone ?: ZoneId.systemDefault().id),
            style = type(14.sp, BG.colors.ink2, lineHeight = 20.sp),
        )
        if (trip.isReviewOpen()) {
            trip.waiting.forEach { TaskPhoto(it.task, it.bundle, onUnavailable) }
        }
        PriceLine(
            "${trip.moneyBackName} ${if (trip.settled) "returned" else "on track"}",
            "${formatCents(if (trip.settled) trip.earnedCents else trip.expectedCents)} of ${formatCents(trip.capCents)}",
            FontWeight.Medium,
        )
    }
}

@Composable
private fun TaskPhoto(task: ChoreTask, bundle: String, onUnavailable: (String) -> Unit) {
    var rejecting by rememberSaveable(task.key) { mutableStateOf(false) }
    var note by rememberSaveable(task.key) { mutableStateOf("") }
    var missingNote by rememberSaveable(task.key) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().liftedCard(cardShape).clip(cardShape)) {
        Box(contentAlignment = Alignment.Center) {
            RemotePhoto(
                task.photoUrl,
                Modifier.fillMaxWidth().aspectRatio(4f / 3f),
                "Guest photo of ${task.label.lowercase()}",
            )
            if (task.photoUrl == null) Text("Photo preview is not available.", style = type(13.sp, BG.colors.ink3))
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(task.label, style = type(16.sp, weight = FontWeight.SemiBold))
            Text(
                listOf(bundle, task.hint).filter(String::isNotEmpty).joinToString(" · "),
                style = type(13.sp, BG.colors.ink2),
            )
            when {
                task.submissionId == null -> Text(
                    "We cannot review this photo here yet. The server did not send its id.",
                    style = type(13.sp, BG.colors.error),
                )
                rejecting -> {
                    BGTextField(
                        note,
                        { note = it },
                        "Why are you rejecting it?",
                        error = if (missingNote) "Tell your guest why." else null,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        BGButton(
                            "Reject photo",
                            {
                                missingNote = note.isBlank()
                                if (!missingNote) onUnavailable("Rejecting photos is not connected yet. Nothing was sent.")
                            },
                            variant = BGButtonVariant.Danger,
                            size = BGButtonSize.Md,
                        )
                        BGButton("Cancel", { rejecting = false }, variant = BGButtonVariant.Ghost, size = BGButtonSize.Sm)
                    }
                }
                else -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BGButton(
                        "Accept",
                        { onUnavailable("Accepting photos is not connected yet. Nothing was sent.") },
                        size = BGButtonSize.Md,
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
                    )
                }
            }
        }
    }
}
