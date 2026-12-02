package com.betterguests.app.ui

import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.R
import com.betterguests.app.data.AmenityHighlight
import com.betterguests.app.data.BookedRange
import com.betterguests.app.data.DateSelection
import com.betterguests.app.data.MoneyBackOffer
import com.betterguests.app.data.ReviewHighlight
import com.betterguests.app.data.Stay
import com.betterguests.app.data.amenityHighlights
import com.betterguests.app.data.bedroomPhotoIndex
import com.betterguests.app.data.defaultStayDates
import com.betterguests.app.data.estimatedPrice
import com.betterguests.app.data.formatCents
import com.betterguests.app.data.formatClock
import com.betterguests.app.data.formatMoney
import com.betterguests.app.data.isRareFind
import com.betterguests.app.data.moneyBackOffer
import com.betterguests.app.data.nightsCount
import com.betterguests.app.data.noReviews
import com.betterguests.app.data.reviewHighlights
import com.betterguests.app.data.safetyFacts
import com.betterguests.ui.BG
import com.betterguests.ui.BGAvatar
import com.betterguests.ui.BGAvatarSize
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGDivider
import com.betterguests.ui.BGErrorToast
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGSkeleton
import com.betterguests.ui.BGVerifiedStamp
import com.betterguests.ui.rememberBGErrorToast
import com.coet.map.COETMap
import com.coet.map.COETMapCamera
import com.coet.map.COETMapMarker
import java.time.LocalDate
import kotlinx.coroutines.launch

private const val VISIBLE_AMENITIES = 10
private const val VISIBLE_RULES = 4
private const val ABOUT_LINES = 4
private const val CENTS_PER_DOLLAR = 100
private const val GALLERY_RATIO = 4f / 3f
internal const val LISTING_LINK = "https://better-guests.com/stays/"
private val sheetOverlap = 32.dp
private val galleryTintMargin = 80.dp
private val mapHeight = 360.dp

@Composable
fun StayDetailScreen(
    model: ListingViewModel,
    quotes: QuoteViewModel,
    searchDates: DateSelection,
    onBack: () -> Unit,
    onBook: (DateSelection) -> Unit,
    onOpenMap: () -> Unit,
    onOpenPage: (String) -> Unit,
    onUnavailable: (String) -> Unit,
    saved: Boolean,
    onSave: (Stay) -> Unit,
    onMessageHost: (() -> Unit)?,
    openingChat: Boolean,
) {
    val load by model.stay.collectAsStateWithLifecycle()

    Box(Modifier.fillMaxSize().background(BG.colors.ground)) {
        when (val state = load) {
            Load.Loading -> StayDetailSkeleton(GALLERY_RATIO, sheetOverlap)
            Load.Failed -> EmptyState(
                R.drawable.empty_lantern,
                "This stay didn't load",
                modifier = Modifier.fillMaxSize(),
                actionLabel = "Try again",
                onAction = model::refresh,
            )
            is Load.Ready -> {
                val stay = state.value
                if (stay == null) {
                    EmptyState(R.drawable.empty_compass, "Stay not found", modifier = Modifier.fillMaxSize(), actionLabel = "Go back", onAction = onBack)
                } else {
                    val extras by model.extras.collectAsStateWithLifecycle()
                    StayContent(
                        stay,
                        extras,
                        quotes,
                        searchDates,
                        onBack,
                        onBook,
                        onOpenMap,
                        onOpenPage,
                        onUnavailable,
                        saved,
                        onSave,
                        onMessageHost,
                        openingChat,
                    )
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
    stay: Stay,
    extras: ListingExtras,
    quotes: QuoteViewModel,
    searchDates: DateSelection,
    onBack: () -> Unit,
    onBook: (DateSelection) -> Unit,
    onOpenMap: () -> Unit,
    onOpenPage: (String) -> Unit,
    onUnavailable: (String) -> Unit,
    saved: Boolean,
    onSave: (Stay) -> Unit,
    onMessageHost: (() -> Unit)?,
    openingChat: Boolean,
) {
    val context = LocalContext.current
    val booked = extras.booked.orEmpty()

    var startIso by rememberSaveable { mutableStateOf(searchDates.start?.toString()) }
    var endIso by rememberSaveable { mutableStateOf(searchDates.end?.toString()) }
    var suggested by rememberSaveable { mutableStateOf(false) }
    val dates = DateSelection(startIso?.let(LocalDate::parse), endIso?.let(LocalDate::parse))
    val choose = { next: DateSelection ->
        startIso = next.start?.toString()
        endIso = next.end?.toString()
    }
    LaunchedEffect(extras.bookedSettled) {
        if (extras.bookedSettled && !suggested) {
            suggested = true
            choose(defaultStayDates(dates, LocalDate.now(), booked, stay.minimumNights))
        }
    }

    var tourOpen by rememberSaveable { mutableStateOf(false) }
    var viewerIndex by rememberSaveable { mutableStateOf<Int?>(null) }

    val scroll = rememberScrollState()
    var galleryHeight by remember { mutableIntStateOf(0) }
    val galleryEdge = galleryHeight - with(LocalDensity.current) { galleryTintMargin.toPx() }
    val pastGallery by remember(galleryEdge) { derivedStateOf { scroll.value > galleryEdge } }
    val reviewsAnchor = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val rareFind = extras.booked != null && isRareFind(booked, LocalDate.now())
    val dated by quotes.quote.collectAsStateWithLifecycle()
    val quoted = (dated?.takeIf { it.dates == dates }?.load as? Load.Ready)?.value
    val offer = moneyBack(stay, quoted?.stayCents ?: estimatedStayCents(stay, dates.nights))

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            Column(Modifier.verticalScroll(scroll)) {
                Box {
                    Gallery(stay, Modifier.onSizeChanged { galleryHeight = it.height }) { tourOpen = true }
                    Row(
                        Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RoundAction(BGGlyph.Back, "Back", onBack)
                        Box(Modifier.weight(1f))
                        RoundAction(BGGlyph.Share, "Share", {
                            val send = Intent(Intent.ACTION_SEND)
                                .setType("text/plain")
                                .putExtra(Intent.EXTRA_SUBJECT, stay.title)
                                .putExtra(Intent.EXTRA_TEXT, LISTING_LINK + stay.id)
                            context.startActivity(Intent.createChooser(send, "Share"))
                        })
                        RoundAction(BGGlyph.Bookmark, "Save", { onSave(stay) }, filled = saved)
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
                    Overview(stay) { scope.launch { reviewsAnchor.bringIntoView() } }
                    if (rareFind) RareFind()
                    Highlights(stay, reviewHighlights((extras.reviews as? Load.Ready)?.value ?: noReviews))
                    BGDivider()
                    HostSummary(stay)
                    BGDivider()
                    if (stay.cashBack?.isEmpty() != true) {
                        MoneyBackCard(stay.cashBack, offer, stay.cleaningFee)
                    }
                    HouseRules(stay)
                    BGDivider()
                    About(stay)
                    BGDivider()
                    Bedrooms(stay) { photo -> if (photo == null) tourOpen = true else viewerIndex = photo }
                    BGDivider()
                    Amenities(stay)
                    BGDivider()
                    ReviewsSection(stay, extras.reviews, extras.summary, Modifier.bringIntoViewRequester(reviewsAnchor))
                    BGDivider()
                    ListingSection("Where you’ll be") {
                        Text(stay.location, style = type(15.sp))
                        StayMapPreview(stay, onOpenMap)
                        ListingNote("Exact address shows after booking.")
                    }
                    BGDivider()
                    MeetHost(stay, onMessageHost, openingChat)
                    BGDivider()
                    ThingsToKnow(stay, offer) { onOpenPage("task-policy") }
                }
            }
            StatusBarScrim(pastGallery)
        }
        ReserveBar(stay, dates, choose, booked, quotes, onBook)
    }

    if (tourOpen) PhotoTourSheet(stay.title, stay.photos, { viewerIndex = it }, { tourOpen = false })
    viewerIndex?.let { PhotoViewer(stay.title, stay.photos, it) { viewerIndex = null } }
}

private fun estimatedStayCents(stay: Stay, nights: Int): Long =
    Math.round((stay.nightly ?: 0.0) * CENTS_PER_DOLLAR) * nights

private fun moneyBack(stay: Stay, stayCents: Long): MoneyBackOffer = moneyBackOffer(
    offeredCents = stay.cashBack?.sumOf { Math.round(it.amount * CENTS_PER_DOLLAR) } ?: previewOfferedCents,
    stayCents = stayCents,
    cleaningFeeCents = Math.round(stay.cleaningFee * CENTS_PER_DOLLAR),
)

@Composable
private fun RareFind() {
    val shape = RoundedCornerShape(BGRadius.card)
    Row(
        Modifier.fillMaxWidth().raisedPanel(shape).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(R.drawable.rare_find), contentDescription = null, modifier = Modifier.size(34.dp))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append("Rare find! ") }
                append("Most nights in the next two months are booked")
            },
            style = type(15.sp),
        )
    }
}

@Composable
private fun StayMapPreview(stay: Stay, onExpand: () -> Unit) {
    val (latitude, longitude) = stay.point ?: return
    Box(Modifier.fillMaxWidth().height(mapHeight).clip(RoundedCornerShape(BGRadius.card))) {
        COETMap(
            camera = COETMapCamera(latitude, longitude, STAY_ZOOM, pitch = STAY_PITCH),
            palette = mapPalette(),
            modifier = Modifier.fillMaxSize(),
            markers = listOf(COETMapMarker(stay.id, latitude, longitude, centered = true)),
            textureMode = true,
        ) {
            HousePin(stay.title)
        }
        Box(
            Modifier
                .fillMaxSize()
                .clickable(onClickLabel = "Expand map", role = Role.Button, onClick = onExpand),
        )
        MapPill("Expand map", onExpand, Modifier.padding(16.dp))
    }
}

@Composable
private fun RoundAction(
    glyph: BGGlyph,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
) {
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (filled) BG.colors.accent else Color(0x991F1B16))
            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                if (filled) stateDescription = "Saved"
            },
        contentAlignment = Alignment.Center,
    ) {
        BGIcon(glyph, color = Color.White)
    }
}

@Composable
private fun Gallery(stay: Stay, modifier: Modifier, onOpen: () -> Unit) {
    val pages = stay.photos.size.coerceAtLeast(1)
    val pager = rememberPagerState { pages }
    Box(modifier.fillMaxWidth().aspectRatio(GALLERY_RATIO)) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { index ->
            val photo = stay.photos.getOrNull(index)
            RemotePhoto(
                photo?.url,
                Modifier.fillMaxSize().clickable(enabled = photo != null, role = Role.Button, onClick = onOpen),
                "${stay.title} photo ${index + 1}",
            )
        }
        if (stay.photos.isNotEmpty()) {
            Text(
                "${pager.currentPage + 1} / $pages",
                style = type(13.sp, Color.White, FontWeight.Medium),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = sheetOverlap + 32.dp)
                    .background(Color(0xB31F1B16), CircleShape)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun Overview(stay: Stay, onReviews: () -> Unit) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stay.title,
            style = type(30.sp, weight = FontWeight.Medium, lineHeight = 31.5.sp)
                .copy(textAlign = TextAlign.Center, letterSpacing = (-0.06).em),
            modifier = Modifier.semantics { heading() },
        )
        ListingNote("Entire ${stay.type} in ${stay.location}")
        ListingNote("${stay.guests} guests · ${stay.bedrooms} bedrooms · ${stay.baths} baths")
        if (stay.hasRating) {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                BGDivider()
                Row(
                    Modifier.height(IntrinsicSize.Min).clickable(onClickLabel = "Show reviews", onClick = onReviews),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Stat(ratingScore(stay), "★★★★★", Modifier.weight(1f))
                    stay.badge?.let {
                        VerticalRule()
                        Laurels(height = 40.dp, gap = 2.dp, modifier = Modifier.weight(1.6f)) {
                            Text(
                                it,
                                style = type(18.sp, lineHeight = 20.sp)
                                    .copy(fontFamily = BG.fonts.serif, textAlign = TextAlign.Center),
                                modifier = Modifier.width(72.dp),
                            )
                        }
                    }
                    VerticalRule()
                    Stat("${stay.reviewCount}", if (stay.reviewCount == 1) "Review" else "Reviews", Modifier.weight(1f))
                }
                BGDivider()
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = type(16.sp, weight = FontWeight.SemiBold))
        Text(label, style = type(12.sp, weight = FontWeight.Medium))
    }
}

@Composable
private fun Highlights(stay: Stay, praised: List<ReviewHighlight>) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        stay.topPercent?.let {
            Highlight("Top $it% of stays") {
                BGIcon(BGGlyph.Trophy, size = 26.dp)
            }
        }
        praised.forEach { praise ->
            Highlight(praise.title) { PraiseIcon(praise) }
        }
        Highlight("Verified host") {
            BGVerifiedStamp(size = 26.dp)
        }
        amenityHighlights(stay.amenities).forEach { highlight ->
            Highlight(highlight.label) {
                Image(painterResource(highlightArt(highlight)), contentDescription = null, modifier = Modifier.size(44.dp))
            }
        }
    }
}

@Composable
private fun PraiseIcon(praise: ReviewHighlight) {
    when (praise) {
        ReviewHighlight.Hosting -> BGIcon(BGGlyph.Chat, size = 26.dp)
        ReviewHighlight.Clean -> BGIcon(BGGlyph.Sun, size = 26.dp)
        ReviewHighlight.Arrival -> PathIcon(ListingPaths.KEY, size = 26.dp)
        ReviewHighlight.Area -> BGIcon(BGGlyph.Pin, size = 26.dp)
    }
}

@DrawableRes
private fun highlightArt(highlight: AmenityHighlight): Int = when (highlight) {
    AmenityHighlight.Parking -> R.drawable.filter_parking
    AmenityHighlight.Pets -> R.drawable.filter_pets
    AmenityHighlight.Wifi -> R.drawable.filter_wifi
    AmenityHighlight.Pool -> R.drawable.filter_pool
}

@Composable
private fun Highlight(title: String, icon: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(44.dp), contentAlignment = Alignment.Center) { icon() }
        Text(title, style = type(15.sp, weight = FontWeight.SemiBold))
    }
}

@Composable
private fun HostSummary(stay: Stay) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        HostAvatar(stay, BGAvatarSize.Md)
        Column {
            Text("Hosted by ${stay.hostName}", style = type(15.sp, weight = FontWeight.SemiBold))
            ListingNote("Hosting since ${stay.hostSince}")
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
private fun HouseRules(stay: Stay) {
    var showsAll by rememberSaveable { mutableStateOf(false) }
    val petsAllowed = stay.amenities.any { it.contains("pet", ignoreCase = true) } || "Pets allowed" in stay.rules
    val hostRules = if (stay.rulesSet || stay.rules.isNotEmpty()) stay.rules else listOf("Quiet hours: 10:00 PM to 8:00 AM")
    val rules = listOf(
        BGGlyph.CheckIn to "Check-in after ${formatClock(stay.checkInTime)}",
        BGGlyph.CheckOut to "Checkout before ${formatClock(stay.checkOutTime)}",
        BGGlyph.Moon to "Minimum stay: ${stay.minimumNights} ${if (stay.minimumNights == 1) "night" else "nights"}",
        BGGlyph.Guests to "${stay.guests} guests maximum",
        BGGlyph.Pets to if (petsAllowed) "Pets allowed" else "No pets",
    ).map { (glyph, text) -> HouseRule(glyph, text) } +
        hostRules.filter { it != "Pets allowed" }.map {
            HouseRule(if (it.startsWith("Quiet hours")) null else BGGlyph.Check, it)
        }

    ListingPanel {
        ListingHeading("House rules")
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            rules.take(VISIBLE_RULES).forEach { RuleLine(it) }
        }
        ShowMore("Show more") { showsAll = true }
    }
    if (showsAll) {
        ListingSheet("House rules", { showsAll = false }) { rules.forEach { RuleLine(it) } }
    }
}

private data class HouseRule(val glyph: BGGlyph?, val text: String)

@Composable
private fun RuleLine(rule: HouseRule) {
    ListingFact(rule.text) {
        if (rule.glyph == null) PathIcon(ListingPaths.QUIET) else BGIcon(rule.glyph)
    }
}

@Composable
private fun About(stay: Stay) {
    var showsAll by rememberSaveable { mutableStateOf(false) }
    ListingSection("About this place") {
        stay.about.firstOrNull()?.let {
            Text(it, style = type(15.sp, lineHeight = 22.sp), maxLines = ABOUT_LINES, overflow = TextOverflow.Ellipsis)
        }
        ShowMore("Show more") { showsAll = true }
    }
    if (showsAll) {
        ListingSheet("About this place", { showsAll = false }) {
            stay.about.forEach { Text(it, style = type(15.sp, lineHeight = 23.sp)) }
        }
    }
}

@Composable
private fun Bedrooms(stay: Stay, onOpen: (Int?) -> Unit) {
    ListingSection("Where you’ll sleep") {
        ListingNote(stay.bedsLabel)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(stay.bedrooms) { index ->
                val shape = RoundedCornerShape(BGRadius.input)
                val photo = bedroomPhotoIndex(stay.photos.map { it.alt }, index + 1)
                Column(
                    Modifier
                        .width(200.dp)
                        .clip(shape)
                        .border(1.dp, BG.colors.hairline, shape)
                        .clickable(onClickLabel = "View photos", role = Role.Button) { onOpen(photo) }
                        .padding(20.dp),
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
    var showsAll by rememberSaveable { mutableStateOf(false) }
    ListingSection("What this place offers") {
        stay.amenities.take(VISIBLE_AMENITIES).forEach { AmenityLine(it) }
        if (stay.amenities.isNotEmpty()) {
            val noun = if (stay.amenities.size == 1) "amenity" else "amenities"
            ShowMore("Show all ${stay.amenities.size} $noun") { showsAll = true }
        }
    }
    if (showsAll) {
        ListingSheet("What this place offers", { showsAll = false }) { stay.amenities.forEach { AmenityLine(it) } }
    }
}

@Composable
private fun AmenityLine(amenity: String) {
    ListingFact(amenity) { AmenityIcon(amenity) }
}

@Composable
private fun MeetHost(stay: Stay, onMessage: (() -> Unit)?, opening: Boolean) {
    ListingSection("Meet your host") {
        Column(
            Modifier.fillMaxWidth().raisedPanel(RoundedCornerShape(BGRadius.card)).padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HostAvatar(stay, BGAvatarSize.Lg)
            ListingHeading(stay.hostName)
            VerifiedHostPill()
        }
        Text("Host details", style = type(15.sp, weight = FontWeight.SemiBold), modifier = Modifier.padding(top = 10.dp))
        ListingFact(BGGlyph.Calendar, "Hosting since ${stay.hostSince}")
        ListingFact(BGGlyph.IdScan, "Identity checked by Better Guests")
        if (onMessage != null) {
            BGButton(
                "Message host",
                onMessage,
                size = BGButtonSize.Md,
                enabled = !opening,
                fullWidth = true,
            )
            ListingNote("Keep payments on Better Guests.")
        }
    }
}

@Composable
private fun VerifiedHostPill() {
    Row(
        Modifier
            .height(30.dp)
            .background(BG.colors.bubbleSent.copy(alpha = 0.12f), CircleShape)
            .padding(start = 9.dp, end = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BGVerifiedStamp(size = 16.dp)
        Text("Verified host", style = type(13.sp, BG.colors.bubbleSent, FontWeight.Medium))
    }
}

@Composable
private fun ThingsToKnow(stay: Stay, offer: MoneyBackOffer, onTaskPolicy: () -> Unit) {
    ListingSection("Things to know") {
        Text("Safety and access", style = type(15.sp, weight = FontWeight.SemiBold))
        ListingFact(BGGlyph.IdScan, "ID required for guests")
        safetyFacts(stay.amenities).forEach { ListingFact(BGGlyph.Check, it) }
        if (stay.cashBack?.isEmpty() != true) {
            val limit = if (stay.cleaningFee > 0) formatMoney(stay.cleaningFee) else formatCents(offer.limitCents)
            val paidFee = stay.cleaningFee > 0
            Text("Money back", style = type(15.sp, weight = FontWeight.SemiBold))
            ListingFact(BGGlyph.Coin, if (paidFee) "Get your $limit cleaning fee back" else "Get up to $limit back")
            ListingFact(BGGlyph.Check, if (paidFee) "Your host keeps the share for a missed chore" else "Optional, no penalty")
            ListingFact(BGGlyph.Calendar, "Send photos within 24 hours of checkout")
            BGButton(
                "Task policy",
                onTaskPolicy,
                variant = BGButtonVariant.Link,
                size = BGButtonSize.Md,
                trailingIcon = { BGIcon(BGGlyph.ChevronRight, size = 16.dp) },
            )
        }
        Box(Modifier.height(8.dp))
    }
}

@Composable
private fun ReserveBar(
    stay: Stay,
    dates: DateSelection,
    onDates: (DateSelection) -> Unit,
    booked: List<BookedRange>,
    quotes: QuoteViewModel,
    onBook: (DateSelection) -> Unit,
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val toast = rememberBGErrorToast()
    val dated by quotes.quote.collectAsStateWithLifecycle()
    LaunchedEffect(dates) { quotes.choose(dates) }
    val load = dated?.takeIf { it.dates == dates }?.load
    val quote = (load as? Load.Ready)?.value
    val nights = dates.nights
    val minimumNights = (quote?.minimumNights ?: stay.minimumNights).coerceAtLeast(1)
    val total = quote?.totalCents ?: stay.nightly?.takeIf { load == Load.Failed }?.let {
        estimatedPrice(
            Math.round(it * CENTS_PER_DOLLAR),
            nights,
            Math.round(stay.cleaningFee * CENTS_PER_DOLLAR),
        ).totalCents
    }

    Column(Modifier.fillMaxWidth().background(BG.colors.ground)) {
        BGDivider()
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    Modifier.weight(1f).clickable(onClickLabel = "Change dates", role = Role.Button) { choosing = true },
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (nights > 0) {
                        if (total != null) {
                            Text(formatCents(total), style = type(16.sp, weight = FontWeight.SemiBold))
                        } else {
                            BGSkeleton(
                                Modifier
                                    .size(width = 96.dp, height = 20.dp)
                                    .semantics { contentDescription = "Getting your price" },
                            )
                        }
                        ListingNote("for ${nightsCount(nights)} · ${dates.summary}")
                    } else {
                        stay.nightly?.let {
                            val cleaning = if (stay.cleaningFee > 0) " + ${formatMoney(stay.cleaningFee)} cleaning" else ""
                            Text("${formatMoney(it)} night$cleaning", style = type(16.sp, weight = FontWeight.SemiBold))
                        }
                        ListingNote(dates.summary.ifEmpty { "Add dates" })
                    }
                    if (dates.start != null) FreeCancellationPill()
                }
                BGButton(
                    "Request to book",
                    {
                        if (dates.start == null || dates.end == null) {
                            choosing = true
                            toast.show("Add your dates to continue.")
                        } else {
                            onBook(dates)
                        }
                    },
                    variant = BGButtonVariant.Accent,
                    size = BGButtonSize.Md,
                )
            }
        }
    }

    val tooShort = nights in 1 until minimumNights
    if (choosing) {
        ListingSheet("Select dates", { choosing = false }, scrolls = false) { dismiss ->
            if (dates.start != null) ListingNote(dates.summary)
            RangeCalendar(dates, onDates, Modifier.weight(1f), booked, stay.minimumNights.coerceAtLeast(1))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                BGButton("Clear dates", { onDates(DateSelection()) }, variant = BGButtonVariant.Ghost, size = BGButtonSize.Md)
                BGButton("Done", dismiss, size = BGButtonSize.Md, enabled = !tooShort)
            }
        }
    }
    BGErrorToast("This stay needs at least ${nightsCount(minimumNights)}.".takeIf { choosing && tooShort })
    BGErrorToast(toast)
}

@Composable
private fun FreeCancellationPill() {
    Row(
        Modifier
            .padding(top = 4.dp)
            .background(BG.colors.sunken, CircleShape)
            .padding(start = 10.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BGIcon(BGGlyph.Check, size = 14.dp)
        Text("Free cancellation", style = type(13.sp))
    }
}

@Composable
private fun ShowMore(label: String, onClick: () -> Unit) {
    BGButton(label, onClick, variant = BGButtonVariant.Secondary, size = BGButtonSize.Md, fullWidth = true)
}
