package com.betterguests.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betterguests.ui.BG
import com.betterguests.ui.BGAvatar
import com.betterguests.ui.BGAvatarSize
import com.betterguests.ui.BGBanner
import com.betterguests.ui.BGBannerTone
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGCheckbox
import com.betterguests.ui.BGBrandLoader
import com.betterguests.ui.BGCelebration
import com.betterguests.ui.BGCelebrationLayer
import com.betterguests.ui.BGOtpInput
import com.betterguests.ui.BGProvider
import com.betterguests.ui.BGSocialButton
import com.betterguests.ui.BGTaskRow
import com.betterguests.ui.BGTaskStatus
import com.betterguests.ui.rememberBGCelebrationState
import com.betterguests.ui.BGCloseButton
import com.betterguests.ui.BGCloseSize
import com.betterguests.ui.BGCloseTone
import com.betterguests.ui.BGDivider
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGListingCard
import com.betterguests.ui.BGRow
import com.betterguests.ui.BGRowSkeleton
import com.betterguests.ui.BGRowTone
import com.betterguests.ui.BGSegment
import com.betterguests.ui.BGSegmented
import com.betterguests.ui.BGStayRow
import com.betterguests.ui.BGStayTile
import com.betterguests.ui.BGTextField
import com.betterguests.ui.BGTheme
import com.betterguests.ui.BGToggle
import com.betterguests.ui.BGTopBar

private data class SampleStay(
    val title: String,
    val meta: String,
    val price: String,
    val rating: Double?,
    val reviews: Int,
)

private val sampleStays = listOf(
    SampleStay("Emerald Escape", "West Sedona", "$386", 5.0, 128),
    SampleStay("Quiet loft by the river", "Knoxville", "$112", 4.8, 34),
    SampleStay("Cedar cabin", "Gatlinburg", "$204", null, 0),
    SampleStay("Corner house", "Asheville", "$158", 4.9, 61),
)

private val skies = listOf(
    listOf(Color(0xFF9DB7C4), Color(0xFFE5C9A3), Color(0xFF7A5C42)),
    listOf(Color(0xFFB9C9A8), Color(0xFF6F8761), Color(0xFF3F4A35)),
    listOf(Color(0xFFF0C7A0), Color(0xFFC0714A), Color(0xFF52342A)),
    listOf(Color(0xFFC7C3D6), Color(0xFF8B83A6), Color(0xFF403A55)),
)

@Composable
private fun SamplePhoto(seed: Int) {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(skies[seed % skies.size]))
    }
}

@Composable
fun ComponentGallery() {
    BGTheme {
        val insets = WindowInsets.safeDrawing.asPaddingValues()
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(BG.colors.ground)
                .padding(top = insets.calculateTopPadding())
                .clipToBounds()
                .imePadding(),
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = insets.calculateBottomPadding() + 40.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            item { Additions() }
            item { TopBars() }
            item { Buttons() }
            item { Fields() }
            item { Selection() }
            item { ListingCards() }
            item { StayRows() }
            item { Rows() }
            item { Banners() }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(title)
        content()
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        title,
        style = TextStyle(
            fontFamily = BG.fonts.sans,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = BG.colors.ink3,
        ),
    )
}

@Composable
private fun TopBars() {
    Column(Modifier.padding(horizontal = 16.dp)) {
        BGTopBar(title = "Components", heading = true, actionLabel = "Done", onAction = {})
        BGTopBar(title = "A very long listing title that truncates", onBack = {})
        BGTopBar(title = "Edit dates", onBack = {}, close = true)
    }
}

@Composable
private fun Buttons() {
    Section("Buttons") {
        BGButton("Request to book", onClick = {}, fullWidth = true)
        BGButton("Pay $1,480", onClick = {}, variant = BGButtonVariant.Accent, fullWidth = true)
        BGButton("Message host", onClick = {}, variant = BGButtonVariant.Secondary, fullWidth = true)
        BGButton("Cancel booking", onClick = {}, variant = BGButtonVariant.Danger, fullWidth = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BGButton("Remove", onClick = {}, variant = BGButtonVariant.DangerSoft, size = BGButtonSize.Md)
            BGButton("Deny", onClick = {}, variant = BGButtonVariant.Deny, size = BGButtonSize.Md)
            BGButton("Done", onClick = {}, variant = BGButtonVariant.Dark, size = BGButtonSize.Md)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BGButton("Back", onClick = {}, variant = BGButtonVariant.Ghost, size = BGButtonSize.Md)
            BGButton("Task policy", onClick = {}, variant = BGButtonVariant.Link, size = BGButtonSize.Md)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BGButton("Booking", onClick = {}, size = BGButtonSize.Md, loading = true)
            BGButton("Off", onClick = {}, size = BGButtonSize.Sm, enabled = false)
            BGButton(
                "Next",
                onClick = {},
                variant = BGButtonVariant.Secondary,
                size = BGButtonSize.Sm,
                trailingIcon = { BGIcon(BGGlyph.ChevronRight, size = 16.dp) },
            )
        }
    }
}

@Composable
private fun Fields() {
    var email by rememberSaveable { mutableStateOf("maya@example.com") }
    var password by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("SUMMER20") }
    Section("Text fields") {
        BGTextField(email, { email = it }, label = "Email", helper = "We send your confirmation here.")
        BGTextField(password, { password = it }, label = "Password", isPassword = true)
        BGTextField(code, { code = it }, label = "Promo code", error = "That code expired on Oct 31.")
    }
}

@Composable
private fun Selection() {
    var tab by rememberSaveable { mutableStateOf("upcoming") }
    var instant by rememberSaveable { mutableStateOf(true) }
    var quiet by rememberSaveable { mutableStateOf(false) }
    var agreed by rememberSaveable { mutableStateOf(true) }
    var news by rememberSaveable { mutableStateOf(false) }
    Section("Selection") {
        BGSegmented(
            options = listOf(
                BGSegment("upcoming", "Upcoming", count = 2),
                BGSegment("past", "Past"),
                BGSegment("cancelled", "Cancelled", enabled = false),
            ),
            value = tab,
            onValueChange = { tab = it },
            label = "Trips",
        )
        Column {
            BGToggle("Instant booking", instant, { instant = it }, sub = "Guests book without asking")
            BGToggle("Quiet hours", quiet, { quiet = it })
        }
        BGCheckbox(agreed, { agreed = it }) { Text("I agree to the house rules.") }
        BGCheckbox(news, { news = it }) { Text("Send me offers.") }
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BGCloseButton({})
            BGCloseButton({}, tone = BGCloseTone.Bare)
            Box(Modifier.background(Color(0xFF1F1B16)).padding(8.dp)) {
                BGCloseButton({}, tone = BGCloseTone.OnDark)
            }
            BGCloseButton({}, size = BGCloseSize.Sm)
        }
        BGDivider(label = "or")
        BGDivider()
    }
}

@Composable
private fun ListingCards() {
    var saved by rememberSaveable { mutableStateOf(true) }
    Section("Listing cards") {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BGListingCard(
                title = "Emerald Escape",
                onClick = {},
                modifier = Modifier.weight(1f),
                photoCount = 3,
                photo = { SamplePhoto(it) },
                meta = "West Sedona · 3 beds",
                rating = 5.0,
                reviewCount = 128,
                price = "$386",
                was = "$465",
                saving = "17% off",
                verified = true,
                isFavorite = saved,
                onFavoriteToggle = { saved = !saved },
            )
            BGListingCard(
                title = "Quiet loft near the old town",
                onClick = {},
                modifier = Modifier.weight(1f),
                meta = "Knoxville · 1 bed",
                price = "$112",
                isNew = true,
                onFavoriteToggle = {},
            )
        }
    }
}

@Composable
private fun StayRows() {
    var saved by rememberSaveable { mutableStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Box(Modifier.padding(horizontal = 16.dp)) { SectionTitle("Stay rows and skeletons") }
        BGStayRow(title = "Stays in the mountains", onSeeAll = {}) { width ->
            items(sampleStays.size) { index ->
                val stay = sampleStays[index]
                BGStayTile(
                    title = stay.title,
                    onClick = {},
                    modifier = Modifier.width(width),
                    photoCount = 1,
                    photo = { SamplePhoto(index) },
                    meta = stay.meta,
                    price = stay.price,
                    rating = stay.rating,
                    reviewCount = stay.reviews,
                    isNew = stay.reviews == 0,
                    saving = if (index == 0) "Save $79" else null,
                    isFavorite = saved == index,
                    onFavoriteToggle = { saved = if (saved == index) -1 else index },
                )
            }
        }
        BGRowSkeleton(count = 4)
    }
}

@Composable
private fun Rows() {
    Section("Avatars and rows") {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BGAvatar("Maya", size = BGAvatarSize.Sm)
            BGAvatar("Jordan")
            BGAvatar("Priya", size = BGAvatarSize.Lg)
            BGAvatar("Sam", photo = { SamplePhoto(2) })
        }
        Column {
            BGRow("Payment", sub = "Visa ending 4242", value = "$1,480", onClick = {})
            BGRow("Cash back", value = "$150", tone = BGRowTone.Green)
            BGRow("Service fee", value = "$0", tone = BGRowTone.Muted)
            BGRow("Total", value = "$1,330", tone = BGRowTone.Serif)
            BGRow(
                "Help",
                onClick = {},
                enabled = false,
                leading = { BGIcon(BGGlyph.Info) },
            )
        }
    }
}

@Composable
private fun Banners() {
    Section("Banners") {
        BGBanner(title = "Check-in is at 3 pm", message = "Your entry details arrive the day before.")
        BGBanner(tone = BGBannerTone.Error, title = "Payment did not go through", message = "Try another card.")
        BGBanner(tone = BGBannerTone.Success, message = "Your ID is verified.")
    }
}

@Composable
private fun Additions() {
    var code by rememberSaveable { mutableStateOf("482") }
    val celebrations = rememberBGCelebrationState()
    Section("Sign in, tasks and celebrations") {
        Column {
            BGProvider.entries.forEach { provider ->
                BGSocialButton(provider, onClick = {}, modifier = Modifier.padding(bottom = 8.dp))
            }
        }
        BGOtpInput(code, { code = it })
        BGOtpInput("123456", {}, label = "Wrong code", error = "That code is not right.")
        Column {
            BGTaskStatus.entries.forEach { status ->
                BGTaskRow("Wipe the counters", "$10", status = status, onClick = {})
            }
        }
        BGBrandLoader(Modifier.fillMaxWidth().padding(vertical = 16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BGCelebration.entries.forEach { kind ->
                BGButton(kind.name, onClick = { celebrations.play(kind) }, variant = BGButtonVariant.Secondary, size = BGButtonSize.Sm)
            }
        }
        BGCelebrationLayer(celebrations, Modifier.fillMaxWidth().height(240.dp).clipToBounds())
    }
}
