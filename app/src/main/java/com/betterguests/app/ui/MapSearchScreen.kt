package com.betterguests.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.R
import com.betterguests.app.data.FilterAmenity
import com.betterguests.app.data.LatLon
import com.betterguests.app.data.MapPoint
import com.betterguests.app.data.Stay
import com.betterguests.app.data.StayCategory
import com.betterguests.app.data.StayFilters
import com.betterguests.app.data.clusterLabel
import com.betterguests.app.data.clusterPoints
import com.betterguests.app.data.formatMoney
import com.betterguests.app.data.splitZoom
import com.betterguests.ui.BG
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGListingCard
import com.betterguests.ui.BGListingCardSkeleton
import com.betterguests.ui.BGRadius
import com.coet.map.COETMap
import com.coet.map.COETMapCamera
import com.coet.map.COETMapController
import com.coet.map.COETMapMarker
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

private const val MAXIMUM_ZOOM = 18.0
private const val CITY_ZOOM = 10.5
private const val CLUSTER_MARKER = "cluster:"
private val overview = COETMapCamera(39.5, -98.35, 2.4)
private val peekHeight = 84.dp
private val dragThreshold = 40.dp
private val fitMargin = 56.dp

private enum class TrayStage { Closed, Half, Full }

@Composable
fun MapSearchScreen(
    model: ExploreViewModel,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onOpenStay: (String) -> Unit,
) {
    val load by model.stays.collectAsStateWithLifecycle()
    val criteria by model.criteria.collectAsStateWithLifecycle()
    val filters by model.filters.collectAsStateWithLifecycle()
    val stays = (load as? Load.Ready)?.value.orEmpty()
    val visible = stays.filter { criteria.matches(it) && filters.matches(it) }
    val points = visible.mapNotNull { stay -> stay.spot?.let { MapPoint(stay.id, it) } }

    val controller = remember { COETMapController() }
    var ready by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(overview.zoom.toFloat()) }
    var settled by remember { mutableIntStateOf(0) }
    var barHeight by remember { mutableIntStateOf(0) }
    var showsFilters by rememberSaveable { mutableStateOf(false) }
    var stage by rememberSaveable { mutableStateOf(TrayStage.Half) }

    BoxWithConstraints(Modifier.fillMaxSize().background(BG.colors.ground)) {
        val density = LocalDensity.current
        val height = constraints.maxHeight.toFloat()
        val margin = with(density) { fitMargin.roundToPx() }
        val navigationInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val peek = with(density) { (peekHeight + navigationInset).toPx() }

        fun frame() {
            val bottom = if (stage == TrayStage.Closed) peek.roundToInt() else (height / 2).roundToInt()
            if (points.isEmpty()) {
                controller.fly(overview)
            } else {
                controller.fit(
                    points.map { it.at.latitude to it.at.longitude },
                    intArrayOf(margin, barHeight + margin / 2, margin, bottom + margin / 2),
                    CITY_ZOOM,
                )
            }
        }

        val framed = points.map { it.id }
        LaunchedEffect(ready, framed, barHeight > 0) {
            if (ready && barHeight > 0) frame()
        }

        val inArea = remember(settled, framed, ready) {
            if (settled == 0) {
                null
            } else {
                points.filter { point ->
                    val at = controller.screenPoint(point.at.latitude, point.at.longitude)
                    at != null && at.first >= 0 && at.first <= constraints.maxWidth && at.second >= 0 && at.second <= height
                }.map { it.id }.toSet()
            }
        }
        val listed = if (inArea == null) visible else visible.filter { it.id in inArea }
        val clusters = clusterPoints(points, zoom.toDouble())
        val markers = clusters.mapIndexed { index, cluster ->
            COETMapMarker(
                if (cluster.ids.size == 1) cluster.ids.single() else "$CLUSTER_MARKER$index",
                cluster.at.latitude,
                cluster.at.longitude,
                centered = true,
            )
        }

        COETMap(
            camera = overview,
            palette = mapPalette(),
            modifier = Modifier.fillMaxSize(),
            controller = controller,
            markers = markers,
            minZoom = overview.zoom - 1,
            maxZoom = MAXIMUM_ZOOM,
            ornamentInsetPx = peek.roundToInt(),
            onReady = { ready = true },
            onCameraIdle = { settled++ },
            onCameraChange = { zoom = it.zoom.toFloat() },
        ) { marker ->
            if (marker.id.startsWith(CLUSTER_MARKER)) {
                val cluster = clusters.getOrNull(marker.id.removePrefix(CLUSTER_MARKER).toInt())
                if (cluster != null) {
                    ClusterBadge(cluster.ids.size) {
                        val members = points.filter { it.id in cluster.ids }
                        controller.fly(
                            COETMapCamera(
                                cluster.at.latitude,
                                cluster.at.longitude,
                                splitZoom(members, zoom.toDouble(), MAXIMUM_ZOOM),
                            ),
                            durationSeconds = 0.9,
                        )
                    }
                }
            } else {
                visible.firstOrNull { it.id == marker.id }?.let { stay -> PricePin(stay) { onOpenStay(stay.id) } }
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .onSizeChanged { barHeight = it.height }
                .statusBarsPadding()
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MapRoundButton(BGGlyph.Back, "Back", onBack)
                SearchSummary(searchLabel(criteria), onSearch, Modifier.weight(1f))
                MapRoundButton(
                    BGGlyph.Sliders,
                    if (filters.activeCount > 0) "Filters, ${filters.activeCount} active" else "Filters",
                    { showsFilters = true },
                    badge = filters.activeCount,
                )
            }
            QuickFilters(filters) { model.filters.value = it }
            Row(
                Modifier.align(Alignment.End).padding(end = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MapPill("3D", { controller.toggleTilt() })
                MapPill("Recenter", ::frame)
            }
        }

        Tray(
            stage = stage,
            onStage = { stage = it },
            fullTop = barHeight.toFloat(),
            halfTop = height / 2,
            closedTop = height - peek,
            count = listed.size,
            load = load,
            listed = listed,
            hasStays = stays.isNotEmpty(),
            canClearFilters = filters.activeCount > 0,
            onClearFilters = { model.filters.value = StayFilters() },
            onRetry = model::refresh,
            onOpenStay = onOpenStay,
        )

        if (stage == TrayStage.Full) {
            MapPill(
                "Map",
                { stage = TrayStage.Half },
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = navigationInset + 24.dp),
                BGGlyph.Pin,
            )
        }

        if (showsFilters) {
            FiltersSheet(
                filters = filters,
                onChange = { model.filters.value = it },
                stays = stays,
                count = visible.size,
                onClose = { showsFilters = false },
            )
        }
    }
}

val Stay.spot: LatLon?
    get() = point?.let { LatLon(it.latitude, it.longitude) }

private fun searchLabel(criteria: SearchCriteria): String {
    if (criteria.isEmpty) return "Start your search"
    val place = criteria.region ?: criteria.where.ifBlank { "Anywhere" }
    val guests = when (criteria.guests) {
        0 -> ""
        1 -> "1 guest"
        else -> "${criteria.guests} guests"
    }
    return listOf(place, criteria.time.text, guests).filter(String::isNotEmpty).joinToString(" · ")
}

@Composable
private fun SearchSummary(label: String, onClick: () -> Unit, modifier: Modifier) {
    Row(
        modifier
            .height(52.dp)
            .shadow(6.dp, CircleShape)
            .clip(CircleShape)
            .background(BG.colors.card)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BGIcon(BGGlyph.Search)
        Text(label, style = type(15.sp, weight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MapRoundButton(glyph: BGGlyph, label: String, onClick: () -> Unit, badge: Int = 0) {
    Box {
        Box(
            Modifier
                .size(48.dp)
                .shadow(6.dp, CircleShape)
                .clip(CircleShape)
                .background(BG.colors.card)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            BGIcon(glyph)
        }
        if (badge > 0) {
            Box(
                Modifier.align(Alignment.TopEnd).size(18.dp).background(BG.colors.bubbleSent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text("$badge", style = type(11.sp, BG.colors.bubbleSentInk, FontWeight.SemiBold))
            }
        }
    }
}

@Composable
private fun QuickFilters(filters: StayFilters, onChange: (StayFilters) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterAmenity.entries.forEach { amenity ->
            QuickChip(amenity.label, amenity in filters.amenities) { onChange(filters.toggling(amenity)) }
        }
        StayCategory.entries.forEach { category ->
            val label = if (category == StayCategory.Unique) "Unique stay" else category.name
            QuickChip(label, filters.category == category) {
                onChange(filters.copy(category = category.takeIf { filters.category != it }))
            }
        }
    }
}

@Composable
private fun QuickChip(label: String, selected: Boolean, onToggle: () -> Unit) {
    Box(
        Modifier
            .height(36.dp)
            .shadow(4.dp, CircleShape)
            .clip(CircleShape)
            .background(if (selected) BG.colors.primary else BG.colors.card)
            .toggleable(selected, role = Role.Checkbox) { onToggle() }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = type(13.sp, if (selected) BG.colors.onPrimary else BG.colors.ink, FontWeight.Medium),
            maxLines = 1,
        )
    }
}

@Composable
private fun PricePin(stay: Stay, onClick: () -> Unit) {
    val label = stay.nightly?.let { formatMoney(Math.round(it).toDouble()) } ?: stay.title
    Box(
        Modifier
            .height(36.dp)
            .shadow(8.dp, CircleShape)
            .clip(CircleShape)
            .background(BG.colors.primary)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "${stay.title}, ${stay.location}, $label" }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = type(14.sp, BG.colors.onPrimary, FontWeight.SemiBold), maxLines = 1)
    }
}

@Composable
private fun ClusterBadge(count: Int, onClick: () -> Unit) {
    Box(
        Modifier
            .defaultMinSize(minWidth = 52.dp, minHeight = 52.dp)
            .border(4.dp, BG.colors.primary.copy(alpha = 0.25f), CircleShape)
            .padding(4.dp)
            .shadow(8.dp, CircleShape)
            .clip(CircleShape)
            .background(BG.colors.primary)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$count stays, zoom in" },
        contentAlignment = Alignment.Center,
    ) {
        Text(clusterLabel(count), style = type(15.sp, BG.colors.onPrimary, FontWeight.SemiBold))
    }
}

@Composable
private fun Tray(
    stage: TrayStage,
    onStage: (TrayStage) -> Unit,
    fullTop: Float,
    halfTop: Float,
    closedTop: Float,
    count: Int,
    load: Load<List<Stay>>,
    listed: List<Stay>,
    hasStays: Boolean,
    canClearFilters: Boolean,
    onClearFilters: () -> Unit,
    onRetry: () -> Unit,
    onOpenStay: (String) -> Unit,
) {
    fun topOf(target: TrayStage) = when (target) {
        TrayStage.Full -> fullTop
        TrayStage.Half -> halfTop
        TrayStage.Closed -> closedTop
    }

    val top = remember { Animatable(topOf(stage)) }
    val scope = rememberCoroutineScope()
    val threshold = with(LocalDensity.current) { dragThreshold.toPx() }
    LaunchedEffect(stage, fullTop, halfTop, closedTop) { top.animateTo(topOf(stage)) }

    val current by rememberUpdatedState(stage)
    val drag by rememberUpdatedState { delta: Float ->
        val next = (top.value + delta).coerceIn(fullTop, closedTop)
        val consumed = next - top.value
        scope.launch(start = CoroutineStart.UNDISPATCHED) { top.snapTo(next) }
        consumed
    }
    val release by rememberUpdatedState {
        val moved = top.value - topOf(current)
        val step = when {
            moved > threshold -> -1
            moved < -threshold -> 1
            else -> 0
        }
        val target = TrayStage.entries[(current.ordinal + step).coerceIn(0, TrayStage.entries.lastIndex)]
        if (target == current) scope.launch { top.animateTo(topOf(current)) } else onStage(target)
        Unit
    }

    val list = rememberLazyListState()
    val pull = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || current == TrayStage.Full && top.value <= fullTop) {
                    return Offset.Zero
                }
                return Offset(0f, drag(available.y))
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y <= 0) return Offset.Zero
                return Offset(0f, drag(available.y))
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (top.value == topOf(current)) return Velocity.Zero
                release()
                return available
            }
        }
    }

    val sheet = RoundedCornerShape(topStart = BGRadius.sheet, topEnd = BGRadius.sheet)
    val noun = if (count == 1) "stay" else "stays"
    val visibleHeight = with(LocalDensity.current) { (closedTop - fullTop).coerceAtLeast(0f).toDp() }
    Column(
        Modifier
            .offset { IntOffset(0, top.value.roundToInt()) }
            .fillMaxWidth()
            .height(visibleHeight + peekHeight + 48.dp)
            .shadow(16.dp, sheet)
            .background(BG.colors.ground, sheet),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .height(peekHeight)
                .clickable(enabled = stage == TrayStage.Closed, onClickLabel = "Show $count $noun") {
                    onStage(TrayStage.Half)
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures(onDragEnd = { release() }, onDragCancel = { release() }) { _, delta ->
                        drag(delta)
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SheetPill()
            Text("$count $noun", style = type(15.sp, weight = FontWeight.SemiBold))
        }
        if (stage != TrayStage.Closed) {
            val hidden = with(LocalDensity.current) { (topOf(stage) - fullTop).coerceAtLeast(0f).toDp() }
            LazyColumn(
                Modifier.fillMaxWidth().nestedScroll(pull),
                state = list,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = hidden + 160.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                when {
                    load == Load.Loading -> items(3) { BGListingCardSkeleton() }
                    load == Load.Failed -> item {
                        EmptyState(
                            R.drawable.empty_lantern,
                            "Stays didn’t load",
                            "Check your connection.",
                            actionLabel = "Try again",
                            onAction = onRetry,
                        )
                    }
                    !hasStays -> item {
                        EmptyState(
                            R.drawable.empty_house,
                            "No stays yet",
                            actionLabel = "Check again",
                            onAction = onRetry,
                        )
                    }
                    listed.isEmpty() -> item {
                        EmptyState(
                            R.drawable.empty_house,
                            "No stays here yet",
                            actionLabel = "Clear filters".takeIf { canClearFilters },
                            onAction = onClearFilters,
                        )
                    }
                    else -> items(listed, key = { it.id }) { stay -> MapResult(stay, onOpenStay) }
                }
            }
        }
    }
}

@Composable
private fun MapResult(stay: Stay, onOpen: (String) -> Unit) {
    BGListingCard(
        title = stay.title,
        onClick = { onOpen(stay.id) },
        meta = "${stay.location} · ${stay.bedsLabel}",
        rating = stay.rating,
        reviewCount = stay.reviewCount,
        isNew = stay.isNew(),
        price = stay.nightly?.let(::formatMoney),
        priceUnit = if (stay.cleaningFee > 0) "night + ${formatMoney(stay.cleaningFee)} cleaning fee" else "night",
        badge = stay.badge,
        photoCount = stay.cardPhotos.size,
        photo = { RemotePhoto(stay.cardPhotos.getOrNull(it), Modifier.fillMaxSize()) },
    )
}
