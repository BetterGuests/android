package com.betterguests.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betterguests.app.data.PRICE_LIMIT
import com.betterguests.app.data.PRICE_STEP
import com.betterguests.app.data.Stay
import com.betterguests.app.data.StayFilters
import com.betterguests.app.data.wholeDollarNightly
import com.betterguests.ui.BG
import com.betterguests.ui.BGRadius
import kotlin.math.roundToInt

private const val BIN_COUNT = PRICE_LIMIT / PRICE_STEP
private const val EMPTY_BAR_SHARE = 0.04f
private const val SMALLEST_BAR_SHARE = 0.12f
private val thumbSize = 28.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PriceRange(filters: StayFilters, onChange: (StayFilters) -> Unit, stays: List<Stay>) {
    val colors = BG.colors
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(contentAlignment = Alignment.BottomCenter) {
            Histogram(filters, stays, Modifier.padding(bottom = thumbSize / 2))
            RangeSlider(
                value = filters.minimumNightly.toFloat()..filters.maximumNightly.toFloat(),
                onValueChange = { range ->
                    val low = snapToStep(range.start)
                    val high = snapToStep(range.endInclusive)
                    onChange(
                        if (low != filters.minimumNightly) {
                            filters.withMinimumNightly(low)
                        } else {
                            filters.withMaximumNightly(high)
                        },
                    )
                },
                valueRange = 0f..PRICE_LIMIT.toFloat(),
                modifier = Modifier.height(thumbSize),
                startThumb = { Thumb("Minimum nightly price") },
                endThumb = { Thumb("Maximum nightly price") },
                track = {
                    Canvas(Modifier.fillMaxWidth().height(2.dp)) {
                        val stroke = 2.dp.toPx()
                        val start = size.width * filters.minimumNightly / PRICE_LIMIT
                        val end = size.width * filters.maximumNightly / PRICE_LIMIT
                        drawLine(colors.clear, Offset(0f, center.y), Offset(size.width, center.y), stroke, StrokeCap.Round)
                        drawLine(colors.accent, Offset(start, center.y), Offset(end, center.y), stroke, StrokeCap.Round)
                    }
                },
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            PriceField("Minimum", filters.minimumNightly, Alignment.Start) {
                onChange(filters.withMinimumNightly(it))
            }
            PriceField("Maximum", filters.maximumNightly, Alignment.End) {
                onChange(filters.withMaximumNightly(it))
            }
        }
    }
}

private fun snapToStep(value: Float): Int = (value / PRICE_STEP).roundToInt() * PRICE_STEP

@Composable
private fun Histogram(filters: StayFilters, stays: List<Stay>, modifier: Modifier = Modifier) {
    val counts = remember(stays) {
        val bins = IntArray(BIN_COUNT)
        stays.forEach { bins[(it.wholeDollarNightly / PRICE_STEP).coerceIn(0, BIN_COUNT - 1)]++ }
        bins.toList()
    }
    val peak = counts.maxOrNull()?.coerceAtLeast(1) ?: 1
    Row(
        modifier.fillMaxWidth().height(72.dp).padding(horizontal = thumbSize / 2),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        counts.forEachIndexed { index, count ->
            val lower = index * PRICE_STEP
            val share = if (count == 0) EMPTY_BAR_SHARE else (count.toFloat() / peak).coerceAtLeast(SMALLEST_BAR_SHARE)
            val color = if (filters.includesPrice(lower, lower + PRICE_STEP)) BG.colors.accent else BG.colors.clear
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight(share)
                    .background(color, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)),
            )
        }
    }
}

@Composable
private fun Thumb(label: String) {
    Box(
        Modifier
            .size(thumbSize)
            .shadow(4.dp, CircleShape)
            .background(BG.colors.card, CircleShape)
            .border(1.dp, BG.colors.secondaryBorderHover, CircleShape)
            .semantics { contentDescription = label },
    )
}

@Composable
private fun PriceField(title: String, value: Int, alignment: Alignment.Horizontal, onCommit: (Int) -> Unit) {
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(value.toString()) }
    LaunchedEffect(value, focused) {
        if (!focused) text = value.toString()
    }
    val pill = RoundedCornerShape(BGRadius.pill)

    Column(horizontalAlignment = alignment, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = type(15.sp, BG.colors.ink2, FontWeight.Medium))
        BasicTextField(
            value = text,
            onValueChange = { typed ->
                text = typed.filter(Char::isDigit).take(PRICE_LIMIT.toString().length)
                text.toIntOrNull()?.let(onCommit)
            },
            textStyle = type(16.sp),
            singleLine = true,
            cursorBrush = SolidColor(BG.colors.ink),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            modifier = Modifier
                .widthIn(max = 150.dp)
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = "$title nightly price" },
            decorationBox = { field ->
                Row(
                    Modifier
                        .size(150.dp, 56.dp)
                        .border(
                            if (focused) 2.dp else 1.dp,
                            if (focused) BG.colors.focus else BG.colors.secondaryBorder,
                            pill,
                        )
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("$", style = type(16.sp))
                    field()
                }
            },
        )
    }
}
