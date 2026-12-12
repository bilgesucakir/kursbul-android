package com.kursbul.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import com.kursbul.app.ui.components.SurfaceBox
import com.kursbul.app.ui.navigation.Side
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme

/**
 * Debug builds only: switches between the user bar (5 tabs) and the kurum bar (3 tabs) until sign-in decides it
 * (step Android 2). Two chips, the picked one filled with the primary colour.
 */
@Composable
fun DebugSideSwitch(side: Side, onSideChange: (Side) -> Unit) {
    SurfaceBox {
        Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
            Text(
                text = stringResource(R.string.debug_side_title),
                style = MaterialTheme.typography.labelMedium,
                color = KursbulTheme.colors.faint,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
                SideChip(stringResource(R.string.debug_side_user), side == Side.USER) { onSideChange(Side.USER) }
                SideChip(stringResource(R.string.debug_side_kurum), side == Side.KURUM) { onSideChange(Side.KURUM) }
            }
        }
    }
}

@Composable
private fun SideChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = KursbulTheme.colors
    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = KursbulSpacing.chipHeight)
            .background(if (selected) colors.primary else colors.field, KursbulShapes.pill)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s2),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) colors.onPrimary else colors.ink,
        )
    }
}
