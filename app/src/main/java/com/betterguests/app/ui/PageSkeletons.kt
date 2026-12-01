package com.betterguests.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.betterguests.ui.BG
import com.betterguests.ui.BGDivider
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGSkeleton

private const val BAR_SHARE_OF_LINE = 0.66f
private val panelShape = RoundedCornerShape(BGRadius.card)
private val actionShape = RoundedCornerShape(BGRadius.card)
private val smallPanelShape = RoundedCornerShape(BGRadius.card)

private fun Modifier.loading(label: String) = clearAndSetSemantics { contentDescription = label }

@Composable
private fun SkeletonText(line: Dp, width: Dp? = null, modifier: Modifier = Modifier) {
    Box(modifier.height(line), contentAlignment = Alignment.CenterStart) {
        val bar = if (width == null) Modifier.fillMaxWidth() else Modifier.width(width)
        BGSkeleton(bar.height(line * BAR_SHARE_OF_LINE), radius = 6.dp)
    }
}

@Composable
private fun SkeletonPill(height: Dp = 52.dp, width: Dp? = null, modifier: Modifier = Modifier) {
    val sized = if (width == null) modifier.fillMaxWidth() else modifier.width(width)
    BGSkeleton(sized.height(height), radius = BGRadius.pill)
}

@Composable
private fun Panel(
    gap: Dp = 10.dp,
    inset: Dp = 16.dp,
    shape: RoundedCornerShape = panelShape,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().liftedCard(shape).padding(inset),
        verticalArrangement = Arrangement.spacedBy(gap),
        content = content,
    )
}

@Composable
private fun RaisedPanel(gap: Dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().raisedPanel(actionShape).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(gap),
        content = content,
    )
}

@Composable
private fun SplitLine(label: Dp, value: Dp) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        SkeletonText(20.dp, label)
        SkeletonText(20.dp, value)
    }
}

@Composable
private fun PhotoRow(photo: Dp, content: @Composable ColumnScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().liftedCard(RoundedCornerShape(BGRadius.chip)).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BGSkeleton(Modifier.size(photo), radius = 14.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp), content = content)
    }
}

@Composable
fun TripListSkeleton() {
    Column(Modifier.loading("Loading trips"), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        repeat(3) {
            PhotoRow(88.dp) {
                SkeletonText(21.dp, 160.dp)
                SkeletonText(19.dp, 112.dp)
                SkeletonText(19.dp, 96.dp)
                SkeletonPill(22.dp, 88.dp, Modifier.padding(top = 5.dp))
            }
        }
    }
}

@Composable
fun TripDetailSkeleton() {
    Column(Modifier.loading("Loading your trip"), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PhotoRow(96.dp) {
            SkeletonText(22.dp, 150.dp)
            SkeletonText(19.dp, 110.dp)
            SkeletonText(19.dp, 96.dp)
        }
        Panel(gap = 24.dp, shape = actionShape) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SkeletonText(31.dp, 220.dp)
                SkeletonText(22.dp)
            }
            SkeletonPill(48.dp)
            BGDivider()
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SplitLine(160.dp, 64.dp)
                SplitLine(120.dp, 56.dp)
                SplitLine(88.dp, 72.dp)
            }
            BGDivider()
            SkeletonPill(48.dp)
        }
    }
}

@Composable
fun ReservationSkeleton() {
    Column(Modifier.loading("Loading reservation"), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            BGSkeleton(Modifier.size(56.dp), radius = BGRadius.pill)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SkeletonText(29.dp, 160.dp)
                SkeletonText(18.dp, 120.dp)
                SkeletonText(17.dp, 140.dp)
            }
        }
        RaisedPanel(gap = 12.dp) {
            SkeletonText(20.dp, 220.dp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(2) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        SkeletonText(17.dp, 64.dp)
                        SkeletonText(21.dp, 104.dp)
                        SkeletonText(16.dp, 88.dp)
                    }
                }
            }
        }
        RaisedPanel(gap = 10.dp) {
            SplitLine(160.dp, 64.dp)
            SplitLine(110.dp, 56.dp)
            BGDivider()
            SplitLine(64.dp, 72.dp)
        }
        SkeletonPill(56.dp)
    }
}

@Composable
fun HostRequestsSkeleton() {
    Column(Modifier.loading("Loading booking requests"), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column {
            SkeletonText(22.dp)
            SkeletonText(22.dp, 170.dp)
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 12.dp)
                    .restingPanel(actionShape)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SkeletonText(31.dp, 170.dp)
                SkeletonText(18.dp, 120.dp)
                SkeletonText(17.dp, 140.dp)
                SkeletonText(18.dp, 130.dp)
                SkeletonText(23.dp, 160.dp)
                SkeletonText(18.dp, 110.dp)
                Row(
                    Modifier.padding(top = 14.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    repeat(2) { SkeletonPill(48.dp, modifier = Modifier.weight(1f)) }
                }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    SkeletonText(17.dp, 220.dp)
                }
                SkeletonText(18.dp, 48.dp, Modifier.padding(start = 4.dp, top = 17.dp, bottom = 9.dp))
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(64.dp, 32.dp).forEach {
                        SkeletonText(20.dp, it, Modifier.padding(horizontal = 20.dp, vertical = 14.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun ConversationRowSkeleton() {
    Row(
        Modifier
            .fillMaxWidth()
            .background(BG.colors.card, smallPanelShape)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .loading("Loading messages"),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(64.dp)) { BGSkeleton(Modifier.size(56.dp), radius = 14.dp) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SkeletonText(20.dp, 130.dp)
            SkeletonText(17.dp, 170.dp)
            SkeletonText(17.dp, 110.dp)
            SkeletonText(20.dp, 200.dp)
        }
    }
}

@Composable
fun ThreadSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(16.dp).loading("Loading conversation"),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
    ) {
        listOf(
            Triple(220.dp, 56.dp, false),
            Triple(170.dp, 40.dp, true),
            Triple(140.dp, 40.dp, false),
            Triple(230.dp, 56.dp, true),
            Triple(180.dp, 40.dp, false),
        ).forEach { (width, height, mine) ->
            BGSkeleton(
                Modifier.align(if (mine) Alignment.End else Alignment.Start).size(width, height),
                radius = 18.dp,
            )
        }
    }
}

@Composable
fun HostingSkeleton(gutter: Dp) {
    Column(Modifier.loading("Loading hosting"), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Strip(gutter, 12.dp) {
                repeat(5) {
                    Column(
                        Modifier.width(80.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        BGSkeleton(Modifier.size(76.dp), radius = 22.dp)
                        SkeletonText(16.dp, 56.dp)
                    }
                }
            }
            SkeletonText(32.dp, 112.dp, Modifier.padding(horizontal = gutter))
        }
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SkeletonText(24.dp, 150.dp, Modifier.padding(horizontal = gutter))
            Strip(gutter, 8.dp) {
                repeat(7) { BGSkeleton(Modifier.size(48.dp, 72.dp), radius = BGRadius.input) }
            }
            Box(Modifier.padding(horizontal = gutter)) {
                Panel(gap = 4.dp, shape = smallPanelShape) {
                    SkeletonText(21.dp, 130.dp)
                    SkeletonText(19.dp, 100.dp)
                    SkeletonText(17.dp, 180.dp)
                }
            }
        }
    }
}

@Composable
private fun Strip(gutter: Dp, gap: Dp, content: @Composable () -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState(), enabled = false).padding(horizontal = gutter),
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) { content() }
}

@Composable
fun HostListingsSkeleton(gutter: Dp) {
    Box(Modifier.loading("Loading listings")) {
        Strip(gutter, 12.dp) {
            repeat(2) {
                Column(Modifier.width(220.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BGSkeleton(Modifier.fillMaxWidth().aspectRatio(20f / 19f), radius = BGRadius.photo)
                    SkeletonText(18.dp, 150.dp)
                    SkeletonText(17.dp, 110.dp)
                }
            }
        }
    }
}

@Composable
fun BookingSkeleton() {
    Column(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp).loading("Loading booking"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Panel(gap = 14.dp, shape = actionShape) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                BGSkeleton(Modifier.size(88.dp), radius = 16.dp)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    SkeletonText(21.dp, 150.dp)
                    SkeletonText(17.dp, 110.dp)
                }
            }
            BGDivider()
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SkeletonText(20.dp, 110.dp)
                SkeletonText(19.dp)
                SkeletonText(19.dp)
                SkeletonText(19.dp, 200.dp)
            }
            repeat(2) {
                BGDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SkeletonText(20.dp, 64.dp)
                        SkeletonText(19.dp, 96.dp)
                    }
                    SkeletonPill(40.dp, 92.dp)
                }
            }
        }
        Panel(gap = 14.dp, shape = actionShape) {
            SkeletonText(21.dp, 120.dp)
            SkeletonText(19.dp, 220.dp)
        }
    }
}

@Composable
fun PriceSkeleton() {
    Column(Modifier.loading("Getting your price"), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SplitLine(150.dp, 64.dp)
        SplitLine(96.dp, 56.dp)
        BGDivider()
        SplitLine(80.dp, 72.dp)
    }
}

@Composable
fun StayDetailSkeleton(galleryRatio: Float, sheetOverlap: Dp) {
    Column(Modifier.fillMaxSize().loading("Loading this stay")) {
        Column(Modifier.weight(1f).clip(RoundedCornerShape(0.dp))) {
            BGSkeleton(Modifier.fillMaxWidth().aspectRatio(galleryRatio), radius = 0.dp)
            val sheet = RoundedCornerShape(topStart = BGRadius.sheet, topEnd = BGRadius.sheet)
            Column(
                Modifier
                    .offset(y = -sheetOverlap)
                    .fillMaxWidth()
                    .background(BG.colors.ground, sheet)
                    .padding(start = 16.dp, end = 16.dp, top = 28.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SkeletonText(36.dp, 230.dp)
                    SkeletonText(20.dp, 180.dp)
                    SkeletonText(20.dp, 200.dp)
                }
                repeat(2) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        BGSkeleton(Modifier.size(48.dp), radius = BGRadius.pill)
                        Column {
                            SkeletonText(20.dp, 150.dp)
                            SkeletonText(19.dp, 200.dp)
                        }
                    }
                    BGDivider()
                }
            }
        }
        BGDivider()
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SkeletonText(22.dp, 110.dp)
            SkeletonPill(48.dp, 150.dp)
        }
    }
}

@Composable
fun ProfileSectionsSkeleton() {
    Column(Modifier.loading("Loading your profile"), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SkeletonText(26.dp, 180.dp, Modifier.padding(horizontal = 20.dp))
        Strip(20.dp, 12.dp) {
            repeat(2) {
                Column(
                    Modifier.width(280.dp).liftedCard(panelShape).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        BGSkeleton(Modifier.size(44.dp), radius = BGRadius.pill)
                        Column {
                            SkeletonText(20.dp, 110.dp)
                            SkeletonText(17.dp, 130.dp)
                        }
                    }
                    Column {
                        SkeletonText(22.dp)
                        SkeletonText(22.dp, 180.dp)
                    }
                }
            }
        }
    }
}
