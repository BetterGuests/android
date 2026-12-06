package com.betterguests.app.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.R
import com.betterguests.app.data.Stay
import com.betterguests.app.data.formatMoney
import com.betterguests.app.data.groupByRegion
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGLightColors
import com.betterguests.ui.bgNewsreader
import com.betterguests.ui.BGListingCard
import com.betterguests.ui.BGRowSkeleton
import com.betterguests.ui.BGStayRow
import com.betterguests.ui.BGStayTile

private val heroInk = Color(0xFF1F1B16)
private val barClearance = 104.dp
private val pinnedBarHeight = 88.dp
private val heroHeight = 520.dp

@Composable
fun ExploreScreen(
    model: ExploreViewModel,
    onOpenStay: (String) -> Unit,
    onSearch: () -> Unit,
    savedIds: Set<String>,
    onSave: (Stay) -> Unit,
    onMap: () -> Unit,
) {
    val load by model.stays.collectAsStateWithLifecycle()
    val criteria by model.criteria.collectAsStateWithLifecycle()
    val filters by model.filters.collectAsStateWithLifecycle()
    val ready = (load as? Load.Ready)?.value
    val found = ready.orEmpty().filter { criteria.matches(it) && filters.matches(it) }
    val showsResults = !criteria.isEmpty || filters.activeCount > 0
    var showsFilters by rememberSaveable { mutableStateOf(false) }
    val openFilters = { showsFilters = true }.takeIf { showsResults }
    var guide by rememberSaveable { mutableStateOf<Guide?>(null) }

    val list = rememberLazyListState()
    val showsHero = criteria.isEmpty
    val statusBarHeight = WindowInsets.statusBars.getTop(LocalDensity.current)
    val heroUnderStatusBar by remember(showsHero, statusBarHeight) {
        derivedStateOf {
            showsHero && list.layoutInfo.visibleItemsInfo.firstOrNull().let { first ->
                first == null || (first.index == 0 && first.offset + first.size > statusBarHeight)
            }
        }
    }
    val scrolledPastTop by remember {
        derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0 }
    }

    val density = LocalDensity.current
    val pinnedBackdrop by remember(showsHero, statusBarHeight) {
        derivedStateOf {
            if (showsHero) {
                val heroScrollLimit = with(density) { (heroHeight - pinnedBarHeight).toPx() } - statusBarHeight
                list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > heroScrollLimit
            } else {
                true
            }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().background(BG.colors.ground),
        state = list,
        verticalArrangement = Arrangement.spacedBy(36.dp),
        contentPadding = PaddingValues(bottom = barClearance + 16.dp),
    ) {
        if (criteria.isEmpty) {
            item { Hero() }
        } else {
            item {
                Column(
                    Modifier.statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = pinnedBarHeight),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    BGButton("Clear search", model::clearSearch, variant = BGButtonVariant.Ghost, size = BGButtonSize.Sm)
                }
            }
        }
        when {
            load is Load.Loading -> items(2) {
                BGRowSkeleton()
            }
            load is Load.Failed -> item {
                EmptyState(
                    R.drawable.empty_lantern,
                    "Stays didn’t load",
                    "Check your connection.",
                    actionLabel = "Try again",
                    onAction = model::refresh,
                )
            }
            ready.isNullOrEmpty() -> item {
                EmptyState(
                    R.drawable.empty_house,
                    "No stays yet",
                    actionLabel = "Check again",
                    onAction = model::refresh,
                )
            }
            !showsResults -> items(groupByRegion(ready), key = { it.title }) { group ->
                BGStayRow(
                    title = group.title,
                    onSeeAll = { model.criteria.value = SearchCriteria(region = group.title) },
                ) { itemWidth ->
                    items(group.stays, key = { it.id }) { stay ->
                        StayTile(stay, Modifier.width(itemWidth), stay.id in savedIds, onOpenStay, onSave)
                    }
                }
            }
            else -> {
                if (found.isEmpty()) {
                    item {
                        EmptyState(
                            R.drawable.empty_house,
                            "No stays match",
                            actionLabel = "Clear search",
                            onAction = model::clearSearch,
                        )
                    }
                } else {
                    items(found, key = { it.id }) { stay -> ResultCard(stay, stay.id in savedIds, onOpenStay, onSave) }
                }
            }
        }
        if (!showsResults) {
            item { TrustRow { guide = it } }
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .wrapContentHeight(Alignment.Top)
            .background(if (pinnedBackdrop) BG.colors.ground else Color.Transparent)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        SearchBar(
            if (showsHero) "Start your search" else summaryOf(criteria),
            onSearch,
            filters.activeCount,
            openFilters,
        )
    }
    StatusBarScrim(scrolledPastTop && !heroUnderStatusBar)
    if (heroUnderStatusBar) LightStatusBarIcons()
    if (showsResults && found.isNotEmpty()) {
        Box(Modifier.fillMaxSize().padding(bottom = barClearance), contentAlignment = Alignment.BottomCenter) {
            MapPill("Map", onMap, glyph = BGGlyph.Pin)
        }
    }
    guide?.let { GuideSheet(it) { guide = null } }
    if (showsFilters) {
        FiltersSheet(
            filters = filters,
            onChange = { model.filters.value = it },
            stays = ready.orEmpty(),
            count = found.size,
            onClose = { showsFilters = false },
        )
    }
}

private fun summaryOf(criteria: SearchCriteria): String {
    val place = criteria.region ?: criteria.where.ifBlank { "Anywhere" }
    val guests = when (criteria.guests) {
        0 -> ""
        1 -> "1 guest"
        else -> "${criteria.guests} guests"
    }
    return listOf(place, criteria.time.text, guests).filter(String::isNotEmpty).joinToString(" · ")
}

@Composable
private fun Hero() {
    Box(Modifier.fillMaxWidth().height(heroHeight)) {
        HeroMedia(Modifier.fillMaxSize())
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to heroInk,
                    0.3f to heroInk.copy(alpha = 0.3f),
                    1f to heroInk.copy(alpha = 0.6f),
                ),
            ),
        )
        Text(
            "Better guests\nGet rewarded here",
            style = type(38.sp, Color.White).copy(
                fontFamily = bgNewsreader(38f),
                letterSpacing = (-0.03).em,
                lineHeight = 40.sp,
                textAlign = TextAlign.Center,
            ),
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
        )
    }
}

@Composable
private fun SearchBar(
    label: String,
    onSearch: () -> Unit,
    activeFilters: Int,
    onFilters: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        SearchPill(label, onSearch, Modifier.weight(1f))
        if (onFilters != null) FilterButton(activeFilters, onFilters)
    }
}

@Composable
private fun FilterButton(activeFilters: Int, onClick: () -> Unit) {
    val description = if (activeFilters > 0) "Filters, $activeFilters active" else "Filters"
    Box {
        Box(
            Modifier
                .size(56.dp)
                .shadow(6.dp, CircleShape)
                .clip(CircleShape)
                .background(BG.colors.card)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            BGIcon(BGGlyph.Sliders)
        }
        if (activeFilters > 0) {
            Box(
                Modifier.align(Alignment.TopEnd).size(18.dp).background(BG.colors.bubbleSent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text("$activeFilters", style = type(11.sp, BG.colors.bubbleSentInk, FontWeight.SemiBold))
            }
        }
    }
}

@Composable
private fun SearchPill(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val pill = RoundedCornerShape(percent = 50)
    Row(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .shadow(6.dp, pill)
            .clip(pill)
            .background(BGLightColors.card)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BGIcon(BGGlyph.Search, color = BGLightColors.ink)
        Text(label, style = type(15.sp, BGLightColors.ink, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun StayTile(stay: Stay, modifier: Modifier, saved: Boolean, onOpen: (String) -> Unit, onSave: (Stay) -> Unit) {
    BGStayTile(
        title = stay.title,
        onClick = { onOpen(stay.id) },
        modifier = modifier,
        meta = stay.bedsLabel,
        price = stay.tilePrice,
        discount = guestDiscountLabel(stay.id),
        rating = stay.rating,
        reviewCount = stay.reviewCount,
        isNew = stay.isNew(),
        badge = stay.badge,
        isFavorite = saved,
        onFavoriteToggle = { onSave(stay) },
        photoCount = minOf(stay.cardPhotos.size, 1),
        photo = { RemotePhoto(stay.cardPhotos.getOrNull(it), Modifier.fillMaxSize()) },
    )
}

@Composable
private fun ResultCard(stay: Stay, saved: Boolean, onOpen: (String) -> Unit, onSave: (Stay) -> Unit) {
    BGListingCard(
        raised = true,
        title = stay.title,
        onClick = { onOpen(stay.id) },
        modifier = Modifier.padding(horizontal = 24.dp),
        meta = "${stay.location} · ${stay.bedsLabel}",
        rating = stay.rating,
        reviewCount = stay.reviewCount,
        price = stay.nightly?.let(::formatMoney),
        discount = guestDiscountLabel(stay.id),
        badge = stay.badge,
        isFavorite = saved,
        onFavoriteToggle = { onSave(stay) },
        photoCount = stay.cardPhotos.size,
        photo = { RemotePhoto(stay.cardPhotos.getOrNull(it), Modifier.fillMaxSize()) },
    )
}
