package com.betterguests.app.ui

import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.betterguests.app.data.PendingReview
import com.betterguests.app.data.Realtime
import com.betterguests.app.data.TRIP_FRAMES
import kotlinx.coroutines.flow.filter
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.R
import com.betterguests.app.data.Booking
import com.betterguests.app.data.BookingStatus
import com.betterguests.app.data.formatRange
import com.betterguests.app.data.groupTrips
import com.betterguests.ui.BG
import com.betterguests.ui.BGCloseButton
import com.betterguests.ui.BGDivider
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGSegment
import com.betterguests.ui.BGSegmented
import com.betterguests.ui.BGSegmentedMode
import java.time.LocalDate
import kotlinx.coroutines.launch

private val cardShape = RoundedCornerShape(BGRadius.chip)

@Composable
fun Modifier.liftedCard(shape: RoundedCornerShape, elevation: Dp = 6.dp): Modifier =
    shadow(elevation, shape, ambientColor = Color(0x331F1B16), spotColor = Color(0x331F1B16))
        .background(BG.colors.card, shape)

@Composable
fun TripsScreen(
    model: LoadViewModel<TripList>,
    realtime: Realtime,
    onOpenTrip: (String) -> Unit,
    onFindStay: () -> Unit,
    onReview: (String) -> Unit,
) {
    val load by model.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(model, realtime, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            model.reload()
            realtime.frames().filter { it.type in TRIP_FRAMES }.collect { model.reload() }
        }
    }
    var tab by rememberSaveable { mutableStateOf("upcoming") }
    var detent by rememberSaveable { mutableStateOf(TripSheetDetent.Half) }
    val spots = remember(load, tab) { tripSpots((load as? Load.Ready)?.value, tab) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val statusBar = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
        val frame = TripSheetFrame(maxHeight, statusBar)
        val resting = if (detent == TripSheetDetent.Full) TripSheetDetent.Half else detent
        TripMap(
            spots,
            TripViewport(maxWidth, maxHeight, statusBar, frame.visibleHeight(resting)),
            onOpenTrip,
        )
        TripSheet(
            detent,
            { detent = it },
            frame,
            above = { MapCredit() },
            header = { TripsHeader(tab) { tab = it } },
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = tabBarClearance),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                (load as? Load.Ready)?.value?.pendingReviews?.let { ReviewNudges(it, onReview) }
                TripsContent(load, tab, model::refresh, onOpenTrip, onFindStay)
            }
        }
    }
}

private fun tripSpots(trips: TripList?, tab: String): List<TripSpot> {
    if (trips == null) return emptyList()
    val groups = groupTrips(trips.bookings, LocalDate.now().toString())
    val shown = if (tab == "upcoming") groups.now + groups.upcoming else groups.past
    return shown.mapNotNull { booking ->
        trips.points[booking.listingId]?.let { TripSpot(booking, it, trips.covers[booking.listingId]) }
    }
}

@Composable
private fun MapCredit() {
    Text(
        "\u00a9 OpenStreetMap  \u00a9 OpenMapTiles  OpenFreeMap",
        style = type(10.sp, BG.colors.ink2),
        modifier = Modifier
            .padding(start = 12.dp)
            .background(BG.colors.card, RoundedCornerShape(BGRadius.pill))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun TripsHeader(tab: String, onTab: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Trips",
            style = type(32.sp, weight = FontWeight.Medium).copy(letterSpacing = (-0.05).em),
            modifier = Modifier.semantics { heading() },
        )
        BGSegmented(
            listOf(BGSegment("upcoming", "Upcoming"), BGSegment("past", "Past")),
            tab,
            onTab,
            label = "Trips",
            modifier = Modifier.width(212.dp),
            mode = BGSegmentedMode.Radio,
        )
    }
}

@Composable
private fun TripsContent(
    load: Load<TripList>,
    tab: String,
    onRetry: () -> Unit,
    onOpenTrip: (String) -> Unit,
    onFindStay: () -> Unit,
) {
    when (val state = load) {
        Load.Loading -> TripListSkeleton()
        Load.Failed -> EmptyState(
            R.drawable.empty_lantern,
            "Trips didn’t load",
            "Check your connection.",
            actionLabel = "Try again",
            onAction = onRetry,
        )
        is Load.Ready -> {
            val groups = groupTrips(state.value.bookings, LocalDate.now().toString())
            val covers = state.value.covers
            if (tab == "upcoming") {
                if (groups.now.isEmpty() && groups.upcoming.isEmpty()) {
                    EmptyState(
                        R.drawable.empty_suitcase,
                        "No upcoming trips",
                        actionLabel = "Find a stay",
                        onAction = onFindStay,
                    )
                } else {
                    TripSection("Staying now", groups.now, covers, onOpenTrip)
                    TripSection(null, groups.upcoming, covers, onOpenTrip)
                }
            } else if (groups.past.isEmpty()) {
                EmptyState(R.drawable.empty_suitcase, "No past trips")
            } else {
                TripSection(null, groups.past, covers, onOpenTrip)
            }
            if (groups.cancelled.isNotEmpty()) CancelledTrips(groups.cancelled, covers, onOpenTrip)
        }
    }
}

@Composable
private fun TripSection(title: String?, trips: List<Booking>, covers: Map<String, String>, onOpen: (String) -> Unit) {
    if (trips.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (title != null) Text(title, style = type(14.sp, BG.colors.ink2, FontWeight.Medium))
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            trips.forEach { trip -> TripRowCard(trip, covers[trip.listingId]) { onOpen(trip.id) } }
        }
    }
}

@Composable
private fun CancelledTrips(trips: List<Booking>, covers: Map<String, String>, onOpen: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column {
        BGDivider()
        Row(
            Modifier
                .padding(top = 20.dp)
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clip(cardShape)
                .background(BG.colors.sunken)
                .clickable(role = Role.Button) { open = true }
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BGIcon(BGGlyph.Calendar, size = 22.dp)
            Text(
                "Canceled reservations",
                style = type(15.sp, weight = FontWeight.Medium),
                modifier = Modifier.weight(1f),
            )
            BGIcon(BGGlyph.ChevronRight, size = 18.dp, color = BG.colors.ink3)
        }
    }
    if (open) {
        CancelledSheet(
            trips,
            covers,
            onOpen = {
                open = false
                onOpen(it)
            },
            onClose = { open = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CancelledSheet(
    trips: List<Booking>,
    covers: Map<String, String>,
    onOpen: (String) -> Unit,
    onClose: () -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheet,
        containerColor = BG.colors.ground,
        shape = RoundedCornerShape(topStart = BGRadius.sheet, topEnd = BGRadius.sheet),
        dragHandle = { SheetPill() },
    ) {
        Column(
            Modifier
                .fillMaxHeight(0.96f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                BGCloseButton({ scope.launch { sheet.hide() }.invokeOnCompletion { onClose() } })
            }
            Text(
                "Canceled reservations",
                style = type(28.sp, weight = FontWeight.Medium).copy(letterSpacing = (-0.04).em),
                modifier = Modifier.semantics { heading() },
            )
            TripSection(null, trips, covers, onOpen)
        }
    }
}

@Composable
private fun TripRowCard(trip: Booking, cover: String?, onClick: () -> Unit) {
    val isOff = trip.status == BookingStatus.Cancelled
    val faded = if (isOff) BG.colors.ink3 else BG.colors.ink
    Row(
        Modifier
            .fillMaxWidth()
            .liftedCard(cardShape)
            .clip(cardShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RemotePhoto(cover, Modifier.size(88.dp).alpha(if (isOff) 0.55f else 1f).clip(RoundedCornerShape(8.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(trip.listingTitle, style = type(16.sp, faded, FontWeight.SemiBold))
            Text(
                formatRange(trip.startsOn, trip.endsOn),
                style = type(14.sp, faded)
                    .copy(textDecoration = if (isOff) TextDecoration.LineThrough else null),
            )
            Text(trip.listingPlace, style = type(14.sp, if (isOff) BG.colors.ink3 else BG.colors.ink2))
            Row(
                Modifier
                    .padding(top = 5.dp)
                    .background(if (isOff) BG.colors.sunken else BG.colors.sand, RoundedCornerShape(BGRadius.pill))
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isOff) Box(Modifier.size(8.dp).background(BG.colors.error, CircleShape))
                Text(
                    trip.status.tripLabel,
                    style = type(12.sp, if (isOff) BG.colors.ink2 else BG.colors.sandInk, FontWeight.Medium),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ReviewNudges(pending: List<PendingReview>, onReview: (String) -> Unit) {
    if (pending.isEmpty()) return
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        pending.forEach { item ->
            Column(
                Modifier
                    .widthIn(min = 220.dp, max = 280.dp)
                    .clip(RoundedCornerShape(BGRadius.input))
                    .background(BG.colors.sand)
                    .clickable(role = Role.Button) { onReview(item.bookingId) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(item.title, style = type(15.sp, BG.colors.sandInk, FontWeight.SemiBold))
                item.detail?.let { Text(it, style = type(13.sp, BG.colors.sandInk)) }
            }
        }
    }
}
