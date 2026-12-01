package com.betterguests.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betterguests.app.data.Account
import com.betterguests.app.data.AuthFailure
import com.betterguests.app.data.BIO_MAX
import com.betterguests.app.data.DETAIL_MAX
import com.betterguests.app.data.ProfileEdit
import com.betterguests.ui.BG
import com.betterguests.ui.BGAvatarSize
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGCloseButton
import com.betterguests.ui.BGDivider
import com.betterguests.ui.BGErrorToast
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGTextField
import com.betterguests.ui.rememberBGErrorToast
import java.io.IOException
import kotlinx.coroutines.launch

private const val NAME_REQUIRED = "Add your first and last name so hosts know who is coming."
private const val SAVE_FAILED = "We could not save your profile. Try again."

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileSheet(
    account: Account,
    onSave: suspend (ProfileEdit) -> Unit,
    onUnavailable: (String) -> Unit,
    onClose: () -> Unit,
) {
    var firstName by rememberSaveable { mutableStateOf(account.firstName) }
    var lastName by rememberSaveable { mutableStateOf(account.lastName) }
    var bio by rememberSaveable { mutableStateOf(account.bio) }
    var work by rememberSaveable { mutableStateOf(account.work) }
    var lives by rememberSaveable { mutableStateOf(account.lives) }
    var saving by remember { mutableStateOf(false) }
    val toast = rememberBGErrorToast()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val close: () -> Unit = { scope.launch { sheet.hide() }.invokeOnCompletion { onClose() } }
    val words = KeyboardOptions(capitalization = KeyboardCapitalization.Words)

    fun done() {
        val edit = ProfileEdit(firstName, lastName, bio, work, lives).cleaned()
        val saved = ProfileEdit(account.firstName, account.lastName, account.bio, account.work, account.lives).cleaned()
        if (edit == saved) {
            close()
            return
        }
        if (edit.firstName.isEmpty() || edit.lastName.isEmpty()) {
            toast.show(NAME_REQUIRED)
            return
        }
        saving = true
        scope.launch {
            try {
                onSave(edit)
                close()
            } catch (failure: AuthFailure) {
                toast.show(failure.detail.ifEmpty { SAVE_FAILED })
            } catch (_: IOException) {
                toast.show(SAVE_FAILED)
            } finally {
                saving = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheet,
        containerColor = BG.colors.card,
        shape = RoundedCornerShape(topStart = BGRadius.sheet, topEnd = BGRadius.sheet),
        dragHandle = { SheetPill() },
        sheetGesturesEnabled = !saving,
    ) {
        Column(Modifier.fillMaxHeight(0.96f).imePadding()) {
            Box(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(
                    "Edit profile",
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
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    AccountAvatar(account, BGAvatarSize.Xl)
                    BGButton(
                        "Edit",
                        { onUnavailable("Changing your photo isn't in the app yet.") },
                        Modifier.offset(y = (-18).dp),
                        variant = BGButtonVariant.Secondary,
                        size = BGButtonSize.Sm,
                        leadingIcon = { BGIcon(BGGlyph.Camera, size = 18.dp) },
                    )
                    StubNote("Changing your photo isn't in the app yet.")
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "My profile",
                        style = type(24.sp, weight = FontWeight.SemiBold),
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        "Hosts and guests can see your profile, so they know who they're dealing with.",
                        style = type(15.sp, BG.colors.ink2, lineHeight = 22.sp),
                    )
                }
                FieldRow(BGGlyph.Profile) {
                    BGTextField(firstName, { firstName = it }, "First name", it, keyboardOptions = words)
                }
                FieldRow(BGGlyph.Profile) {
                    BGTextField(lastName, { lastName = it }, "Last name", it, keyboardOptions = words)
                }
                FieldRow(BGGlyph.Chat) {
                    BGTextField(
                        bio,
                        { value -> bio = value.take(BIO_MAX) },
                        "About you",
                        it,
                        helper = "${bio.length}/$BIO_MAX",
                        clearable = false,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        lines = 4,
                    )
                }
                FieldRow(BGGlyph.Briefcase) {
                    BGTextField(work, { value -> work = value.take(DETAIL_MAX) }, "My work", it)
                }
                FieldRow(BGGlyph.Pin) {
                    BGTextField(lives, { value -> lives = value.take(DETAIL_MAX) }, "Where I live", it, keyboardOptions = words)
                }
            }
            BGDivider()
            Column(
                Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BGErrorToast(toast)
                BGButton("Done", ::done, variant = BGButtonVariant.Dark, loading = saving, fullWidth = true)
            }
        }
    }
}

@Composable
private fun FieldRow(glyph: BGGlyph, field: @Composable (Modifier) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        BGIcon(glyph, size = 24.dp, strokeWidth = 1.6f)
        field(Modifier.weight(1f))
    }
}
