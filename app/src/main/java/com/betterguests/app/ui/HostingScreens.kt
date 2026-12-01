package com.betterguests.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.R
import com.betterguests.app.data.Booking
import com.betterguests.app.data.BookingStatus
import com.betterguests.app.data.HostListing
import com.betterguests.app.data.HostOverview
import com.betterguests.app.data.formatRange
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGSegment
import com.betterguests.ui.BGSegmented
import com.betterguests.ui.BGTopBar
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val STRIP_LENGTH = 14
private const val OVERVIEW = "overview"
private const val PAYOUTS = "payouts"

private val gutter = 16.dp
private val railShape = RoundedCornerShape(22.dp)
private val railPressShape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
private val monthHeading = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
private val weekdayName = DateTimeFormatter.ofPattern("EEE", Locale.US)
private val spokenDate = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US)

@Composable
fun HostingScreen(
    model: LoadViewModel<Hosting>,
    onOpenReservation: (String) -> Unit,
    onOpenListings: () -> Unit,
    onOpenStay: (String) -> Unit,
    onUnavailable: (String) -> Unit,
    onOpenRequests: () -> Unit,
) {
    val load by model.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(OVERVIEW) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            BGSegmented(
                listOf(BGSegment(OVERVIEW, "Overview"), BGSegment(PAYOUTS, "Payouts")),
                tab,
                { tab = it },
                label = "Hosting",
            )
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 12.dp, bottom = tabBarClearance),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            when (val state = load) {
                Load.Loading -> HostingSkeleton(gutter)
                Load.Failed -> EmptyState(
                    R.drawable.empty_lantern,
                    "Hosting did not load",
                    "Check your connection and try again.",
                    actionLabel = "Try again",
                    onAction = model::refresh,
                )
                is Load.Ready -> if (tab == PAYOUTS) {
                    EmptyState(
                        R.drawable.empty_suitcase,
                        "Payouts are not in the app yet",
                        "See your earnings and set up payouts on the website.",
                    )
                } else {
                    val hosting = state.value
                    Rail(hosting, onOpenStay, onOpenListings, onUnavailable)
                    Requests(hosting.overview.requests, onOpenReservation, onOpenRequests)
                    if (hosting.overview.stays.isEmpty()) {
                        EmptyState(
                            R.drawable.empty_guests,
                            "Nothing booked yet",
                            "Publish a listing and bookings will show up here.",
                        )
                    } else {
                        Week(hosting.overview, onOpenReservation)
                    }
                }
            }
        }
    }
}

@Composable
private fun Rail(
    hosting: Hosting,
    onOpenStay: (String) -> Unit,
    onOpenListings: () -> Unit,
    onUnavailable: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = gutter),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            hosting.overview.listings.forEach { listing ->
                RailTile(
                    listing.title,
                    {
                        if (listing.published && listing.id in hosting.covers) {
                            onOpenStay(listing.id)
                        } else {
                            onOpenListings()
                        }
                    },
                ) {
                    val cover = hosting.covers[listing.id]
                    Box(contentAlignment = Alignment.Center) {
                        RemotePhoto(cover, Modifier.size(76.dp).clip(railShape))
                        if (cover == null) BGIcon(BGGlyph.House, size = 26.dp, color = BG.colors.ink3)
                    }
                }
            }
            RailTile("New listing", { onUnavailable("Creating a listing is not in the app yet.") }) {
                Box(
                    Modifier.size(76.dp).background(BG.colors.sunken, railShape),
                    contentAlignment = Alignment.Center,
                ) {
                    BGIcon(BGGlyph.Plus, size = 24.dp)
                }
            }
        }
        BGButton(
            "Manage listings",
            onOpenListings,
            Modifier.padding(horizontal = 12.dp),
            variant = BGButtonVariant.Link,
            size = BGButtonSize.Sm,
        )
    }
}

@Composable
private fun RailTile(name: String, onClick: () -> Unit, face: @Composable () -> Unit) {
    Column(
        Modifier.width(80.dp).clip(railPressShape).clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        face()
        Text(
            name,
            style = type(12.sp).copy(textAlign = TextAlign.Center),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SectionHeading(text: String, modifier: Modifier = Modifier) {
    Text(text, style = type(19.sp, weight = FontWeight.Medium), modifier = modifier.semantics { heading() })
}

@Composable
private fun Requests(requests: List<Booking>, onOpen: (String) -> Unit, onAnswer: () -> Unit) {
    if (requests.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = gutter, end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionHeading("Booking requests", Modifier.weight(1f))
            BGButton(
                "See all",
                onAnswer,
                Modifier.semantics { contentDescription = "See all booking requests" },
                variant = BGButtonVariant.Link,
                size = BGButtonSize.Sm,
            )
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = gutter, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            requests.forEach { StayCard(it, Modifier.width(244.dp)) { onOpen(it.id) } }
        }
    }
}

@Composable
private fun StayCard(booking: Booking, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .liftedCard(shape)
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        OneLine(booking.guestName, 16, FontWeight.SemiBold)
        OneLine(formatRange(booking.startsOn, booking.endsOn), 14)
        OneLine(booking.listingTitle, 13, color = BG.colors.ink2)
        if (booking.status == BookingStatus.Pending) OneLine("Waiting for payment", 13, color = BG.colors.ink2)
    }
}

@Composable
private fun OneLine(text: String, size: Int, weight: FontWeight = FontWeight.Normal, color: Color = BG.colors.ink) {
    Text(text, style = type(size.sp, color, weight), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Week(overview: HostOverview, onOpen: (String) -> Unit) {
    val today = LocalDate.now()
    var pickedIso by rememberSaveable { mutableStateOf(today.toString()) }
    val picked = LocalDate.parse(pickedIso)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionHeading(monthHeading.format(picked), Modifier.padding(horizontal = gutter))
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = gutter),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            repeat(STRIP_LENGTH) { offset ->
                val day = today.plusDays(offset.toLong())
                DayChip(day, day == picked, overview.isBusy(day)) { pickedIso = day.toString() }
            }
        }
        val day = overview.on(picked)
        Column(Modifier.padding(horizontal = gutter), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            listOf("Arriving" to day.arriving, "Leaving" to day.leaving, "Staying" to day.staying)
                .filter { it.second.isNotEmpty() }
                .forEach { (title, stays) ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(title, style = type(13.sp, BG.colors.ink2, FontWeight.Medium))
                        stays.forEach { StayCard(it, Modifier.fillMaxWidth()) { onOpen(it.id) } }
                    }
                }
            if (day.isEmpty) {
                Text("No guests on this day.", style = type(14.sp, BG.colors.ink2))
            }
        }
    }
}

@Composable
private fun DayChip(day: LocalDate, picked: Boolean, busy: Boolean, onClick: () -> Unit) {
    val colors = BG.colors
    val shape = RoundedCornerShape(BGRadius.input)
    val ink = if (picked) colors.onPrimary else colors.ink
    Column(
        Modifier
            .size(48.dp, 72.dp)
            .clip(shape)
            .background(if (picked) colors.primary else colors.sunken)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = spokenDate.format(day) + if (busy) ", has check-ins or checkouts" else ""
                selected = picked
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Text(weekdayName.format(day), style = type(12.sp, ink))
        Text("${day.dayOfMonth}", style = type(17.sp, ink, FontWeight.SemiBold))
        Box(
            Modifier
                .size(5.dp)
                .background(
                    when {
                        !busy -> Color.Transparent
                        picked -> colors.onPrimary
                        else -> colors.accent
                    },
                    CircleShape,
                ),
        )
    }
}

@Composable
fun HostListingsScreen(
    model: LoadViewModel<Hosting>,
    onBack: () -> Unit,
    onOpenStay: (String) -> Unit,
    onUnavailable: (String) -> Unit,
) {
    val load by model.state.collectAsStateWithLifecycle()
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(top = 8.dp, bottom = tabBarClearance),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        BGTopBar(Modifier.padding(horizontal = gutter), title = "Listings", heading = true, onBack = onBack)
        when (val state = load) {
            Load.Loading -> HostListingsSkeleton(gutter)
            Load.Failed -> EmptyState(
                R.drawable.empty_lantern,
                "Listings did not load",
                "Check your connection and try again.",
                actionLabel = "Try again",
                onAction = model::refresh,
            )
            is Load.Ready -> {
                val hosting = state.value
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = gutter),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    hosting.overview.listings.forEach { listing ->
                        ListingCard(listing, hosting.covers[listing.id]) {
                            when {
                                !listing.published -> onUnavailable("Finishing a draft listing is not in the app yet.")
                                listing.id !in hosting.covers -> onUnavailable("This listing can't be opened in the app yet.")
                                else -> onOpenStay(listing.id)
                            }
                        }
                    }
                    CreateCard { onUnavailable("Creating a listing is not in the app yet.") }
                }
                Text(
                    "Editing, calendars and importing listings are on the website for now.",
                    style = type(13.sp, BG.colors.ink2),
                    modifier = Modifier.padding(horizontal = gutter),
                )
            }
        }
    }
}

@Composable
private fun ListingCard(listing: HostListing, cover: String?, onClick: () -> Unit) {
    val photo = RoundedCornerShape(BGRadius.photo)
    Column(
        Modifier
            .width(220.dp)
            .clip(RoundedCornerShape(topStart = BGRadius.photo, topEnd = BGRadius.photo))
            .clickable(role = Role.Button, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            RemotePhoto(cover, Modifier.fillMaxWidth().aspectRatio(20f / 19f).clip(photo))
            if (cover == null) BGIcon(BGGlyph.House, size = 36.dp, color = BG.colors.ink3)
        }
        OneLine(listing.title, 14, FontWeight.Medium)
        OneLine(
            listOf(if (listing.published) "Published" else "Draft", listing.city)
                .filter(String::isNotEmpty)
                .joinToString(" · "),
            13,
            color = BG.colors.ink2,
        )
    }
}

@Composable
private fun CreateCard(onClick: () -> Unit) {
    val shape = RoundedCornerShape(BGRadius.photo)
    Column(
        Modifier
            .size(220.dp, 209.dp)
            .clip(shape)
            .background(BG.colors.sunken)
            .clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) {
        BGIcon(BGGlyph.Plus, size = 30.dp)
        Text("Create listing", style = type(14.sp, weight = FontWeight.Medium))
    }
}
