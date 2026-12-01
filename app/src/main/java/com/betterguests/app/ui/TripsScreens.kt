package com.betterguests.app.ui

import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.R
import com.betterguests.app.data.Arrival
import com.betterguests.app.data.Booking
import com.betterguests.app.data.BookingStatus
import com.betterguests.app.data.StepState
import com.betterguests.app.data.TripAction
import com.betterguests.app.data.TripCardModel
import com.betterguests.app.data.TripStep
import com.betterguests.app.data.formatCents
import com.betterguests.app.data.formatDay
import com.betterguests.app.data.formatRange
import com.betterguests.app.data.groupTrips
import com.betterguests.app.data.tripCard
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGCloseButton
import com.betterguests.ui.BGDivider
import com.betterguests.ui.BGErrorToast
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGSegment
import com.betterguests.ui.BGSegmented
import com.betterguests.ui.BGSegmentedMode
import com.betterguests.ui.BGTopBar
import com.betterguests.ui.rememberBGErrorToast
import java.net.URLEncoder
import java.time.LocalDate
import kotlinx.coroutines.launch

private val cardShape = RoundedCornerShape(22.dp)

@Composable
fun Modifier.liftedCard(shape: RoundedCornerShape, elevation: Dp = 6.dp): Modifier =
    shadow(elevation, shape, ambientColor = Color(0x331F1B16), spotColor = Color(0x331F1B16))
        .background(BG.colors.card, shape)

@Composable
fun TripsScreen(model: LoadViewModel<TripList>, onOpenTrip: (String) -> Unit, onFindStay: () -> Unit) {
    val load by model.state.collectAsStateWithLifecycle()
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
            "Trips didn't load",
            "Check your connection and try again.",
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
                        "When you book a stay, your dates, door code and host live here.",
                        actionLabel = "Find a stay",
                        onAction = onFindStay,
                    )
                } else {
                    TripSection("Staying now", groups.now, covers, onOpenTrip)
                    TripSection(null, groups.upcoming, covers, onOpenTrip)
                }
            } else if (groups.past.isEmpty()) {
                EmptyState(R.drawable.empty_suitcase, "No past trips", "Stays you have finished will be listed here.")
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
        RemotePhoto(cover, Modifier.size(88.dp).alpha(if (isOff) 0.55f else 1f).clip(RoundedCornerShape(14.dp)))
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
fun TripDetailScreen(
    model: LoadViewModel<TripDetail?>,
    onBack: () -> Unit,
    onOpenStay: (String) -> Unit,
    onMessage: (String) -> Unit,
    onUnavailable: (String) -> Unit,
) {
    val load by model.state.collectAsStateWithLifecycle()
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = tabBarClearance),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BGTopBar(title = "Your trip", heading = true, onBack = onBack)
        when (val state = load) {
            Load.Loading -> TripDetailSkeleton()
            Load.Failed -> EmptyState(
                R.drawable.empty_lantern,
                "This trip didn't load",
                "Check your connection and try again.",
                actionLabel = "Try again",
                onAction = model::refresh,
            )
            is Load.Ready -> {
                val detail = state.value
                when {
                    detail == null -> EmptyState(R.drawable.empty_compass, "Trip not found", "It may have been removed.")
                    detail.booking.isHost -> EmptyState(
                        R.drawable.empty_compass,
                        "This is a hosting booking",
                        "Open it from the Hosting tab.",
                    )
                    else -> {
                        TripListing(detail) { onOpenStay(detail.booking.listingId) }
                        TripCard(
                            detail,
                            tripCard(detail.booking, detail.stay),
                            onRebook = { if (detail.listing != null) onOpenStay(detail.booking.listingId) else onBack() },
                            onMessage = { onMessage(detail.booking.id) },
                            onUnavailable = onUnavailable,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TripListing(detail: TripDetail, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(BGRadius.card)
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
        RemotePhoto(detail.listing?.cardPhotos?.firstOrNull(), Modifier.size(96.dp).clip(RoundedCornerShape(14.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(detail.booking.listingTitle, style = type(17.sp, weight = FontWeight.SemiBold))
            Text(detail.booking.listingPlace, style = type(14.sp, BG.colors.ink2))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (shown) "View listing" else "This listing is no longer shown",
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
    onRebook: () -> Unit,
    onMessage: () -> Unit,
    onUnavailable: (String) -> Unit,
) {
    val booking = detail.booking
    val shape = RoundedCornerShape(BGRadius.actionCard)
    val address = detail.stay?.address
    val arrival = detail.stay?.arrival?.takeIf {
        booking.status.key == "confirmed" && detail.stay.phase != "checked_out"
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
            TripAction.Rebook -> if (booking.status.key == "completed") "Book again" else "Try other dates"
            TripAction.None -> null
        }
        if (actionLabel != null) {
            val stub = when (model.action) {
                TripAction.Pay -> "Payments aren't in the app yet."
                TripAction.CheckIn -> "Check-in isn't in the app yet."
                TripAction.Checkout -> "Checkout and chore photos aren't in the app yet."
                else -> null
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BGButton(
                    actionLabel,
                    { if (stub == null) onRebook() else onUnavailable(stub) },
                    variant = BGButtonVariant.Accent,
                    size = BGButtonSize.Md,
                    fullWidth = true,
                )
                if (stub != null) StubNote(stub)
            }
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
            MoneyLine(booking.stayLine, formatCents(booking.stayCents))
            if (booking.cleaningFeeCents > 0) {
                MoneyLine("Cleaning fee, back with chore photos", formatCents(booking.cleaningFeeCents))
            }
            MoneyLine(model.totalLabel, formatCents(booking.totalCents), total = true)
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Hairline()
            Spacer(Modifier.height(14.dp))
            BGButton("Message ${booking.hostName}", onMessage, variant = BGButtonVariant.Secondary, size = BGButtonSize.Md, fullWidth = true)
            if (model.canWithdraw) {
                val stub = "Cancelling isn't in the app yet."
                BGButton("Cancel request", { onUnavailable(stub) }, variant = BGButtonVariant.Danger, size = BGButtonSize.Md, fullWidth = true)
                StubNote(stub)
            }
        }
    }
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
                    .padding(horizontal = 16.dp, vertical = 14.dp),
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
