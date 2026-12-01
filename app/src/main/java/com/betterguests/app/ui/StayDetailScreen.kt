package com.betterguests.app.ui

import com.betterguests.app.R
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.betterguests.app.data.Review
import com.betterguests.app.data.Stay
import com.betterguests.app.data.formatClock
import com.betterguests.app.data.formatMoney
import com.betterguests.app.data.humanize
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
import com.betterguests.ui.BGRow

private const val VISIBLE_AMENITIES = 10
private const val VISIBLE_REVIEWS = 6
private const val VISIBLE_RULES = 4
private const val ABOUT_LINES = 4
private val galleryHeight = 420.dp
private val sheetOverlap = 32.dp
private val galleryTintMargin = 80.dp

@Composable
fun StayDetailScreen(
    model: StayViewModel,
    onBack: () -> Unit,
    onBook: () -> Unit,
    onUnavailable: (String) -> Unit,
) {
    val load by model.detail.collectAsStateWithLifecycle()

    Box(Modifier.fillMaxSize().background(BG.colors.ground)) {
        when (val state = load) {
            Load.Loading -> StayDetailSkeleton(galleryHeight, sheetOverlap)
            Load.Failed -> EmptyState(
                R.drawable.empty_lantern,
                "Something went wrong",
                "We could not load this stay.",
                Modifier.fillMaxSize(),
                actionLabel = "Try again",
                onAction = model::refresh,
            )
            is Load.Ready -> {
                val detail = state.value
                if (detail == null) {
                    EmptyState(R.drawable.empty_compass, "We could not find that stay.", "It may have been removed.", Modifier.fillMaxSize(), actionLabel = "Go back", onAction = onBack)
                } else {
                    StayContent(detail, onBack, onBook, onUnavailable)
                }
            }
        }
        if ((load as? Load.Ready)?.value == null) {
            RoundAction(BGGlyph.Back, "Back", onBack, Modifier.statusBarsPadding().padding(16.dp))
        }
    }
}

@Composable
private fun StayContent(
    detail: StayDetail,
    onBack: () -> Unit,
    onBook: () -> Unit,
    onUnavailable: (String) -> Unit,
) {
    val stay = detail.stay
    val context = LocalContext.current

    val scroll = rememberScrollState()
    val galleryEdge = with(LocalDensity.current) { (galleryHeight - galleryTintMargin).toPx() }
    val pastGallery by remember(galleryEdge) { derivedStateOf { scroll.value > galleryEdge } }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            Column(Modifier.verticalScroll(scroll)) {
                Box {
                    Gallery(stay)
                    Row(
                        Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RoundAction(BGGlyph.Back, "Back", onBack)
                        Box(Modifier.weight(1f))
                        RoundAction(BGGlyph.Share, "Share", {
                            val send = Intent(Intent.ACTION_SEND)
                                .setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, "${stay.title} · ${stay.location}")
                            context.startActivity(Intent.createChooser(send, "Share"))
                        })
                        RoundAction(BGGlyph.Bookmark, "Save", { onUnavailable("Saving needs sign in, which isn't in the app yet.") })
                    }
                }
                val sheet = RoundedCornerShape(topStart = BGRadius.sheet, topEnd = BGRadius.sheet)
                Column(
                    Modifier
                        .offset(y = -sheetOverlap)
                        .fillMaxWidth()
                        .background(BG.colors.ground, sheet)
                        .padding(start = 16.dp, end = 16.dp, top = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    Overview(stay)
                    Highlights(stay)
                    BGDivider()
                    HostSummary(stay)
                    BGDivider()
                    if (stay.cashBack?.isEmpty() != true) {
                        MoneyBack(stay)
                    }
                    HouseRules(stay)
                    BGDivider()
                    About(stay)
                    BGDivider()
                    Bedrooms(stay)
                    BGDivider()
                    Amenities(stay)
                    BGDivider()
                    Reviews(stay, detail.reviews)
                    BGDivider()
                    Section("Where you’ll be") {
                        Text(stay.location, style = type(15.sp))
                        Muted("The exact address shows on your trip once your booking is confirmed.")
                    }
                    BGDivider()
                    MeetHost(stay, onUnavailable)
                    BGDivider()
                    ThingsToKnow(stay)
                }
            }
            StatusBarScrim(pastGallery)
        }
        ReserveBar(stay, onBook)
    }
}

@Composable
private fun RoundAction(glyph: BGGlyph, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(Color(0x991F1B16))
            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        BGIcon(glyph, color = Color.White)
    }
}

@Composable
private fun Gallery(stay: Stay) {
    val pages = stay.photos.size.coerceAtLeast(1)
    val pager = rememberPagerState { pages }
    Box(Modifier.fillMaxWidth().height(galleryHeight)) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { index ->
            val photo = stay.photos.getOrNull(index)
            RemotePhoto(photo?.url, Modifier.fillMaxSize(), "${stay.title} photo ${index + 1}")
        }
        if (stay.photos.isNotEmpty()) {
            Text(
                "${pager.currentPage + 1} / $pages",
                style = type(13.sp, Color.White, FontWeight.Medium),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = sheetOverlap + 16.dp)
                    .background(Color(0xB31F1B16), CircleShape)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun Overview(stay: Stay) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stay.title,
            style = type(30.sp, weight = FontWeight.Medium, lineHeight = 32.sp)
                .copy(textAlign = TextAlign.Center, letterSpacing = (-0.04).em),
            modifier = Modifier.semantics { heading() },
        )
        Muted("Entire ${stay.type} in ${stay.location}")
        Muted("${stay.guests} guests · ${stay.bedrooms} bedrooms · ${stay.baths} baths")
        if (stay.hasRating) {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                BGDivider()
                Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                    Stat(oneDecimal(stay), "★★★★★", Modifier.weight(1f))
                    stay.badge?.let {
                        StatRule()
                        Text(
                            it,
                            style = type(18.sp).copy(fontFamily = BG.fonts.serif, textAlign = TextAlign.Center),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    StatRule()
                    Stat("${stay.reviewCount}", if (stay.reviewCount == 1) "Review" else "Reviews", Modifier.weight(1f))
                }
                BGDivider()
            }
        }
    }
}

private fun oneDecimal(stay: Stay): String = "%.1f".format(java.util.Locale.US, minOf(5.0, stay.rating ?: 0.0))

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = type(16.sp, weight = FontWeight.SemiBold))
        Text(label, style = type(12.sp, weight = FontWeight.Medium))
    }
}

@Composable
private fun StatRule() {
    Box(Modifier.width(1.dp).fillMaxHeight().background(BG.colors.hairline))
}

@Composable
private fun Highlights(stay: Stay) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        stay.topPercent?.let {
            Highlight(BGGlyph.Trophy, "Top $it% of stays", "Ranked by guest ratings on Better Guests.")
        }
        Highlight(BGGlyph.Verified, "Verified host", "Identity checked by Better Guests.", BG.colors.bubbleSent)
        listOf("Free parking", "Fast wifi", "Washer").filter { it in stay.amenities }.forEach {
            Highlight(BGGlyph.Check, it, "Listed by your host.")
        }
    }
}

@Composable
private fun Highlight(glyph: BGGlyph, title: String, detail: String, tint: Color = BG.colors.ink) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        BGIcon(glyph, size = 26.dp, color = tint)
        Column {
            Text(title, style = type(15.sp, weight = FontWeight.SemiBold))
            Muted(detail)
        }
    }
}

@Composable
private fun HostSummary(stay: Stay) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        HostAvatar(stay, BGAvatarSize.Md)
        Column {
            Text("Hosted by ${stay.hostName}", style = type(15.sp, weight = FontWeight.SemiBold))
            Muted("Hosting since ${stay.hostSince}")
        }
    }
}

@Composable
private fun HostAvatar(stay: Stay, size: BGAvatarSize) {
    BGAvatar(
        stay.hostName,
        size = size,
        photo = stay.hostAvatarUrl?.let { url -> { RemotePhoto(url, Modifier.fillMaxSize()) } },
    )
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(BGRadius.card)
    Column(
        Modifier.fillMaxWidth().background(BG.colors.card, shape).border(1.dp, BG.colors.hairline, shape).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
private fun MoneyBack(stay: Stay) {
    val offered = stay.cashBack?.sumOf { it.amount } ?: 0.0
    Panel {
        if (stay.cleaningFee > 0) {
            Heading("Get your ${formatMoney(stay.cleaningFee)} cleaning fee back")
            Muted("It is part of your price. Take a photo of each chore, and its share goes back to your card. Your host keeps the share for a chore with no photo or a photo they reject.")
        } else {
            Heading(if (offered > 0) "Earn up to ${formatMoney(offered)} back" else "Earn money back")
            Muted("Optional tasks during your stay. Take a photo of each task, and money goes back to your card for every finished bundle. Never more than 25% of what you pay.")
        }
        stay.cashBack?.forEach { group ->
            BGRow(
                group.label,
                sub = group.chores.joinToString(", ", transform = ::humanize),
                value = "+${formatMoney(group.amount)}",
            )
        }
    }
}

@Composable
private fun HouseRules(stay: Stay) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val petsAllowed = stay.amenities.any { it.contains("pet", ignoreCase = true) } || "Pets allowed" in stay.rules
    val hostRules = if (stay.rulesSet || stay.rules.isNotEmpty()) stay.rules else listOf("Quiet hours 10 PM to 7 AM")
    val rules = listOf(
        BGGlyph.CheckIn to "Check-in after ${formatClock(stay.checkInTime)}",
        BGGlyph.CheckOut to "Checkout before ${formatClock(stay.checkOutTime)}",
        BGGlyph.Moon to "Minimum stay: ${stay.minimumNights} ${if (stay.minimumNights == 1) "night" else "nights"}",
        BGGlyph.Guests to "${stay.guests} guests maximum",
        BGGlyph.Pets to if (petsAllowed) "Pets allowed" else "No pets",
    ) + hostRules.filter { it != "Pets allowed" }.map { BGGlyph.Check to it }

    Panel {
        Heading("House rules")
        rules.take(if (expanded) rules.size else VISIBLE_RULES).forEach { (glyph, text) -> Fact(glyph, text) }
        More(expanded, "Show more") { expanded = !expanded }
    }
}

@Composable
private fun About(stay: Stay) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Section("About this place") {
        (if (expanded) stay.about else stay.about.take(1)).forEach {
            Text(
                it,
                style = type(15.sp, lineHeight = 22.sp),
                maxLines = if (expanded) Int.MAX_VALUE else ABOUT_LINES,
                overflow = TextOverflow.Ellipsis,
            )
        }
        More(expanded, "Show more") { expanded = !expanded }
    }
}

@Composable
private fun Bedrooms(stay: Stay) {
    Section("Where you’ll sleep") {
        Muted(stay.bedsLabel)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(stay.bedrooms) { index ->
                val shape = RoundedCornerShape(BGRadius.input)
                Column(
                    Modifier.width(200.dp).border(1.dp, BG.colors.hairline, shape).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    BGIcon(BGGlyph.Bed, size = 26.dp)
                    Text("Bedroom ${index + 1}", style = type(15.sp, weight = FontWeight.Medium))
                }
            }
        }
    }
}

@Composable
private fun Amenities(stay: Stay) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Section("What this place offers") {
        (if (expanded) stay.amenities else stay.amenities.take(VISIBLE_AMENITIES)).forEach { Fact(BGGlyph.Check, it) }
        if (stay.amenities.size > VISIBLE_AMENITIES) {
            More(expanded, "Show all ${stay.amenities.size} amenities") { expanded = !expanded }
        }
    }
}

@Composable
private fun Reviews(stay: Stay, reviews: List<Review>) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Section(if (stay.hasRating) "★ ${oneDecimal(stay)} · ${stay.reviewCount} ${if (stay.reviewCount == 1) "review" else "reviews"}" else "Reviews") {
        if (reviews.isEmpty()) {
            Muted(
                if (stay.hasRating) "Reviews didn’t load. Go back and open this stay again."
                else "No reviews yet. They show up here after a guest’s stay.",
            )
        }
        (if (expanded) reviews else reviews.take(VISIBLE_REVIEWS)).forEach { review ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    BGAvatar(review.author, size = BGAvatarSize.Sm)
                    Column {
                        Text(review.author, style = type(15.sp, weight = FontWeight.SemiBold))
                        Muted("${"★".repeat(review.rating.coerceIn(0, 5))} · ${review.month}")
                    }
                }
                Text(review.comment, style = type(15.sp, lineHeight = 22.sp))
            }
        }
        if (reviews.size > VISIBLE_REVIEWS) {
            More(expanded, "Show all ${reviews.size} reviews") { expanded = !expanded }
        }
    }
}

@Composable
private fun MeetHost(stay: Stay, onUnavailable: (String) -> Unit) {
    Section("Meet your host") {
        Panel {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                HostAvatar(stay, BGAvatarSize.Lg)
                Heading(stay.hostName)
                Text("Verified host", style = type(13.sp, BG.colors.verifiedInk, FontWeight.Medium))
            }
            Fact(BGGlyph.Calendar, "Hosting since ${stay.hostSince}")
            Fact(BGGlyph.IdScan, "Identity checked by Better Guests")
            BGButton(
                "Message host",
                { onUnavailable("Messaging needs sign in, which isn't in the app yet.") },
                size = BGButtonSize.Md,
                fullWidth = true,
            )
            Muted("Keep messages and payments on Better Guests.")
        }
    }
}

@Composable
private fun ThingsToKnow(stay: Stay) {
    Section("Things to know") {
        Text("Safety and access", style = type(15.sp, weight = FontWeight.SemiBold))
        Fact(BGGlyph.IdScan, "ID required for guests")
        listOf("Carbon monoxide detector", "Fire extinguisher", "First aid kit").filter { it in stay.amenities }.forEach {
            Fact(BGGlyph.Check, it)
        }
        if (stay.cashBack?.isEmpty() != true) {
            Text("Money back", style = type(15.sp, weight = FontWeight.SemiBold))
            Fact(BGGlyph.Coin, "Send photos within 24 hours of checkout")
        }
        Box(Modifier.height(8.dp))
    }
}

@Composable
private fun ReserveBar(stay: Stay, onBook: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(BG.colors.ground)) {
        BGDivider()
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                stay.nightly?.let { Text("${formatMoney(it)} night", style = type(16.sp, weight = FontWeight.SemiBold)) }
                if (stay.cleaningFee > 0) Muted("+ ${formatMoney(stay.cleaningFee)} cleaning")
            }
            BGButton(
                "Request to book",
                onBook,
                variant = BGButtonVariant.Accent,
                size = BGButtonSize.Md,
            )
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Heading(title)
        content()
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text,
        style = type(22.sp, weight = FontWeight.Medium).copy(letterSpacing = (-0.02).em),
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun Muted(text: String) {
    Text(text, style = type(14.sp, BG.colors.ink2, lineHeight = 20.sp))
}

@Composable
private fun Fact(glyph: BGGlyph, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        BGIcon(glyph)
        Text(text, style = type(15.sp))
    }
}

@Composable
private fun More(expanded: Boolean, label: String, onToggle: () -> Unit) {
    BGButton(
        if (expanded) "Show less" else label,
        onToggle,
        variant = BGButtonVariant.Secondary,
        size = BGButtonSize.Md,
        fullWidth = true,
    )
}
