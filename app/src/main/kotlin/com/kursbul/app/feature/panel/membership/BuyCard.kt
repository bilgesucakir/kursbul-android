package com.kursbul.app.feature.panel.membership

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.kursbul.app.R
import com.kursbul.app.feature.panel.PanelGroupCard
import com.kursbul.app.feature.panel.PanelTone
import com.kursbul.app.ui.components.LoadingBlock
import com.kursbul.app.ui.components.MessageBox
import com.kursbul.app.ui.components.MessageKind
import com.kursbul.app.ui.components.PrimaryButton
import com.kursbul.app.ui.components.QuietButton
import com.kursbul.app.ui.components.SecondaryButton
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.core.model.Membership
import com.kursbul.core.panel.BuyAction
import com.kursbul.core.panel.BuyNote
import com.kursbul.core.panel.BuyRules
import com.kursbul.core.panel.PlanOffer

/** Buying, changing and managing the membership with Google Play. A membership of another store or payer is only explained. */
@Composable
internal fun BuyCard(m: Membership, isOwner: Boolean, state: BuyState, vm: BuyViewModel) {
    val colors = KursbulTheme.colors
    val uri = LocalUriHandler.current
    val owned = state.owned
    val running = BuyRules.running(m)
    PanelGroupCard(title = stringResource(if (running) R.string.pbuy_title_change else R.string.pbuy_title), tone = PanelTone.EDUCATION) {
        state.notice?.let { MessageBox(if (it.success) MessageKind.SUCCESS else MessageKind.ERROR, stringResource(it.text)) }
        if (state.loading) {
            LoadingBlock()
            return@PanelGroupCard
        }
        val note = BuyRules.note(m, isOwner, owned != null)
        if (note != null) {
            Text(stringResource(noteText(note)), style = MaterialTheme.typography.bodyLarge, color = colors.ink)
        } else if (state.offers.isEmpty()) {
            Text(stringResource(R.string.pbuy_unavailable), style = MaterialTheme.typography.bodyLarge, color = colors.ink)
            SecondaryButton(text = stringResource(R.string.pbuy_retry), onClick = vm::load)
        } else {
            for (offer in state.offers) OfferBlock(offer, BuyRules.action(m, offer.planCode, isOwner, owned != null), state, vm)
            Text(stringResource(R.string.pbuy_terms), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        }
        if (isOwner && m.source == "GOOGLE_PLAY" && m.purchasedByYou && running) {
            val product = owned?.productIds?.firstOrNull()
            QuietButton(
                text = stringResource(R.string.pbuy_manage),
                onClick = { uri.openUri("https://play.google.com/store/account/subscriptions?package=com.kursbul.app" + if (product != null) "&sku=$product" else "") },
            )
        }
        if (isOwner && !running) QuietButton(text = stringResource(R.string.pbuy_restore), onClick = vm::restore, enabled = state.busy == null)
    }
}

@Composable
private fun OfferBlock(offer: PlanOffer, action: BuyAction, state: BuyState, vm: BuyViewModel) {
    val colors = KursbulTheme.colors
    val activity = LocalActivity.current
    val plan = planName(offer.planCode)
    val price = priceText(offer)
    Column(
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
        modifier = Modifier.fillMaxWidth().background(colors.field, KursbulShapes.card).padding(KursbulSpacing.s3),
    ) {
        Text(plan, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.ink)
        // The free month first, and always with what it costs afterwards.
        val trial = offer.trial
        if (trial != null && action != BuyAction.CURRENT) {
            Text(trialText(trial), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = colors.ink)
            Text(stringResource(R.string.pbuy_after_trial, price), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
        } else {
            Text(price, style = MaterialTheme.typography.bodyLarge, color = colors.ink)
        }
        when (action) {
            BuyAction.CURRENT -> Text(stringResource(R.string.pmem_your_plan), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            BuyAction.BLOCKED -> Unit
            else -> {
                if (action == BuyAction.DOWNGRADE) Text(stringResource(R.string.pbuy_downgrade_note), style = MaterialTheme.typography.bodyMedium, color = colors.muted)
                val text = when {
                    action == BuyAction.UPGRADE || action == BuyAction.DOWNGRADE -> stringResource(if (offer.planCode == "PRO") R.string.pbuy_to_pro else R.string.pbuy_to_starter)
                    trial != null -> stringResource(R.string.pbuy_start_free)
                    else -> stringResource(R.string.pbuy_buy)
                }
                val onClick = { if (activity != null) vm.buy(activity, offer, action) }
                if (offer.planCode == "PRO") PrimaryButton(text = text, onClick = onClick, enabled = state.busy == null, busy = state.busy == offer.planCode)
                else SecondaryButton(text = text, onClick = onClick, enabled = state.busy == null)
            }
        }
    }
}

@Composable
private fun priceText(offer: PlanOffer): String {
    val months = BuyRules.months(offer.period)
    return when (months) {
        1 -> stringResource(R.string.pbuy_per_month, offer.price)
        12 -> stringResource(R.string.pbuy_per_year, offer.price)
        null -> BuyRules.days(offer.period).let { pluralStringResource(R.plurals.pbuy_per_days, it, offer.price, it) }
        else -> pluralStringResource(R.plurals.pbuy_per_months, months, offer.price, months)
    }
}

@Composable
private fun trialText(trial: String): String {
    val months = BuyRules.months(trial)
    return when (months) {
        1 -> stringResource(R.string.pbuy_trial_month)
        null -> BuyRules.days(trial).let { pluralStringResource(R.plurals.pbuy_trial_days, it, it) }
        else -> pluralStringResource(R.plurals.pbuy_trial_months, months, months)
    }
}

private fun noteText(note: BuyNote): Int = when (note) {
    BuyNote.NOT_OWNER -> R.string.pmem_owner_note
    BuyNote.MANAGED_BY_APP_STORE -> R.string.pbuy_note_app_store
    BuyNote.OTHER_PAYER -> R.string.pbuy_note_other_payer
    BuyNote.OTHER_GOOGLE_ACCOUNT -> R.string.pbuy_note_other_google
}
