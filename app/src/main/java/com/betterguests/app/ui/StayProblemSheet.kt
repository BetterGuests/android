package com.betterguests.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betterguests.app.data.REPORT_DETAILS_MAX
import com.betterguests.app.data.toastMessage
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGCloseButton
import com.betterguests.ui.BGDivider
import com.betterguests.ui.BGErrorToast
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGTextField
import com.betterguests.ui.rememberBGErrorToast
import java.io.IOException
import kotlinx.coroutines.launch

/** Tells the team about an entry or listing problem during a stay. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StayProblemSheet(
    onSend: suspend (String) -> Unit,
    onSent: () -> Unit,
    onClose: () -> Unit,
) {
    var details by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val toast = rememberBGErrorToast()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val close: () -> Unit = { scope.launch { sheet.hide() }.invokeOnCompletion { onClose() } }

    fun send() {
        if (details.isBlank()) return
        sending = true
        scope.launch {
            try {
                onSend(details)
                onSent()
                close()
            } catch (failure: IOException) {
                toast.show(toastMessage(failure))
            } finally {
                sending = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheet,
        containerColor = BG.colors.card,
        shape = RoundedCornerShape(topStart = BGRadius.sheet, topEnd = BGRadius.sheet),
        dragHandle = { SheetPill() },
        sheetGesturesEnabled = !sending,
    ) {
        Column(Modifier.fillMaxHeight(0.7f).imePadding()) {
            Box(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(
                    "Report a problem",
                    style = type(18.sp, weight = FontWeight.SemiBold),
                    modifier = Modifier.align(Alignment.Center).semantics { heading() },
                )
                Box(Modifier.align(Alignment.CenterEnd)) { BGCloseButton(close) }
            }
            BGDivider()
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    "Tell us what went wrong with getting in or with the listing. Our team will look into it.",
                    style = type(15.sp, BG.colors.ink2, lineHeight = 22.sp),
                )
                BGTextField(
                    details,
                    { value -> details = value.take(REPORT_DETAILS_MAX) },
                    "What happened?",
                    Modifier.fillMaxWidth(),
                    clearable = false,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    lines = 6,
                )
            }
            BGDivider()
            Column(
                Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BGErrorToast(toast)
                BGButton(
                    "Send report",
                    ::send,
                    variant = BGButtonVariant.Dark,
                    loading = sending,
                    enabled = details.isNotBlank(),
                    fullWidth = true,
                )
            }
        }
    }
}
