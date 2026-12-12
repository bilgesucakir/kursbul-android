package com.kursbul.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.kursbul.app.R
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme

/** A page: the title on the page background, then the page's boxes (a title sits above its box, never inside it). */
@Composable
fun PageFrame(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(KursbulTheme.colors.bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s5),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = KursbulTheme.colors.ink,
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}

/** A white panel with the page's 11dp corners. No border, no divider. */
@Composable
fun SurfaceBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(KursbulTheme.colors.surface, KursbulShapes.card)
            .padding(KursbulSpacing.s4),
        content = content,
    )
}

/** The empty screen of a tab that is built in a later step: its title and one short sentence. */
@Composable
fun PlaceholderPage(title: String, extra: @Composable ColumnScope.() -> Unit = {}) {
    PageFrame(title) {
        SurfaceBox {
            Text(
                text = stringResource(R.string.placeholder_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = KursbulTheme.colors.muted,
            )
        }
        extra()
        Spacer(Modifier.height(KursbulSpacing.s4))
    }
}
