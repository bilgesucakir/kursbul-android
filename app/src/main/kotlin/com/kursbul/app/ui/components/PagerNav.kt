package com.kursbul.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.kursbul.app.R
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme

/**
 * The page numbers of a list, like the web `PagerNav`: the first, the last and the neighbours of [current], with null where pages are
 * left out ("1 … 4 5 6 … 20"). Pages count from 1; [total] below 1 is taken as 1, so there is always at least "1".
 */
fun pagerItems(current: Int, total: Int): List<Int?> {
    val last = total.coerceAtLeast(1)
    val now = current.coerceIn(1, last)
    val shown = sortedSetOf(1, last, now - 1, now, now + 1).filter { it in 1..last }
    val list = mutableListOf<Int?>()
    var previous = 0
    for (n in shown) {
        if (n - previous > 1) list += null
        list += n
        previous = n
    }
    return list
}

/**
 * "<  1 … 4 5 6 … 20  >" under a list (web `PagerNav`): always shown, the arrows are greyed out on the first and the last page,
 * the current page is the filled blue one. No borders (the page buttons are surface blocks).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PagerNav(current: Int, total: Int, onPage: (Int) -> Unit, modifier: Modifier = Modifier) {
    val last = total.coerceAtLeast(1)
    val label = stringResource(R.string.pager_label)
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = KursbulSpacing.s4)
            .semantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s1, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
    ) {
        ArrowCell(R.drawable.ic_chevron_left, stringResource(R.string.pager_prev), enabled = current > 1) { onPage(current - 1) }
        for (n in pagerItems(current, last)) {
            if (n == null) GapCell() else PageCell(n, isCurrent = n == current) { onPage(n) }
        }
        ArrowCell(R.drawable.ic_chevron_right, stringResource(R.string.pager_next), enabled = current < last) { onPage(current + 1) }
    }
}

@Composable
private fun PageCell(n: Int, isCurrent: Boolean, onClick: () -> Unit) {
    val colors = KursbulTheme.colors
    val description = stringResource(R.string.pager_page, n)
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = KursbulSpacing.target, minHeight = KursbulSpacing.target)
            .clip(KursbulShapes.control)
            .background(if (isCurrent) colors.primary else colors.surface)
            .clickable(enabled = !isCurrent, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                selected = isCurrent
            }
            .padding(horizontal = KursbulSpacing.s3),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = n.toString(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isCurrent) FontWeight.Bold else null,
            color = if (isCurrent) colors.onPrimary else colors.ink,
        )
    }
}

@Composable
private fun ArrowCell(@DrawableRes icon: Int, description: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = KursbulTheme.colors
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = KursbulSpacing.target, minHeight = KursbulSpacing.target)
            .clip(KursbulShapes.control)
            .then(if (enabled) Modifier.background(colors.surface).clickable(role = Role.Button, onClick = onClick) else Modifier)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                if (!enabled) disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painter = painterResource(icon), contentDescription = null, tint = if (enabled) colors.ink else colors.faint)
    }
}

@Composable
private fun GapCell() {
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = KursbulSpacing.target, minHeight = KursbulSpacing.target)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Text(text = "…", style = MaterialTheme.typography.labelLarge, color = KursbulTheme.colors.faint)
    }
}
