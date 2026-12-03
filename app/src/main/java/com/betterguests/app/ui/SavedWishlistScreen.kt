package com.betterguests.app.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.R
import com.betterguests.app.data.Stay
import com.betterguests.app.data.Wishlist
import com.betterguests.app.data.WishlistStore
import com.betterguests.ui.BG
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGListingCardSkeleton
import com.betterguests.ui.BGStayTile
import com.betterguests.ui.BGTopBar

private const val PENDING_SKELETONS = 4
private val gutter = 16.dp

@Composable
fun SavedWishlistScreen(
    store: WishlistStore,
    listId: String,
    stays: Load<List<Stay>>,
    onRetryStays: () -> Unit,
    notices: NoticeState,
    onBack: () -> Unit,
    onOpenStay: (String) -> Unit,
    onFindStay: () -> Unit,
) {
    LaunchedEffect(store) { store.load() }
    val state by store.state.collectAsStateWithLifecycle()
    val list = state.list(listId)
    var leaving by remember { mutableStateOf(false) }
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val missing = state.loaded && list == null

    LaunchedEffect(missing) {
        if (missing && !leaving) {
            leaving = true
            onBack()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(top = 8.dp, bottom = tabBarClearance),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (list == null) {
            BGTopBar(Modifier.padding(horizontal = gutter), onBack = onBack)
            if (state.failed && !state.loaded) {
                EmptyState(
                    R.drawable.empty_lantern,
                    "Wishlist didn’t load",
                    "Check your connection.",
                    actionLabel = "Try again",
                    onAction = store::refresh,
                )
            } else {
                StaySkeletons(PENDING_SKELETONS)
            }
        } else {
            SavedHeader(list, stays.titles(), onBack, onMore = { menuOpen = true })
            SavedStays(list, stays, onRetryStays, onOpenStay, onFindStay) { stay ->
                val undo = store.remove(list.id, stay.id)
                notices.show(
                    Notice("Removed from ${list.name}", stay.cardPhotos.firstOrNull(), actionLabel = UNDO_LABEL, onAction = undo),
                )
            }
        }
    }

    if (list != null && menuOpen) {
        WishlistOptionsSheet(
            list.name,
            onRename = { renaming = true },
            onDelete = { deleting = true },
            onClose = { menuOpen = false },
        )
    }
    if (list != null && renaming) {
        RenameWishlistSheet(list.name, { store.rename(list.id, it) }, onClose = { renaming = false })
    }
    if (list != null && deleting) {
        DeleteWishlistConfirm(
            onCancel = { deleting = false },
            onConfirm = {
                val photos = (stays as? Load.Ready)?.value.orEmpty().coverPhotos()
                val image = list.stayIds.firstNotNullOfOrNull { photos[it] }
                leaving = true
                deleting = false
                val undo = store.delete(list.id)
                notices.show(Notice("Deleted ${list.name}", image, actionLabel = UNDO_LABEL, onAction = undo))
                onBack()
            },
        )
    }
}

private fun Load<List<Stay>>.titles(): Map<String, String> =
    (this as? Load.Ready)?.value.orEmpty().associate { it.id to it.title }

@Composable
private fun SavedHeader(list: Wishlist, titles: Map<String, String>, onBack: () -> Unit, onMore: () -> Unit) {
    val context = LocalContext.current
    Row(
        Modifier.padding(horizontal = gutter),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        BGTopBar(Modifier.weight(1f), title = list.name, heading = true, onBack = onBack)
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(BG.colors.sunken)
                .clickable(role = Role.Button) {
                    val send = Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, list.name)
                        .putExtra(Intent.EXTRA_TEXT, shareText(list, titles))
                    context.startActivity(Intent.createChooser(send, "Share wishlist"))
                }
                .semantics { contentDescription = "Share wishlist" },
            contentAlignment = Alignment.Center,
        ) {
            BGIcon(BGGlyph.Share)
        }
        MoreButton("Wishlist options", onMore)
    }
}

private fun shareText(list: Wishlist, titles: Map<String, String>): String =
    (listOf(list.name) + list.stayIds.map { id -> "${titles[id] ?: "Stay"}: $LISTING_LINK$id" })
        .joinToString("\n")

@Composable
private fun SavedStays(
    list: Wishlist,
    load: Load<List<Stay>>,
    onRetry: () -> Unit,
    onOpenStay: (String) -> Unit,
    onFindStay: () -> Unit,
    onUnsave: (Stay) -> Unit,
) {
    when (load) {
        Load.Loading -> if (list.stays.isEmpty()) NothingSaved(onFindStay) else StaySkeletons(minOf(PENDING_SKELETONS, list.stays.size))
        Load.Failed -> EmptyState(
            R.drawable.empty_lantern,
            "Stays didn’t load",
            "Check your connection.",
            actionLabel = "Try again",
            onAction = onRetry,
        )
        is Load.Ready -> {
            val byId = load.value.associateBy(Stay::id)
            val shown = list.stayIds.mapNotNull(byId::get)
            if (shown.isEmpty()) {
                NothingSaved(onFindStay)
            } else {
                Column(Modifier.padding(horizontal = gutter), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    shown.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            pair.forEach { stay ->
                                BGStayTile(
                                    title = stay.title,
                                    onClick = { onOpenStay(stay.id) },
                                    modifier = Modifier.weight(1f),
                                    meta = stay.bedsLabel,
                                    price = stay.tilePrice,
                                    discount = guestDiscountLabel(stay.id),
                                    rating = stay.rating,
                                    reviewCount = stay.reviewCount,
                                    isNew = stay.isNew(),
                                    badge = stay.badge,
                                    isFavorite = true,
                                    onFavoriteToggle = { onUnsave(stay) },
                                    photoCount = minOf(stay.cardPhotos.size, 1),
                                    photo = { RemotePhoto(stay.cardPhotos.getOrNull(it), Modifier.fillMaxSize()) },
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NothingSaved(onFindStay: () -> Unit) {
    EmptyState(R.drawable.empty_oak_leaf, "Nothing saved here yet", actionLabel = "Find a stay", onAction = onFindStay)
}

@Composable
private fun StaySkeletons(count: Int) {
    Column(Modifier.padding(horizontal = gutter), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        List(count) { it }.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                pair.forEach { BGListingCardSkeleton(Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
