package com.betterguests.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.R
import com.betterguests.app.data.Stay
import com.betterguests.app.data.Wishlist
import com.betterguests.app.data.WishlistStore
import com.betterguests.app.data.wishlistCollage
import com.betterguests.ui.BG
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGSkeleton
import com.betterguests.ui.BGTopBar

private const val SKELETON_COUNT = 4
private val gutter = 16.dp
private val cardGap = 16.dp

@Composable
fun WishlistsScreen(
    store: WishlistStore,
    stays: Load<List<Stay>>,
    notices: NoticeState,
    onBack: () -> Unit,
    onOpenList: (String) -> Unit,
    onFindStay: () -> Unit,
) {
    LaunchedEffect(store) { store.load() }
    val state by store.state.collectAsStateWithLifecycle()
    val photos = (stays as? Load.Ready)?.value.orEmpty().coverPhotos()
    var menuFor by rememberSaveable { mutableStateOf<String?>(null) }
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(top = 8.dp, bottom = tabBarClearance),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BGTopBar(Modifier.padding(horizontal = gutter), title = "Wishlists", heading = true, onBack = onBack)
        when {
            state.failed && !state.loaded -> EmptyState(
                R.drawable.empty_lantern,
                "Wishlists didn’t load",
                "Check your connection.",
                actionLabel = "Try again",
                onAction = store::refresh,
            )
            !state.loaded -> WishlistGridSkeleton()
            state.items.isEmpty() -> EmptyState(
                R.drawable.empty_oak_leaf,
                "No wishlists yet",
                actionLabel = "Find a stay",
                onAction = onFindStay,
            )
            else -> WishlistGrid(
                state.items,
                photos,
                onOpen = onOpenList,
                onMenu = { menuFor = it },
                onCreate = { creating = true },
            )
        }
    }

    menuFor?.let { listId ->
        val list = state.list(listId)
        if (list == null) {
            menuFor = null
        } else {
            WishlistOptionsSheet(
                list.name,
                onRename = { renaming = listId },
                onDelete = { deleting = listId },
                onClose = { menuFor = null },
            )
        }
    }
    renaming?.let { listId ->
        val list = state.list(listId)
        if (list == null) {
            renaming = null
        } else {
            RenameWishlistSheet(list.name, { store.rename(listId, it) }, onClose = { renaming = null })
        }
    }
    if (creating) {
        CreateWishlistSheet({ store.create(it) != null }, onClose = { creating = false })
    }
    deleting?.let { listId ->
        DeleteWishlistConfirm(
            onCancel = { deleting = null },
            onConfirm = {
                val list = state.list(listId)
                val image = list?.let { wishlistCollage(it.stayIds, photos).firstOrNull() }
                val undo = store.delete(listId)
                notices.show(Notice(WISHLIST_DELETED_MESSAGE, image, actionLabel = UNDO_LABEL, onAction = undo))
                deleting = null
            },
        )
    }
}

const val WISHLIST_DELETED_MESSAGE = "Wishlist deleted"

@Composable
private fun WishlistGrid(
    lists: List<Wishlist>,
    photos: Map<String, String?>,
    onOpen: (String) -> Unit,
    onMenu: (String) -> Unit,
    onCreate: () -> Unit,
) {
    val cells: List<Wishlist?> = lists + listOf(null)
    Column(
        Modifier.padding(horizontal = gutter),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        cells.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(cardGap)) {
                pair.forEach { list ->
                    if (list == null) {
                        CreateWishlistCard(Modifier.weight(1f), onCreate)
                    } else {
                        WishlistCard(list, photos, Modifier.weight(1f), { onOpen(list.id) }, { onMenu(list.id) })
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun WishlistCard(
    list: Wishlist,
    photos: Map<String, String?>,
    modifier: Modifier,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
) {
    Box(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = "Open ${list.name}", onClick = onOpen),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            WishlistCover(wishlistCollage(list.stayIds, photos), Modifier.fillMaxWidth().aspectRatio(1f))
            Text(
                list.name,
                style = type(16.sp, weight = FontWeight.SemiBold, lineHeight = 20.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(savedCountLabel(list.stays.size), style = type(14.sp, BG.colors.ink2))
        }
        MoreButton("Options for ${list.name}", onMenu, Modifier.align(Alignment.TopEnd).padding(4.dp), onPhoto = true)
    }
}

@Composable
private fun CreateWishlistCard(modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(BGRadius.photo)
    Column(
        modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(BG.colors.sunken)
            .clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) {
        BGIcon(BGGlyph.Plus, size = 30.dp)
        Text("Create wishlist", style = type(14.sp, weight = FontWeight.Medium))
    }
}

@Composable
fun WishlistGridSkeleton() {
    Column(Modifier.padding(horizontal = gutter), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        List(SKELETON_COUNT) { it }.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(cardGap)) {
                pair.forEach { BGSkeleton(Modifier.weight(1f).aspectRatio(1f), radius = BGRadius.photo) }
            }
        }
    }
}
