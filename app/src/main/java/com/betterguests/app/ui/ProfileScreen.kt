package com.betterguests.app.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.betterguests.app.R
import com.betterguests.app.data.Account
import com.betterguests.ui.BG
import com.betterguests.ui.BGAvatar
import com.betterguests.ui.BGAvatarSize
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGSegment
import com.betterguests.ui.BGSegmented
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val memberMonth = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

@Composable
fun ProfileScreen(
    account: Account,
    onSignOut: () -> Unit,
    onUnavailable: (String) -> Unit,
    onFindStay: () -> Unit,
    debugControls: @Composable () -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf("wishlists") }
    val context = LocalContext.current
    val since = runCatching { memberMonth.format(OffsetDateTime.parse(account.createdAt)) }.getOrDefault("")

    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = tabBarClearance),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().background(BG.colors.sunken).statusBarsPadding().height(104.dp))
            Column(
                Modifier.offset(y = (-48).dp).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val photo = account.photoUrl
                BGAvatar(
                    account.name,
                    size = BGAvatarSize.Lg,
                    label = account.name,
                    photo = photo?.let { { RemotePhoto(it, Modifier.fillMaxSize()) } },
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            account.name,
                            style = type(28.sp, weight = FontWeight.Medium).copy(letterSpacing = (-0.05).em),
                            modifier = Modifier.semantics { heading() },
                        )
                        if (account.verified) {
                            BGIcon(
                                BGGlyph.Verified,
                                Modifier.semantics { contentDescription = "ID verified" },
                                28.dp,
                                BG.colors.verifiedInk,
                            )
                        }
                    }
                    if (since.isNotEmpty()) Text("Member since $since", style = type(14.sp, BG.colors.ink2))
                }
                if (account.bio.isNotEmpty()) {
                    Text(account.bio, style = type(15.sp, lineHeight = 22.sp).copy(textAlign = TextAlign.Center))
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (account.work.isNotEmpty()) Fact(BGGlyph.House, account.work)
                    if (account.lives.isNotEmpty()) Fact(BGGlyph.Pin, "Lives in ${account.lives}")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BGButton(
                        "Edit profile",
                        { onUnavailable("Editing your profile isn't in the app yet.") },
                        variant = BGButtonVariant.Secondary,
                        size = BGButtonSize.Md,
                    )
                    BGButton(
                        "Share",
                        {
                            val send = Intent(Intent.ACTION_SEND)
                                .setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, "https://better-guests.com/users/${account.id}")
                            context.startActivity(Intent.createChooser(send, "Share profile"))
                        },
                        variant = BGButtonVariant.Secondary,
                        size = BGButtonSize.Md,
                    )
                }
                StubNote("Photo and profile changes aren't in the app yet.")
                BGSegmented(
                    listOf(
                        BGSegment("wishlists", "Wishlists"),
                        BGSegment("listings", "Listings"),
                        BGSegment("reviews", "Reviews"),
                    ),
                    tab,
                    { tab = it },
                    label = "Profile sections",
                )
                when (tab) {
                    "listings" -> EmptyState(
                        R.drawable.empty_house,
                        "Listings aren't here yet",
                        "Hosting isn't in the app yet.",
                    )
                    "reviews" -> EmptyState(
                        R.drawable.empty_guests,
                        "Reviews aren't here yet",
                        "Your reviews aren't in the app yet.",
                    )
                    else -> EmptyState(
                        R.drawable.empty_suitcase,
                        "Wishlists aren't here yet",
                        "Saving stays isn't in the app yet.",
                        actionLabel = "Find a stay",
                        onAction = onFindStay,
                    )
                }
                BGButton("Sign out", onSignOut, variant = BGButtonVariant.Ghost, size = BGButtonSize.Md)
                debugControls()
            }
        }
        StatusBarScrim(scroll.value > 0)
    }
}

@Composable
private fun Fact(glyph: BGGlyph, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        BGIcon(glyph)
        Text(text, style = type(15.sp))
    }
}
