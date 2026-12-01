package com.betterguests.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.betterguests.app.R
import com.betterguests.app.data.FilterAmenity
import com.betterguests.app.data.MAX_FILTER_GUESTS
import com.betterguests.app.data.Stay
import com.betterguests.app.data.StayCategory
import com.betterguests.app.data.StayFilters
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGCloseButton
import com.betterguests.ui.BGCloseTone
import com.betterguests.ui.BGDivider
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGSegment
import com.betterguests.ui.BGSegmented
import kotlinx.coroutines.launch

private val gutter = 20.dp
private val titleHiddenAfter = 44.dp
private val tileWidth = 140.dp
private val tileHeight = 133.dp
private val tileArt = 72.dp
private const val ANY_CATEGORY = "Any"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FiltersSheet(
    filters: StayFilters,
    onChange: (StayFilters) -> Unit,
    stays: List<Stay>,
    count: Int,
    onClose: () -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val dismiss: () -> Unit = {
        scope.launch { sheet.hide() }.invokeOnCompletion { if (!sheet.isVisible) onClose() }
    }

    ModalBottomSheet(
        onDismissRequest = onClose,
        modifier = Modifier.statusBarsPadding(),
        sheetState = sheet,
        shape = RoundedCornerShape(topStart = BGRadius.sheet, topEnd = BGRadius.sheet),
        containerColor = BG.colors.card,
        dragHandle = { SheetPill() },
    ) {
        val focus = LocalFocusManager.current
        val scroll = rememberScrollState()
        val hiddenAfter = with(LocalDensity.current) { titleHiddenAfter.toPx() }
        val titleScrolledAway by remember { derivedStateOf { scroll.value > hiddenAfter } }

        Column(Modifier.fillMaxSize().imePadding()) {
            Header(titleScrolledAway, dismiss)
            Box(Modifier.weight(1f)) {
                Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = gutter)) {
                    Text(
                        "Filters",
                        style = type(28.sp, weight = FontWeight.SemiBold).copy(letterSpacing = (-0.04).em),
                        modifier = Modifier.semantics { heading() },
                    )
                    FilterGroup("Stay options", divided = false) { AmenityTiles(filters, onChange) }
                    FilterGroup("Type of place") { CategoryPicker(filters, onChange) }
                    FilterGroup("Price per night") { PriceRange(filters, onChange, stays) }
                    FilterGroup("Guests") { GuestMinimum(filters, onChange) }
                }
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(16.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.1f)))),
                )
            }
            BGDivider()
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 4.dp, end = gutter, top = 14.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BGButton(
                    "Clear all",
                    {
                        focus.clearFocus()
                        onChange(StayFilters())
                    },
                    variant = BGButtonVariant.Ghost,
                )
                Spacer(Modifier.weight(1f))
                BGButton("Show $count ${if (count == 1) "stay" else "stays"}", dismiss)
            }
        }
    }
}

@Composable
private fun Header(titleShown: Boolean, onClose: () -> Unit) {
    val shown by animateFloatAsState(if (titleShown) 1f else 0f, label = "filtersTitle")
    Box(Modifier.fillMaxWidth().height(64.dp)) {
        Text(
            "Filters",
            style = type(16.sp, weight = FontWeight.SemiBold),
            modifier = Modifier.align(Alignment.Center).graphicsLayer {
                alpha = shown
                translationY = (1f - shown) * 6.dp.toPx()
            },
        )
        BGCloseButton(
            onClose,
            Modifier.align(Alignment.CenterEnd).padding(end = 12.dp),
            label = "Close filters",
            tone = BGCloseTone.Bare,
        )
        BGDivider(Modifier.align(Alignment.BottomCenter).alpha(shown))
    }
}

@Composable
private fun FilterGroup(title: String, divided: Boolean = true, content: @Composable () -> Unit) {
    if (divided) BGDivider()
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Text(title, style = type(16.sp, weight = FontWeight.Medium), modifier = Modifier.semantics { heading() })
        content()
    }
}

@get:DrawableRes
private val FilterAmenity.art: Int
    get() = when (this) {
        FilterAmenity.Parking -> R.drawable.filter_parking
        FilterAmenity.Pets -> R.drawable.filter_pets
        FilterAmenity.Wifi -> R.drawable.filter_wifi
        FilterAmenity.Pool -> R.drawable.filter_pool
    }

@Composable
private fun AmenityTiles(filters: StayFilters, onChange: (StayFilters) -> Unit) {
    val shape = RoundedCornerShape(BGRadius.input)
    Row(
        Modifier.fullBleed(gutter).horizontalScroll(rememberScrollState()).padding(horizontal = gutter),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FilterAmenity.entries.forEach { amenity ->
            val selected = amenity in filters.amenities
            Column(
                Modifier
                    .width(tileWidth)
                    .toggleable(selected, role = Role.Checkbox) { onChange(filters.toggling(amenity)) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .size(tileWidth, tileHeight)
                        .clip(shape)
                        .background(if (selected) BG.colors.sunken else BG.colors.card)
                        .border(
                            if (selected) 2.dp else 1.dp,
                            if (selected) BG.colors.primary else BG.colors.secondaryBorder,
                            shape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(painterResource(amenity.art), contentDescription = null, modifier = Modifier.size(tileArt))
                }
                Text(amenity.label, style = type(14.sp, weight = FontWeight.Medium))
            }
        }
    }
}

@Composable
private fun CategoryPicker(filters: StayFilters, onChange: (StayFilters) -> Unit) {
    BGSegmented(
        options = listOf(BGSegment(ANY_CATEGORY, ANY_CATEGORY)) +
            StayCategory.entries.map { BGSegment(it.name, it.name) },
        value = filters.category?.name ?: ANY_CATEGORY,
        onValueChange = { picked ->
            onChange(filters.copy(category = StayCategory.entries.firstOrNull { it.name == picked }))
        },
        label = "Type of place",
    )
}

@Composable
private fun GuestMinimum(filters: StayFilters, onChange: (StayFilters) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BGIcon(BGGlyph.Guests)
        Text("At least", style = type(16.sp), modifier = Modifier.weight(1f))
        StepButton("−", "Fewer guests", filters.guests > 1) { onChange(filters.copy(guests = filters.guests - 1)) }
        Text(
            "${filters.guests}",
            style = type(16.sp, weight = FontWeight.Medium).copy(textAlign = TextAlign.Center),
            modifier = Modifier.widthIn(min = 24.dp),
        )
        StepButton("+", "More guests", filters.guests < MAX_FILTER_GUESTS) {
            onChange(filters.copy(guests = filters.guests + 1))
        }
    }
}

@Composable
private fun StepButton(symbol: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(36.dp).border(1.dp, BG.colors.secondaryBorderHover, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(symbol, style = type(18.sp))
        }
    }
}

private fun Modifier.fullBleed(inset: Dp): Modifier = layout { measurable, constraints ->
    val extra = inset.roundToPx() * 2
    val placeable = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + extra))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
}
