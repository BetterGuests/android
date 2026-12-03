package com.betterguests.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.betterguests.app.data.Booking
import com.betterguests.app.data.MemberSource
import com.betterguests.app.data.Review
import com.betterguests.app.data.ReviewList
import com.betterguests.app.data.ReviewSummary
import com.betterguests.app.data.hostRatingLine
import com.betterguests.ui.BG
import com.betterguests.ui.BGAvatar
import com.betterguests.ui.BGAvatarSize
import com.betterguests.ui.BGCloseButton
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGVerifiedStamp
import java.io.IOException
import kotlinx.coroutines.launch

private const val MAXIMUM_STARS = 5

private suspend fun <T> hiddenOnFailure(request: suspend () -> T): T? = try {
    request()
} catch (_: IOException) {
    null
}

@Composable
fun GuestTierTag(booking: Booking) {
    val text = booking.hostTag ?: return
    Text(
        text,
        style = type(13.sp, BG.colors.ink2, FontWeight.Medium),
        modifier = Modifier.background(BG.colors.sunken, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
fun VerifiedGuest() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        BGVerifiedStamp(size = 18.dp)
        Text("Verified guest", style = type(14.sp, BG.colors.bubbleSent, FontWeight.Medium))
    }
}

@Composable
fun GuestRating(member: MemberSource, bookingId: String, guestName: String) {
    val found by produceState<ReviewList?>(null, member, bookingId) {
        value = hiddenOnFailure { member.guestReviews(bookingId) }
    }
    var open by rememberSaveable(bookingId) { mutableStateOf(false) }
    val reviews = found ?: return
    if (reviews.count == 0) {
        Text("No reviews from hosts yet", style = type(13.sp, BG.colors.ink3))
        return
    }
    Text(
        hostRatingLine(reviews),
        style = type(14.sp).copy(textDecoration = TextDecoration.Underline),
        modifier = Modifier
            .clip(RoundedCornerShape(BGRadius.chip))
            .clickable(role = Role.Button) { open = true }
            .padding(vertical = 8.dp),
    )
    if (open) {
        GuestReviewsSheet(guestName, reviews.reviews) { open = false }
    }
}

@Composable
fun GuestReviewSummary(member: MemberSource, bookingId: String) {
    val found by produceState<ReviewSummary?>(null, member, bookingId) {
        value = hiddenOnFailure { member.guestReviewSummary(bookingId) }
    }
    val summary = found?.takeIf { it.summary.isNotEmpty() } ?: return
    val shape = RoundedCornerShape(BGRadius.card)
    Column(
        Modifier
            .fillMaxWidth()
            .background(BG.colors.sunken, shape)
            .border(1.dp, BG.colors.hairline, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                summary.label,
                style = type(12.sp, BG.colors.ink2, FontWeight.SemiBold),
                modifier = Modifier.weight(1f),
            )
            if (summary.updated.isNotEmpty()) Text(summary.updated, style = type(12.sp, BG.colors.ink3))
        }
        Text(summary.summary, style = type(14.sp, lineHeight = 21.sp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GuestReviewsSheet(guestName: String, reviews: List<Review>, onClose: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheet,
        containerColor = BG.colors.card,
        shape = RoundedCornerShape(topStart = BGRadius.sheet, topEnd = BGRadius.sheet),
        dragHandle = { SheetPill() },
    ) {
        Column(Modifier.navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BGCloseButton({ scope.launch { sheet.hide() }.invokeOnCompletion { onClose() } })
                Text(
                    "What hosts say about $guestName",
                    style = type(16.sp, weight = FontWeight.Medium, lineHeight = 21.sp)
                        .copy(textAlign = TextAlign.Center, letterSpacing = (-0.03).em),
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                Spacer(Modifier.width(44.dp))
            }
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                reviews.forEach { HostReview(it) }
            }
        }
    }
}

@Composable
private fun HostReview(review: Review) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            BGAvatar(review.author, size = BGAvatarSize.Sm)
            Column {
                Text(review.author, style = type(15.sp, weight = FontWeight.SemiBold))
                Text(review.month, style = type(13.sp, BG.colors.ink3))
            }
        }
        Row(
            Modifier.semantics(mergeDescendants = true) {
                contentDescription = "${review.rating} out of $MAXIMUM_STARS stars"
            },
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            repeat(MAXIMUM_STARS) { position ->
                BGIcon(
                    BGGlyph.Star,
                    size = 14.dp,
                    color = if (position < review.rating) BG.colors.ink else BG.colors.ink3.copy(alpha = 0.4f),
                )
            }
        }
        Text(review.comment, style = type(16.sp, lineHeight = 24.sp))
    }
}
