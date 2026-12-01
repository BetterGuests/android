package com.betterguests.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.betterguests.ui.BG
import com.betterguests.ui.BGRadius
import kotlinx.coroutines.launch

private const val RESERVATION_SHEET_HEIGHT = 0.94f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReservationSheet(onClose: () -> Unit, content: @Composable (dismiss: () -> Unit) -> Unit) {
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
        containerColor = BG.colors.ground,
        dragHandle = { SheetPill() },
    ) {
        Box(Modifier.fillMaxHeight(RESERVATION_SHEET_HEIGHT).fillMaxWidth()) { content(dismiss) }
    }
}
