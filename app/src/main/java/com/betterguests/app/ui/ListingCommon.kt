package com.betterguests.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.betterguests.app.R
import com.betterguests.ui.BG
import com.betterguests.ui.BGCloseButton
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGRadius
import kotlinx.coroutines.launch

private const val ICON_GRID = 24f
private const val ICON_STROKE = 1.6f
private const val LAUREL_RATIO = 240f / 365f
private const val SHEET_HEIGHT = 0.94f

@Composable
fun PathIcon(data: String, modifier: Modifier = Modifier, size: Dp = 20.dp, color: Color = BG.colors.ink) {
    val path = remember(data) { PathParser().parsePathString(data).toPath() }
    Canvas(modifier.size(size)) {
        val unit = this.size.minDimension / ICON_GRID
        scale(unit, unit, pivot = Offset.Zero) {
            drawPath(path, color, style = Stroke(ICON_STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun AmenityIcon(label: String, size: Dp = 24.dp) {
    val path = amenityPath(label)
    if (path != null) PathIcon(path, size = size) else BGIcon(BGGlyph.Check, size = size)
}

@Composable
fun Laurels(height: Dp, gap: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Laurel(R.drawable.laurel_left, height)
        content()
        Laurel(R.drawable.laurel_right, height)
    }
}

@Composable
private fun Laurel(@DrawableRes art: Int, height: Dp) {
    Image(painterResource(art), contentDescription = null, modifier = Modifier.size(height * LAUREL_RATIO, height))
}

@Composable
fun ListingSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ListingHeading(title)
        content()
    }
}

@Composable
fun ListingHeading(text: String) {
    Text(
        text,
        style = type(22.sp, weight = FontWeight.Medium).copy(letterSpacing = (-0.03).em),
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
fun ListingNote(text: String, modifier: Modifier = Modifier) {
    Text(text, style = type(14.sp, BG.colors.ink2, lineHeight = 20.sp), modifier = modifier)
}

@Composable
fun ListingFact(glyph: BGGlyph, text: String) {
    ListingFact(text) { BGIcon(glyph) }
}

@Composable
fun ListingFact(text: String, icon: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        icon()
        Text(text, style = type(15.sp))
    }
}

@Composable
fun ListingPanel(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().raisedPanel(RoundedCornerShape(BGRadius.card)).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
        content = content,
    )
}

@Composable
fun VerticalRule() {
    Box(Modifier.width(1.dp).fillMaxHeight().background(BG.colors.hairline))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListingSheet(
    title: String,
    onClose: () -> Unit,
    scrolls: Boolean = true,
    content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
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
        Column(Modifier.fillMaxHeight(SHEET_HEIGHT).fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BGCloseButton(dismiss)
                Text(
                    title,
                    style = type(16.sp, weight = FontWeight.Medium)
                        .copy(letterSpacing = (-0.03).em, textAlign = TextAlign.Center),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                Spacer(Modifier.width(44.dp))
            }
            val body = Modifier.weight(1f).fillMaxWidth()
            Column(
                (if (scrolls) body.verticalScroll(rememberScrollState()) else body)
                    .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                content(dismiss)
            }
        }
    }
}
