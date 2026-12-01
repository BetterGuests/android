package com.betterguests.app.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalContext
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
import com.betterguests.app.data.Account
import com.betterguests.app.data.HostListing
import com.betterguests.app.data.ProfileEdit
import com.betterguests.app.data.Review
import com.betterguests.ui.BGVerifiedStamp
import com.betterguests.ui.BG
import com.betterguests.ui.BGAvatar
import com.betterguests.ui.BGAvatarSize
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGDivider
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGRow
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit

private data class Figure(val value: String, val label: String)

@Composable
fun ProfileScreen(
    account: Account,
    model: LoadViewModel<ProfileData>,
    onSave: suspend (ProfileEdit) -> Unit,
    onSignOut: () -> Unit,
    onUnavailable: (String) -> Unit,
    onFindStay: () -> Unit,
    onOpenStay: (String) -> Unit,
    debugControls: @Composable () -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    val load by model.state.collectAsStateWithLifecycle()
    val data = (load as? Load.Ready)?.value
    val scroll = rememberScrollState()

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .statusBarsPadding()
                .padding(top = 12.dp, bottom = tabBarClearance),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            ProfileActions(account, onEdit = { editing = true })
            PassportCard(account, figures(account, data), Modifier.padding(horizontal = 20.dp))
            About(account)
            Stamps(data, onFindStay)
            if (load is Load.Loading) ProfileSectionsSkeleton()
            Reviews(data)
            Listings(data, onOpenStay) { onUnavailable("Listing a place is not in the app yet.") }
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BGRow("Wishlists", sub = "Saving stays isn't in the app yet.", onClick = onFindStay)
                BGButton("Sign out", onSignOut, variant = BGButtonVariant.Ghost, size = BGButtonSize.Md)
                debugControls()
            }
        }
        StatusBarScrim(scroll.value > 0)
    }

    if (editing) {
        EditProfileSheet(account, onSave, onUnavailable, onClose = { editing = false })
    }
}

@Composable
private fun ProfileActions(account: Account, onEdit: () -> Unit) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(BG.colors.sunken)
                .clickable(role = Role.Button) {
                    val send = Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, "https://better-guests.com/users/${account.id}")
                    context.startActivity(Intent.createChooser(send, "Share profile"))
                }
                .semantics { contentDescription = "Share profile" },
            contentAlignment = Alignment.Center,
        ) {
            BGIcon(BGGlyph.Share)
        }
        BGButton("Edit", onEdit, variant = BGButtonVariant.Deny, size = BGButtonSize.Md)
    }
}

private fun figures(account: Account, data: ProfileData?): List<Figure> {
    val trips = data?.trips?.size
    val reviews = data?.reviews?.count
    return listOfNotNull(
        Figure(trips?.toString() ?: "–", if (trips == 1) "Trip" else "Trips"),
        Figure(reviews?.toString() ?: "–", if (reviews == 1) "Review" else "Reviews"),
        tenure(account.createdAt),
    )
}

private fun tenure(createdAt: String): Figure? {
    val joined = runCatching { OffsetDateTime.parse(createdAt) }.getOrNull() ?: return null
    val now = OffsetDateTime.now(joined.offset)
    val years = ChronoUnit.YEARS.between(joined, now)
    if (years >= 1) {
        return Figure("$years", if (years == 1L) "Year on Better Guests" else "Years on Better Guests")
    }
    val months = ChronoUnit.MONTHS.between(joined, now).coerceAtLeast(0)
    return Figure("$months", if (months == 1L) "Month on Better Guests" else "Months on Better Guests")
}

@Composable
private fun PassportCard(account: Account, figures: List<Figure>, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .liftedCard(RoundedCornerShape(28.dp), 12.dp)
            .padding(horizontal = 20.dp, vertical = 20.dp)
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.weight(1.35f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(Modifier.padding(bottom = 8.dp)) {
                AccountAvatar(account, BGAvatarSize.Xl)
                if (account.verified) VerifiedSeal(Modifier.align(Alignment.BottomEnd))
            }
            Text(
                account.firstName.ifBlank { account.name.substringBefore(' ') },
                style = type(28.sp, weight = FontWeight.SemiBold, lineHeight = 32.sp)
                    .copy(letterSpacing = (-0.04).em, textAlign = TextAlign.Center),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            if (account.lives.isNotEmpty()) {
                Text(
                    account.lives,
                    style = type(13.sp, BG.colors.ink2).copy(textAlign = TextAlign.Center),
                )
            }
        }
        Column(Modifier.weight(1f)) {
            figures.forEachIndexed { index, figure ->
                if (index > 0) BGDivider()
                Column(Modifier.padding(vertical = 12.dp).semantics(mergeDescendants = true) {}) {
                    Text(figure.value, style = type(22.sp, weight = FontWeight.SemiBold))
                    Text(figure.label, style = type(12.sp, weight = FontWeight.Medium, lineHeight = 16.sp))
                }
            }
        }
    }
}

@Composable
fun AccountAvatar(account: Account, size: BGAvatarSize) {
    val photo = account.photoUrl
    BGAvatar(
        account.name,
        size = size,
        label = account.name,
        photo = photo?.let { { RemotePhoto(it, Modifier.fillMaxSize()) } },
    )
}

@Composable
private fun VerifiedSeal(modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(36.dp)
            .background(BG.colors.card, CircleShape)
            .semantics { contentDescription = "ID verified" },
        contentAlignment = Alignment.Center,
    ) {
        BGVerifiedStamp(size = 32.dp)
    }
}

@Composable
private fun About(account: Account) {
    if (account.work.isEmpty() && !account.verified && account.bio.isEmpty()) return
    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (account.work.isNotEmpty()) Fact(BGGlyph.Briefcase, "My work: ${account.work}")
        if (account.verified) Fact(BGGlyph.Verified, "Identity verified")
        if (account.bio.isNotEmpty()) Text(account.bio, style = type(16.sp, lineHeight = 24.sp))
        BGDivider()
    }
}

@Composable
private fun Fact(glyph: BGGlyph, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        val tint = if (glyph == BGGlyph.Verified) BG.colors.bubbleSent else BG.colors.ink
        BGIcon(glyph, size = 24.dp, color = tint, strokeWidth = 1.6f)
        Text(text, style = type(16.sp))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = type(20.sp, weight = FontWeight.SemiBold),
        modifier = Modifier.padding(horizontal = 20.dp).semantics { heading() },
    )
}

@Composable
private fun Stamps(data: ProfileData?, onFindStay: () -> Unit) {
    val trips = data?.trips ?: return
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionTitle("My travel stamps")
        if (trips.isEmpty()) {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Finish a trip to earn your first stamp.", style = type(15.sp, BG.colors.ink2))
                BGButton("Find a stay", onFindStay, variant = BGButtonVariant.Secondary, size = BGButtonSize.Md)
            }
        } else {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                trips.forEachIndexed { index, trip -> TravelStamp(trip, index) }
            }
        }
    }
}

@Composable
private fun Reviews(data: ProfileData?) {
    val list = data?.reviews ?: return
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionTitle("Reviews from hosts")
        if (list.reviews.isEmpty()) {
            EmptyState(R.drawable.empty_guests, "No reviews yet", "Every review here comes from a verified stay.")
        } else {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                list.reviews.forEach { ReviewTile(it) }
            }
        }
    }
}

@Composable
private fun ReviewTile(review: Review) {
    Column(
        Modifier.width(280.dp).liftedCard(RoundedCornerShape(22.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            BGAvatar(review.author, size = BGAvatarSize.Sm)
            Column {
                Text(review.author, style = type(15.sp, weight = FontWeight.SemiBold))
                Text(
                    "${"★".repeat(review.rating.coerceIn(0, 5))} · ${review.month}",
                    style = type(13.sp, BG.colors.ink2),
                )
            }
        }
        Text(review.comment, style = type(15.sp, lineHeight = 22.sp), minLines = 2, maxLines = 5, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Listings(data: ProfileData?, onOpenStay: (String) -> Unit, onList: () -> Unit) {
    val owned = data?.listings ?: return
    val listings: List<HostListing> = owned.filter { it.published }
    if (listings.isEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SectionTitle("My listings")
            EmptyState(
                R.drawable.empty_house,
                "No listings yet",
                "Places you list will show up here.",
                actionLabel = "List your place",
                onAction = onList,
            )
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionTitle("My listings")
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            listings.forEach { listing ->
                val cover = data?.covers?.get(listing.id)
                val opens = cover != null
                Column(
                    Modifier
                        .width(200.dp)
                        .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                        .clickable(enabled = opens, role = Role.Button) { onOpenStay(listing.id) },
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    RemotePhoto(cover, Modifier.size(200.dp, 190.dp).clip(RoundedCornerShape(20.dp)))
                    Text(listing.title, style = type(15.sp, weight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listing.city, style = type(13.sp, BG.colors.ink2), maxLines = 1)
                }
            }
        }
    }
}
