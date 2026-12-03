package com.betterguests.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.R
import com.betterguests.app.data.DiscountTier
import com.betterguests.app.data.DiscountTiers
import com.betterguests.app.data.discountSaveMessage
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGDivider
import com.betterguests.ui.BGErrorToast
import com.betterguests.ui.BGTopBar
import com.betterguests.ui.rememberBGErrorToast
import java.io.IOException
import kotlinx.coroutines.launch

@Composable
fun DiscountsScreen(
    model: LoadViewModel<DiscountTiers>,
    onSave: suspend (DiscountTiers) -> DiscountTiers,
    onBack: () -> Unit,
) {
    val load by model.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        BGTopBar(Modifier.padding(horizontal = 16.dp), title = "Guest discounts", heading = true, onBack = onBack)
        when (val state = load) {
            Load.Loading -> Unit
            Load.Failed -> EmptyState(
                R.drawable.empty_lantern,
                "Discounts did not load",
                "Check your connection.",
                actionLabel = "Try again",
                onAction = model::refresh,
            )
            is Load.Ready -> DiscountsForm(state.value, onSave, onBack)
        }
    }
}

@Composable
private fun DiscountsForm(
    saved: DiscountTiers,
    onSave: suspend (DiscountTiers) -> DiscountTiers,
    onBack: () -> Unit,
) {
    var draft by remember(saved) { mutableStateOf(saved) }
    var saving by remember { mutableStateOf(false) }
    val toast = rememberBGErrorToast()
    val scope = rememberCoroutineScope()

    fun save() {
        draft.problem?.let {
            toast.show(it)
            return
        }
        saving = true
        scope.launch {
            try {
                onSave(draft)
                onBack()
            } catch (failure: IOException) {
                toast.show(discountSaveMessage(failure))
            } finally {
                saving = false
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            draft.tiers.forEachIndexed { index, tier ->
                if (index > 0) BGDivider()
                TierRow(tier, draft.maxPercent, !saving) { draft = draft.setting(tier.key, it) }
            }
        }
        Column(
            Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BGErrorToast(toast)
            BGButton(
                "Save",
                ::save,
                variant = BGButtonVariant.Dark,
                enabled = draft != saved,
                loading = saving,
                fullWidth = true,
            )
        }
    }
}

@Composable
private fun TierRow(tier: DiscountTier, maximum: Int, enabled: Boolean, onChange: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(tier.label, style = type(15.sp, weight = FontWeight.Medium), modifier = Modifier.weight(1f))
        RoundStep("−", "Lower ${tier.label.lowercase()} discount", enabled && tier.percent > 0) {
            onChange(tier.percent - 1)
        }
        Text(
            "${tier.percent}%",
            style = type(15.sp).copy(textAlign = TextAlign.Center),
            modifier = Modifier.widthIn(min = 40.dp),
        )
        RoundStep("+", "Raise ${tier.label.lowercase()} discount", enabled && tier.percent < maximum) {
            onChange(tier.percent + 1)
        }
    }
}
