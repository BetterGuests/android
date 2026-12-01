package com.betterguests.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.betterguests.app.data.ListingReviews
import com.betterguests.app.data.RatingShare
import com.betterguests.app.data.Review
import com.betterguests.app.data.ReviewCategory
import com.betterguests.app.data.ListingReviewSummary
import com.betterguests.app.data.Stay
import com.betterguests.app.data.noReviews
import com.betterguests.app.data.percentOf
import com.betterguests.app.data.ratingSpread
import com.betterguests.ui.BG
import com.betterguests.ui.BGAvatar
import com.betterguests.ui.BGAvatarSize
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGDivider
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGSkeleton
import com.betterguests.ui.bgNewsreader
import java.util.Locale

private const val VISIBLE_REVIEWS = 6
private const val CLIPPED_LINES = 3
private const val CATEGORIES_PER_ROW = 3

@Composable
fun ReviewsSection(
    stay: Stay,
    load: Load<ListingReviews>,
    summary: ListingReviewSummary?,
    modifier: Modifier = Modifier,
) {
    var showsAll by remember { mutableStateOf(false) }
    val reviews = (load as? Load.Ready)?.value ?: noReviews
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        if (stay.hasRating) {
            RatingHero(stay)
            RatingBreakdown(stay, reviews)
        } else {
            ListingHeading("Reviews")
        }
        if (summary != null && summary.summary.isNotEmpty()) SummaryCard(summary)
        if (load == Load.Loading) {
            BGSkeleton(
                Modifier.fillMaxWidth().height(120.dp).semantics { contentDescription = "Loading reviews" },
                radius = BGRadius.input,
            )
        } else if (reviews.reviews.isEmpty()) {
            ListingNote(
                if (stay.hasRating) "Reviews didn’t load. Reopen this stay."
                else "No reviews yet",
            )
        } else {
            reviews.reviews.take(VISIBLE_REVIEWS).forEach { ReviewCard(it, clipped = true) { showsAll = true } }
            if (reviews.reviews.size > VISIBLE_REVIEWS) {
                BGButton(
                    "Show all ${reviews.reviews.size} reviews",
                    { showsAll = true },
                    variant = BGButtonVariant.Secondary,
                    size = BGButtonSize.Md,
                    fullWidth = true,
                )
            }
        }
    }
    if (showsAll) {
        ListingSheet("Reviews", { showsAll = false }) {
            reviews.reviews.forEachIndexed { index, review ->
                if (index > 0) BGDivider()
                ReviewCard(review, clipped = false) {}
            }
        }
    }
}

@Composable
private fun RatingHero(stay: Stay) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Laurels(height = 112.dp, gap = 20.dp) {
            Text(
                ratingScore(stay),
                style = type(72.sp, lineHeight = 76.sp)
                    .copy(fontFamily = bgNewsreader(72f), letterSpacing = (-0.04).em, fontFeatureSettings = "tnum"),
            )
        }
        Text(stay.badge ?: "Guest rating", style = type(22.sp, weight = FontWeight.SemiBold))
        Text(
            "${stay.reviewCount} ${if (stay.reviewCount == 1) "review" else "reviews"}",
            style = type(16.sp, BG.colors.ink2),
        )
    }
}

@Composable
private fun RatingBreakdown(stay: Stay, reviews: ListingReviews) {
    val spread = ratingSpread(reviews.reviews, stay.reviewCount)
    val rated = ReviewCategory.entries.mapNotNull { category -> reviews.categories[category]?.let { category to it } }
    if (spread.isEmpty() && rated.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (spread.isNotEmpty()) Spread(spread)
        rated.chunked(CATEGORIES_PER_ROW).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                row.forEachIndexed { index, (category, score) ->
                    if (index > 0) VerticalRule()
                    CategoryScore(category, score, Modifier.weight(1f).fillMaxHeight())
                }
                repeat(CATEGORIES_PER_ROW - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        BGDivider()
    }
}

@Composable
private fun Spread(rows: List<RatingShare>) {
    Column(Modifier.widthIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Overall rating", style = type(14.sp, weight = FontWeight.Medium), modifier = Modifier.padding(bottom = 4.dp))
        rows.forEach { row ->
            Row(
                Modifier.clearAndSetSemantics {
                    contentDescription = "${row.stars} stars: ${percentOf(row.share)}%"
                },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${row.stars}", style = type(11.sp, BG.colors.ink2))
                Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(BG.colors.clear)) {
                    Box(Modifier.fillMaxWidth(row.share).fillMaxHeight().background(BG.colors.ink, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun CategoryScore(category: ReviewCategory, score: Double, modifier: Modifier) {
    Column(
        modifier.padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            category.label,
            style = type(13.sp, weight = FontWeight.Medium).copy(textAlign = TextAlign.Center),
        )
        Text(String.format(Locale.US, "%.1f", score), style = type(15.sp, weight = FontWeight.SemiBold))
        Box(Modifier.padding(top = 10.dp)) { CategoryIcon(category) }
    }
}

@Composable
private fun CategoryIcon(category: ReviewCategory) {
    val size = 28.dp
    when (category) {
        ReviewCategory.Value -> BGIcon(BGGlyph.Coin, size = size)
        ReviewCategory.Cleanliness -> BGIcon(BGGlyph.Sun, size = size)
        ReviewCategory.Accuracy -> BGIcon(BGGlyph.Check, size = size)
        ReviewCategory.CheckIn -> PathIcon(ListingPaths.KEY, size = size)
        ReviewCategory.Communication -> BGIcon(BGGlyph.Chat, size = size)
        ReviewCategory.Location -> BGIcon(BGGlyph.Pin, size = size)
    }
}

@Composable
private fun SummaryCard(summary: ListingReviewSummary) {
    val shape = RoundedCornerShape(BGRadius.card)
    Column(
        Modifier
            .fillMaxWidth()
            .background(BG.colors.sunken, shape)
            .border(1.dp, BG.colors.hairline, shape)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(summary.label, style = type(12.sp, BG.colors.ink2, FontWeight.SemiBold), modifier = Modifier.weight(1f))
            if (summary.updated.isNotEmpty()) Text(summary.updated, style = type(12.sp, BG.colors.ink3))
        }
        Text(summary.summary, style = type(14.sp, lineHeight = 21.sp))
    }
}

@Composable
private fun ReviewCard(review: Review, clipped: Boolean, onMore: () -> Unit) {
    var overflows by remember(review.id) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            BGAvatar(review.author, size = BGAvatarSize.Sm)
            Column {
                Text(review.author, style = type(15.sp, weight = FontWeight.SemiBold))
                ListingNote(review.month)
            }
        }
        ReviewStars(review.rating)
        Text(
            review.comment,
            style = type(15.sp, lineHeight = 22.sp),
            maxLines = if (clipped) CLIPPED_LINES else Int.MAX_VALUE,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { overflows = clipped && it.hasVisualOverflow },
        )
        if (overflows) {
            Text(
                "Show more",
                style = type(15.sp, weight = FontWeight.Medium).copy(textDecoration = TextDecoration.Underline),
                modifier = Modifier.clickable(role = Role.Button, onClick = onMore).padding(vertical = 6.dp),
            )
        }
    }
}

fun ratingScore(stay: Stay): String = String.format(Locale.US, "%.1f", minOf(5.0, stay.rating ?: 0.0))
