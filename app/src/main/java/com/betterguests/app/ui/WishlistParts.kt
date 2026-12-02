package com.betterguests.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betterguests.app.data.WISHLIST_NAME_MAX
import com.betterguests.app.data.cleanWishlistName
import com.betterguests.app.data.COVER_COLLAGE_MIN_PHOTOS
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGCloseButton
import com.betterguests.ui.BGDivider
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGTextField
import kotlinx.coroutines.launch

private const val PENCIL = "M4 20l1-4L16 5l3 3L8 19zM14 7l3 3"
private const val MORE_DOTS = "M5 12h.01M12 12h.01M19 12h.01"
private val coverShape = RoundedCornerShape(BGRadius.photo)
private val optionShape = RoundedCornerShape(BGRadius.chip)

@Composable
fun PathGlyph(path: String, modifier: Modifier = Modifier, size: Dp = 20.dp, color: Color = BG.colors.ink, strokeWidth: Float = 1.8f) {
    val parsed = remember(path) { PathParser().parsePathString(path).toPath() }
    Canvas(modifier.size(size)) {
        val unit = this.size.minDimension / 24f
        scale(unit, unit, pivot = Offset.Zero) {
            drawPath(parsed, color, style = Stroke(strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun PencilGlyph(modifier: Modifier = Modifier, size: Dp = 20.dp, color: Color = BG.colors.ink) =
    PathGlyph(PENCIL, modifier, size, color)

@Composable
fun MoreButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, onPhoto: Boolean = false) {
    val fill = if (onPhoto) BG.colors.card.copy(alpha = 0.92f) else BG.colors.sunken
    Box(
        modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        val face = if (onPhoto) 32.dp else 44.dp
        Box(Modifier.size(face).background(fill, CircleShape), contentAlignment = Alignment.Center) {
            PathGlyph(MORE_DOTS, size = 22.dp, strokeWidth = 3.4f)
        }
    }
}

@Composable
fun WishlistCover(photos: List<String>, modifier: Modifier = Modifier) {
    Box(modifier.clip(coverShape).background(BG.colors.sunken), contentAlignment = Alignment.Center) {
        when {
            photos.isEmpty() -> BGIcon(BGGlyph.Bookmark, size = 36.dp, color = BG.colors.ink3)
            photos.size < COVER_COLLAGE_MIN_PHOTOS -> RemotePhoto(photos.first(), Modifier.fillMaxSize())
            else -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                photos.chunked(2).forEach { pair ->
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        pair.forEach { RemotePhoto(it, Modifier.weight(1f).fillMaxHeight()) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WishlistSheet(
    title: String,
    onClose: () -> Unit,
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val dismiss: () -> Unit = { scope.launch { sheet.hide() }.invokeOnCompletion { onClose() } }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheet,
        containerColor = BG.colors.card,
        shape = RoundedCornerShape(topStart = BGRadius.sheet, topEnd = BGRadius.sheet),
        dragHandle = { SheetPill() },
    ) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (onBack != null) {
                Box(Modifier.align(Alignment.CenterStart).size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = "Back" }, contentAlignment = Alignment.Center) {
                    BGIcon(BGGlyph.Back, size = 18.dp)
                }
            }
            Text(
                title,
                style = type(18.sp, weight = FontWeight.SemiBold),
                modifier = Modifier.align(Alignment.Center).semantics { heading() },
            )
            Box(Modifier.align(Alignment.CenterEnd)) { BGCloseButton(dismiss) }
        }
        BGDivider()
        content(dismiss)
    }
}

@Composable
fun WishlistNameField(name: String, onName: (String) -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier) {
    BGTextField(
        name,
        { onName(it.take(WISHLIST_NAME_MAX)) },
        "Name",
        modifier,
        helper = "${name.length}/$WISHLIST_NAME_MAX characters",
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
    )
}

@Composable
fun OptionRow(label: String, onClick: () -> Unit, color: Color = BG.colors.ink, icon: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(optionShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Text(label, style = type(16.sp, color))
    }
}

@Composable
fun WishlistOptionsSheet(title: String, onRename: () -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
    WishlistSheet(title, onClose) { dismiss ->
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
            OptionRow("Rename", { dismiss(); onRename() }) { PencilGlyph(size = 22.dp) }
            OptionRow("Delete", { dismiss(); onDelete() }, BG.colors.error) {
                BGIcon(BGGlyph.Trash, size = 22.dp, color = BG.colors.error)
            }
        }
    }
}

@Composable
fun CreateWishlistSheet(onCreate: (String) -> Boolean, onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    WishlistSheet("Create wishlist", onClose) { dismiss ->
        val submit = { if (onCreate(name)) dismiss() }
        Column(
            Modifier.imePadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            WishlistNameField(name, { name = it }, submit, Modifier.fillMaxWidth())
            BGButton("Create", submit, fullWidth = true)
        }
    }
}

@Composable
fun RenameWishlistSheet(current: String, onRename: (String) -> Boolean, onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(current) }
    val changed = cleanWishlistName(name).let { it.isNotEmpty() && it != current }
    WishlistSheet("Rename wishlist", onClose) { dismiss ->
        val submit = { if (changed && onRename(name)) dismiss() }
        Column(
            Modifier.imePadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            WishlistNameField(name, { name = it }, submit, Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                BGButton("Cancel", dismiss, variant = BGButtonVariant.Ghost, size = BGButtonSize.Md)
                BGButton("Save", submit, variant = BGButtonVariant.Dark, size = BGButtonSize.Md, enabled = changed)
            }
        }
    }
}

@Composable
fun DeleteWishlistConfirm(onCancel: () -> Unit, onConfirm: () -> Unit) {
    ConfirmRemoval(
        title = "Delete wishlist?",
        message = "Saved stays are not deleted.",
        busy = false,
        error = null,
        onCancel = onCancel,
        onConfirm = onConfirm,
    )
}
