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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.betterguests.app.data.Photo
import com.betterguests.app.data.photoRows
import com.betterguests.ui.BG
import com.betterguests.ui.BGCloseButton
import com.betterguests.ui.BGCloseTone
import com.betterguests.ui.BGRadius
import kotlinx.coroutines.launch

private const val SECTION_TITLE = "Photos"
private const val TILE_RATIO = 4f / 3f
private const val PHOTO_RATIO = 3f / 2f
private val viewerGround = Color(0xFF0F0D0B)
private val viewerInk = Color(0xFFFAF8F3)

@Composable
fun PhotoTourSheet(name: String, photos: List<Photo>, onOpen: (Int) -> Unit, onClose: () -> Unit) {
    val section = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    ListingSheet("Photo tour", onClose) {
        if (photos.isEmpty()) {
            ListingNote("No photos yet")
        } else {
            Column(
                Modifier.width(100.dp).clickable(role = Role.Button) { scope.launch { section.bringIntoView() } },
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                RemotePhoto(
                    photos.first().cardUrl,
                    Modifier.fillMaxWidth().aspectRatio(TILE_RATIO).clip(RoundedCornerShape(BGRadius.chip)),
                )
                Text(
                    SECTION_TITLE,
                    style = type(14.sp, weight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(photoCount(photos.size), style = type(12.sp, BG.colors.ink2))
            }
            Column(
                Modifier.padding(top = 16.dp).bringIntoViewRequester(section),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    SECTION_TITLE,
                    style = type(28.sp, weight = FontWeight.Medium).copy(letterSpacing = (-0.06).em),
                )
                photoRows(photos.size).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        row.forEach { index ->
                            RemotePhoto(
                                photos[index].url,
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(PHOTO_RATIO)
                                    .clip(RoundedCornerShape(BGRadius.photo))
                                    .clickable(role = Role.Button) { onOpen(index) }
                                    .semantics { contentDescription = "Open photo ${index + 1} of ${photos.size}" },
                                "$name photo ${index + 1}",
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun photoCount(count: Int): String = "$count ${if (count == 1) "photo" else "photos"}"

@Composable
fun PhotoViewer(name: String, photos: List<Photo>, start: Int, onClose: () -> Unit) {
    if (photos.isEmpty()) return
    val pager = rememberPagerState(start.coerceIn(0, photos.lastIndex)) { photos.size }
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(viewerGround).statusBarsPadding().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BGCloseButton(onClose, label = "Close photo viewer", tone = BGCloseTone.OnDark)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(SECTION_TITLE, style = type(14.sp, viewerInk, FontWeight.SemiBold))
                    Text("${pager.currentPage + 1} / ${photos.size}", style = type(13.sp, viewerInk.copy(alpha = 0.7f)))
                }
                Spacer(Modifier.width(44.dp))
            }
            HorizontalPager(pager, Modifier.weight(1f).padding(bottom = 24.dp)) { index ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    AsyncImage(
                        photos[index].url,
                        photos[index].alt.ifEmpty { "$name photo ${index + 1}" },
                        Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                }
            }
        }
    }
}
