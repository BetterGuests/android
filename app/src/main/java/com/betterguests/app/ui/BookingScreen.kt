package com.betterguests.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.data.BookedRange
import com.betterguests.app.data.DateSelection
import com.betterguests.app.data.GuestCounts
import com.betterguests.app.data.Stay
import com.betterguests.app.data.cancellationNote
import com.betterguests.app.data.cancellationTerms
import com.betterguests.app.data.formatMoney
import com.betterguests.ui.BG
import com.betterguests.ui.BGBanner
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGCloseButton
import com.betterguests.ui.BGDivider
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGSkeleton
import com.betterguests.ui.BGTopBar
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.launch

private const val PARTY_LIMIT = 16

data class BookingPage(val stay: Stay, val booked: List<BookedRange>?)

private enum class BookingEditor { Dates, Guests }

private val Stay.petsAllowed: Boolean
    get() = rules.any { it.contains("pets allowed", ignoreCase = true) }

@Composable
fun BookingScreen(
    model: LoadViewModel<BookingPage?>,
    initialDates: DateSelection,
    initialParty: GuestCounts,
    signedIn: Boolean,
    onClose: () -> Unit,
    onUnavailable: (String) -> Unit,
) {
    val load by model.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().background(BG.colors.ground).statusBarsPadding().navigationBarsPadding()) {
        BGTopBar(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
            title = "Confirm and pay",
            onBack = onClose,
            close = true,
        )
        when (val state = load) {
            Load.Loading -> BGSkeleton(Modifier.fillMaxWidth().padding(16.dp).height(420.dp), radius = 22.dp)
            Load.Failed -> StateScreen(
                "Booking didn't load",
                "Check your connection and try again.",
                actionLabel = "Try again",
                onAction = model::refresh,
            )
            is Load.Ready -> {
                val page = state.value
                if (page == null) {
                    StateScreen("Stay not found", "It may have been removed.")
                } else {
                    BookingForm(page, initialDates, initialParty, signedIn, onUnavailable)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookingForm(
    page: BookingPage,
    initialDates: DateSelection,
    initialParty: GuestCounts,
    signedIn: Boolean,
    onUnavailable: (String) -> Unit,
) {
    val stay = page.stay
    val booked = page.booked.orEmpty()
    val minimumNights = stay.minimumNights.coerceAtLeast(1)
    val maximumGuests = if (stay.guests > 0) stay.guests else PARTY_LIMIT
    var startIso by rememberSaveable { mutableStateOf(initialDates.start?.toString()) }
    var endIso by rememberSaveable { mutableStateOf(initialDates.end?.toString()) }
    val dates = DateSelection(startIso?.let(LocalDate::parse), endIso?.let(LocalDate::parse))
    val choose = { next: DateSelection ->
        startIso = next.start?.toString()
        endIso = next.end?.toString()
    }
    var party by remember { mutableStateOf(initialParty.copy(adults = initialParty.adults.coerceAtLeast(1))) }
    var editor by remember { mutableStateOf<BookingEditor?>(null) }
    val start = dates.start
    val end = dates.end
    val bookable = start != null && end != null && stay.nightly != null &&
        dates.nights >= minimumNights && start >= LocalDate.now() &&
        booked.none { it.overlaps(start, end) } && party.seated <= maximumGuests

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Card {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                RemotePhoto(stay.cardPhotos.firstOrNull(), Modifier.size(88.dp).clip(RoundedCornerShape(16.dp)))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(stay.title, style = type(16.sp, weight = FontWeight.SemiBold))
                    Text(stay.location, style = type(13.sp, BG.colors.ink2))
                    if (stay.hasRating) {
                        Text(
                            "★ ${String.format(Locale.US, "%.2f", stay.rating)} (${stay.reviewCount})",
                            style = type(13.sp, BG.colors.ink2),
                        )
                    }
                }
            }
            BGDivider()
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Cancellation", style = type(15.sp, weight = FontWeight.SemiBold))
                if (start != null) {
                    val note = cancellationNote(start)
                    Text(
                        buildAnnotatedString {
                            append(note.lead + " ")
                            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(note.strong) }
                            append(".")
                        },
                        style = type(14.sp),
                    )
                }
                Text(cancellationTerms(stay.cleaningFee > 0), style = type(13.sp, BG.colors.ink2, lineHeight = 19.sp))
            }
            BGDivider()
            Changeable("Dates", if (end == null) "Add dates" else dates.summary, "Change dates") {
                editor = BookingEditor.Dates
            }
            if (page.booked == null) {
                Text("We could not check which dates are taken.", style = type(13.sp, BG.colors.error))
            }
            BGDivider()
            Changeable("Guests", party.summary, "Change guests") { editor = BookingEditor.Guests }
        }
        Card {
            Heading("Price details")
            val nightly = stay.nightly
            if (nightly != null && dates.nights > 0) {
                val nightsTotal = nightly * dates.nights
                val nightsWord = if (dates.nights == 1) "night" else "nights"
                PriceLine("${dates.nights} $nightsWord × ${formatMoney(nightly)}", formatMoney(nightsTotal))
                if (stay.cleaningFee > 0) PriceLine("Cleaning fee", formatMoney(stay.cleaningFee))
                BGDivider()
                PriceLine("Total USD", formatMoney(nightsTotal + stay.cleaningFee), FontWeight.SemiBold)
                if (stay.cleaningFee > 0) {
                    Text(
                        "Send a photo of each chore from checkout day, within 24 hours of checkout, to get the " +
                            "cleaning fee back. It counts unless your host rejects it. Your host keeps the share for " +
                            "a chore with no photo or a rejected one.",
                        style = type(13.sp, BG.colors.ink2, lineHeight = 19.sp),
                    )
                }
            } else {
                Text(
                    if (minimumNights > 1) {
                        "Pick at least $minimumNights nights to see your total."
                    } else {
                        "Pick your dates to see your total."
                    },
                    style = type(14.sp, BG.colors.ink2),
                )
            }
        }
        Card {
            Heading("Payment method")
            BGBanner(message = "Card payments are not in the app yet. Nothing is charged or held here.")
            Text(
                "We hold the total when you book. You are charged only if your host approves. If they do not, " +
                    "the hold is released.",
                style = type(13.sp, BG.colors.ink2, lineHeight = 19.sp),
            )
            BGButton(
                "Confirm and pay",
                {
                    onUnavailable(
                        if (signedIn) {
                            "Booking and payment are not connected yet. No request was sent."
                        } else {
                            "Sign in is needed to book. No request was sent."
                        },
                    )
                },
                enabled = bookable,
                fullWidth = true,
            )
        }
    }

    editor?.let { open ->
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val scope = rememberCoroutineScope()
        val close: () -> Unit = {
            scope.launch { sheet.hide() }.invokeOnCompletion { editor = null }
        }
        ModalBottomSheet(
            onDismissRequest = { editor = null },
            sheetState = sheet,
            containerColor = BG.colors.ground,
            shape = RoundedCornerShape(topStart = BGRadius.sheet, topEnd = BGRadius.sheet),
            dragHandle = null,
            sheetGesturesEnabled = false,
        ) {
            when (open) {
                BookingEditor.Dates -> Column(
                    Modifier.fillMaxHeight(0.92f).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    SheetHeading(
                        when {
                            dates.nights > 0 -> "${dates.nights} ${if (dates.nights == 1) "night" else "nights"}"
                            start == null -> "Select dates"
                            else -> "Select checkout"
                        },
                        close,
                    )
                    Text(
                        if (start == null) "Add your travel dates for exact pricing" else dates.summary,
                        style = type(14.sp, BG.colors.ink2),
                    )
                    RangeCalendar(dates, choose, Modifier.weight(1f), booked, minimumNights)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        BGButton("Clear dates", { choose(DateSelection()) }, variant = BGButtonVariant.Ghost, size = BGButtonSize.Md)
                        BGButton("Save dates", close, size = BGButtonSize.Md, enabled = end != null)
                    }
                }
                BookingEditor.Guests -> Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    SheetHeading("Guests", close)
                    GuestSteppers(party, { party = it }, maximumGuests, 1, stay.petsAllowed)
                    Text(
                        "This place has a maximum of $maximumGuests guests, not including infants." +
                            if (stay.petsAllowed) "" else " Pets aren't allowed.",
                        style = type(13.sp, BG.colors.ink2),
                    )
                }
            }
        }
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().liftedCard(RoundedCornerShape(22.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

@Composable
private fun Heading(text: String) {
    Text(text, style = type(16.sp, weight = FontWeight.SemiBold), modifier = Modifier.semantics { heading() })
}

@Composable
private fun SheetHeading(title: String, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            style = type(24.sp, weight = FontWeight.Medium),
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        BGCloseButton(onClose)
    }
}

@Composable
private fun Changeable(title: String, value: String, label: String, onChange: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = type(15.sp, weight = FontWeight.SemiBold))
            Text(value, style = type(14.sp))
        }
        BGButton(
            "Change",
            onChange,
            Modifier.semantics { contentDescription = label },
            variant = BGButtonVariant.Secondary,
            size = BGButtonSize.Sm,
        )
    }
}

@Composable
fun PriceLine(title: String, value: String, weight: FontWeight = FontWeight.Normal) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = type(14.sp, weight = weight), modifier = Modifier.weight(1f))
        Text(value, style = type(14.sp, weight = weight))
    }
}
