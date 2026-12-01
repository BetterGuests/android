package com.betterguests.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.betterguests.app.R
import com.betterguests.app.data.BookingReviews
import com.betterguests.app.data.CHECKOUT_STAGES
import com.betterguests.app.data.formatClosingDay
import com.betterguests.app.data.CheckoutStep
import com.betterguests.app.data.CheckoutWindow
import com.betterguests.app.data.GuestBundle
import com.betterguests.app.data.GuestCashBack
import com.betterguests.app.data.PhotoDeskState
import com.betterguests.app.data.RefundState
import com.betterguests.app.data.checkoutChecklist
import com.betterguests.app.data.checkoutWindow
import com.betterguests.app.data.skippingPhotosLeaves
import com.betterguests.app.data.formatCents
import com.betterguests.app.data.formatMoment
import com.betterguests.app.data.timeUntil
import com.betterguests.ui.BG
import com.betterguests.ui.BGDivider
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGSkeleton
import com.betterguests.ui.BGTopBar
import com.betterguests.ui.BGVerifiedStamp
import java.time.Instant
import kotlinx.coroutines.delay

private const val CLOCK_TICK_MS = 30_000L
private const val ON_TRACK_ROW = 2
private const val VERIFY_STUB = "Verify your ID on the website."

private fun photoCount(count: Int): String = "$count ${if (count == 1) "photo" else "photos"}"

@Composable
fun CheckoutScreen(model: CheckoutViewModel, onClose: () -> Unit, onNotice: (String) -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    var now by remember { mutableStateOf(Instant.now()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(model, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = Instant.now()
                model.refreshCashBack()
                delay(CLOCK_TICK_MS)
            }
        }
    }
    LaunchedEffect(state.unavailable) { if (state.unavailable) onClose() }
    LaunchedEffect(state.notice) {
        state.notice?.let {
            onNotice(it)
            model.noticeShown()
        }
    }
    OneShotErrorToast(state.problem, model::problemShown)
    val desk by model.photos.state.collectAsStateWithLifecycle()
    val source = rememberPhotoSource(model.photos)
    OneShotErrorToast(desk.problem, model.photos::problemShown)
    BackHandler(onBack = onClose)
    val page = (state.load as? Load.Ready)?.value
    val stage = state.step.stage.takeIf { page != null }

    Box(Modifier.fillMaxSize().background(BG.colors.ground)) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp),
        ) {
            BGTopBar(
                actionLabel = stage?.let { CHECKOUT_STAGES[it] },
                onBack = onClose,
                close = true,
            )
            if (stage != null) Stages(stage)
            when (val load = state.load) {
                Load.Loading -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    BGSkeleton(Modifier.fillMaxWidth().height(40.dp), radius = 12.dp)
                    BGSkeleton(Modifier.fillMaxWidth().height(220.dp), radius = 22.dp)
                }
                Load.Failed -> EmptyState(
                    R.drawable.empty_lantern,
                    "Checkout didn’t load",
                    "Check your connection.",
                    actionLabel = "Try again",
                    onAction = model::load,
                )
                is Load.Ready -> key(state.step) {
                    Step(load.value, state, desk, source, model, now, onClose, onNotice)
                }
            }
        }
        val cashBack = page?.cashBack
        if (state.step == CheckoutStep.Done && cashBack != null && cashBack.finalCents > 0 &&
            cashBack.refund != RefundState.Failed
        ) {
            FlowMoneyRain()
        }
        state.cheer?.takeIf { state.step == CheckoutStep.Photos }?.let {
            Cheer(it, Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun Stages(current: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 12.dp)
            .semantics {
                contentDescription = "Checkout step ${current + 1} of ${CHECKOUT_STAGES.size}, " +
                    CHECKOUT_STAGES[current]
            },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CHECKOUT_STAGES.indices.forEach { index ->
            val color = when {
                index < current -> BG.colors.verified
                index == current -> BG.colors.ink
                else -> BG.colors.sunken
            }
            Box(Modifier.weight(1f).height(4.dp).background(color, CircleShape))
        }
    }
}

@Composable
private fun Eyebrow(text: String) {
    Text(
        text.uppercase(),
        style = type(13.sp, BG.colors.ink3, FontWeight.SemiBold).copy(letterSpacing = 0.06.em),
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun Step(
    page: CheckoutPage,
    state: CheckoutState,
    desk: PhotoDeskState,
    source: PhotoSource,
    model: CheckoutViewModel,
    now: Instant,
    onClose: () -> Unit,
    onNotice: (String) -> Unit,
) {
    val stay = page.stay
    val cashBack = page.cashBack
    val checklist = checkoutChecklist(stay.arrival?.checkoutInstructions.orEmpty())
    val window = checkoutWindow(stay, now)
    val checkedOut = window == CheckoutWindow.Done
    when (state.step) {
        CheckoutStep.Locked -> FlowPage({ FlowDock("Back to your trip", onClose) }) {
            Eyebrow("Checkout")
            FlowTitle("Opens in ${timeUntil(stay.checkOutOpensAt, now)}")
            FlowLede("Unlocks ${formatMoment(stay.checkOutOpensAt, stay.timeZone)}.")
            FlowRows(
                buildList {
                    add("Checkout" to formatMoment(stay.checkOutAt, stay.timeZone))
                    if (cashBack != null && cashBack.maxBackCents > 0) {
                        add("${cashBack.backName} you can earn" to formatCents(cashBack.maxBackCents))
                    }
                },
            )
        }
        CheckoutStep.Items -> FlowPage(
            {
                val done = state.ticked.size
                FlowDock(if (done == checklist.size) "All done" else "Next", model::afterChecklist)
                Text("$done of ${checklist.size} done", style = type(13.sp, BG.colors.ink3))
            },
        ) {
            FlowTitle("Before you go.")
            Checklist(checklist, state.ticked, model::tick)
        }
        CheckoutStep.Offer -> if (cashBack != null) {
            Offer(
                cashBack,
                skipLabel = if (skippingPhotosLeaves(model.entry, window)) {
                    "Not now"
                } else {
                    "Skip to checkout"
                },
                onStart = model::startPhotos,
                onSkip = { model.skipPhotoOffer(onClose) },
                onVerify = { onNotice(VERIFY_STUB) },
            )
        } else {
            Leave(cashBack, state, checklist.size, checkedOut, model)
        }
        CheckoutStep.Coach -> PhotoCoach { model.go(CheckoutStep.Photos) }
        CheckoutStep.Photos -> {
            val queued = state.currentPhoto
            if (queued != null) {
                PhotoStep(
                    queued,
                    state.photoIndex,
                    state.queue.size,
                    desk,
                    source,
                    onUse = model::sendPhoto,
                    onRetake = model.photos::discard,
                    onSkip = model::skipPhoto,
                )
            } else {
                Leave(cashBack, state, checklist.size, checkedOut, model)
            }
        }
        CheckoutStep.Leave -> Leave(cashBack, state, checklist.size, checkedOut, model)
        CheckoutStep.Sent -> if (cashBack != null) Sent(cashBack, now, onClose)
        CheckoutStep.Review -> Review(state.reviews, model)
        CheckoutStep.Done -> Done(
            cashBack,
            reviewed = (state.reviews as? Load.Ready)?.value?.hasMine == true,
            onClose,
        )
    }
}

@Composable
private fun Leave(
    cashBack: GuestCashBack?,
    state: CheckoutState,
    checklistSize: Int,
    checkedOut: Boolean,
    model: CheckoutViewModel,
) {
    FlowPage(
        {
            FlowDock(if (checkedOut) "Next" else "Check out", model::checkOut, state.leaving)
            if (cashBack != null && cashBack.photosToTake > 0 && cashBack.canEarn && !checkedOut) {
                FlowQuiet(
                    if (cashBack.sentPhotos > 0) "Finish the photos first" else "Take the photos first",
                    model::startPhotos,
                )
            }
        },
    ) {
        FlowTitle("Ready to check out?")
        FlowLede("Your host is told you left.")
        FlowRows(
            buildList {
                add("Checklist" to "${state.ticked.size} of $checklistSize")
                if (cashBack != null && cashBack.bundles.isNotEmpty()) {
                    add("Photos sent" to "${cashBack.sentPhotos} of ${cashBack.totalPhotos}")
                    add("${cashBack.backName} on track" to formatCents(cashBack.onTrackCents))
                }
            },
            earnedRow = ON_TRACK_ROW.takeIf { cashBack != null && cashBack.bundles.isNotEmpty() },
        )
    }
}

@Composable
private fun Checklist(items: List<String>, ticked: Set<Int>, onTick: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().restingPanel(flowCardShape).padding(horizontal = 8.dp, vertical = 4.dp)) {
        items.forEachIndexed { index, item ->
            if (index > 0) BGDivider()
            val on = index in ticked
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .toggleable(on, role = Role.Checkbox) { onTick(index) }
                    .padding(horizontal = 10.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val box = RoundedCornerShape(8.dp)
                Box(
                    Modifier
                        .size(26.dp)
                        .background(if (on) BG.colors.verified else BG.colors.card, box)
                        .border(2.dp, if (on) BG.colors.verified else BG.colors.secondaryBorder, box),
                    contentAlignment = Alignment.Center,
                ) {
                    if (on) BGIcon(BGGlyph.Check, size = 18.dp, color = BG.colors.onPrimary, strokeWidth = 2.6f)
                }
                Text(
                    item,
                    style = type(16.sp, if (on) BG.colors.ink3 else BG.colors.ink, lineHeight = 22.sp)
                        .copy(textDecoration = if (on) TextDecoration.LineThrough else null),
                )
            }
        }
    }
}

@Composable
private fun Offer(
    cashBack: GuestCashBack,
    skipLabel: String,
    onStart: () -> Unit,
    onSkip: () -> Unit,
    onVerify: () -> Unit,
) {
    FlowPage(
        {
            if (cashBack.verified) {
                FlowDock("Take photos", onStart)
            } else {
                FlowDock("Verify your ID to earn", onVerify)
            }
            FlowQuiet(skipLabel, onSkip)
        },
    ) {
        Eyebrow("Optional")
        FlowTitle("Get up to ${formatCents(cashBack.maxBackCents)} back?")
        FlowLede(
            "Send ${photoCount(cashBack.photosToTake)}. " +
                "Money goes back to your card after your host checks them.",
        )
        if (cashBack.cleaningFeeCents > 0) {
            FlowLede("Your host keeps the cleaning fee share for any chore without a photo.")
        }
        if (cashBack.capNote.isNotEmpty()) FlowLede(cashBack.capNote)
        BundleList(cashBack.bundles) { bundle ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(bundle.label, style = type(16.sp), modifier = Modifier.weight(1f).alignByBaseline())
                Text(
                    photoCount(bundle.chores.size),
                    style = type(13.sp, BG.colors.ink3),
                    modifier = Modifier.alignByBaseline(),
                )
                BundleAmount(bundle, Modifier.alignByBaseline())
            }
        }
    }
}

@Composable
private fun Sent(cashBack: GuestCashBack, now: Instant, onClose: () -> Unit) {
    val earning = cashBack.finalCents > 0
    FlowPage({ FlowDock("Back to your trip", onClose) }) {
        FlowTitle(if (earning) cashBack.headline else "Cash back photos")
        if (earning) FlowLede(cashBack.deliveryLine)
        val note = cashBack.photosNote(now)
        if (note.isNotEmpty()) FlowLede(note)
        BundleList(cashBack.bundles) { bundle ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(bundle.label, style = type(16.sp), modifier = Modifier.weight(1f).alignByBaseline())
                    BundleAmount(bundle, Modifier.alignByBaseline())
                }
                (listOf(bundle.line) + bundle.rejectedNotes).forEach {
                    Text(it, style = type(13.sp, BG.colors.ink3))
                }
            }
        }
    }
}

@Composable
private fun BundleList(bundles: List<GuestBundle>, row: @Composable (GuestBundle) -> Unit) {
    Column(Modifier.fillMaxWidth().restingPanel(flowCardShape).padding(horizontal = 18.dp, vertical = 4.dp)) {
        bundles.forEachIndexed { index, bundle ->
            if (index > 0) BGDivider()
            Box(Modifier.fillMaxWidth().padding(vertical = 14.dp).semantics(mergeDescendants = true) {}) {
                row(bundle)
            }
        }
    }
}

@Composable
private fun BundleAmount(bundle: GuestBundle, modifier: Modifier) {
    Text(
        formatCents(bundle.amountCents),
        style = type(16.sp, BG.colors.verifiedInk, FontWeight.SemiBold),
        modifier = modifier,
    )
}

@Composable
private fun Review(load: Load<BookingReviews>, model: CheckoutViewModel) {
    val skip = { model.go(CheckoutStep.Done) }
    val reviews = (load as? Load.Ready)?.value
    when {
        load == Load.Failed -> FlowPage(
            {
                FlowDock("Try again", model::loadReviews)
                FlowQuiet("Skip for now", skip)
            },
        ) {
            FlowTitle("Your review didn’t load.")
            FlowLede("Check your connection.")
        }
        reviews == null -> FlowPage({}) { FlowLede("Loading review…") }
        reviews.canReview -> FlowPage({ FlowDock("Review later", skip) }) {
            FlowTitle("How was your stay?")
            FlowLede(
                "Review ${reviews.subjectName} on the website by ${formatClosingDay(reviews.windowClosesAt)}.",
            )
        }
        reviews.windowClosesAt.isNotEmpty() -> FlowPage({ FlowDock("Finish", skip) }) {
            FlowTitle("Reviews are closed.")
            FlowLede("The 14-day review window has passed.")
        }
        else -> FlowPage(
            {
                FlowDock("Try again", model::loadReviews)
                FlowQuiet("Skip for now", skip)
            },
        ) {
            FlowTitle("Your review opens soon.")
            FlowLede("Review from your trip within 14 days.")
        }
    }
}

@Composable
private fun Done(cashBack: GuestCashBack?, reviewed: Boolean, onClose: () -> Unit) {
    FlowPage({ FlowDock("Back to your trip", onClose) }) {
        Box(Modifier.padding(top = 48.dp)) { BGVerifiedStamp(size = 56.dp, color = BG.colors.verified) }
        if (cashBack != null && cashBack.finalCents > 0) {
            FlowTitle(cashBack.headline)
            FlowLede(cashBack.deliveryLine)
        } else {
            FlowTitle("All checked out.")
        }
    }
}
