package com.betterguests.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betterguests.app.data.ALREADY_REPORTED
import com.betterguests.app.data.ApiException
import com.betterguests.app.data.REPORT_DETAILS_MAX
import com.betterguests.app.data.ReportReason
import com.betterguests.app.data.ReportRequest
import com.betterguests.app.data.ReportSubject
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

private const val CONFLICT = 409

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportSheet(
    subject: ReportSubject,
    onSend: suspend (ReportRequest) -> Unit,
    onClose: () -> Unit,
) {
    var reason by rememberSaveable { mutableStateOf<ReportReason?>(null) }
    var details by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    val toast = rememberBGErrorToast()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val close: () -> Unit = { scope.launch { sheet.hide() }.invokeOnCompletion { onClose() } }

    fun send() {
        val chosen = reason ?: return
        val request = ReportRequest(subject, chosen, details)
        if (!request.canSend) return
        sending = true
        scope.launch {
            try {
                onSend(request)
                sent = true
            } catch (failure: ApiException) {
                toast.show(if (failure.status == CONFLICT) ALREADY_REPORTED else toastMessage(failure))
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
        Column(Modifier.fillMaxHeight(0.96f).imePadding()) {
            Box(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(
                    subject.target.title,
                    style = type(18.sp, weight = FontWeight.SemiBold),
                    modifier = Modifier.align(Alignment.Center).semantics { heading() },
                )
                Box(Modifier.align(Alignment.CenterEnd)) { BGCloseButton(close) }
            }
            BGDivider()
            if (sent) {
                Column(Modifier.weight(1f).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Thanks. We got your report.",
                        style = type(19.sp, weight = FontWeight.Medium),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    Text(
                        "Our team will take a look. We will not tell them it was you.",
                        style = type(15.sp, BG.colors.ink2, lineHeight = 22.sp),
                    )
                    BGButton("Done", close, variant = BGButtonVariant.Secondary, fullWidth = true)
                }
            } else {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text("What is the problem?", style = type(15.sp, weight = FontWeight.Medium))
                    Column {
                        subject.target.reasons.forEach { option ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable(role = Role.RadioButton) { reason = option },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(option.label, style = type(16.sp), modifier = Modifier.weight(1f))
                                RadioButton(selected = reason == option, onClick = null)
                            }
                            BGDivider()
                        }
                    }
                    Text("Tell us what happened", style = type(15.sp, weight = FontWeight.Medium))
                    BGTextField(
                        details,
                        { value -> details = value.take(REPORT_DETAILS_MAX) },
                        "Tell us what happened",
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
                        enabled = reason != null && details.isNotBlank(),
                        fullWidth = true,
                    )
                }
            }
        }
    }
}
