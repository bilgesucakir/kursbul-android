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
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.res.stringResource
import com.kursbul.app.R
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme

/**
 * A page of Design 3.0: the navy [Band] with the page title, then the page's cards rising over the band's foot. A title sits on the band,
 * never inside a card. [quiet] is the kurum panel's calmer variant: the same colours with a shorter band and smaller corners.
 */
@Composable
fun PageFrame(
    title: String,
    modifier: Modifier = Modifier,
    quiet: Boolean = false,
    refreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    PageFrame(header = { PageTitle(title) }, modifier = modifier, quiet = quiet, refreshing = refreshing, onRefresh = onRefresh, content = content)
}

/** A page with its own band content (the title with a bell or a back button next to it). [footer] stays under the scrolling part (a save bar). */
@Composable
fun PageFrame(
    header: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    quiet: Boolean = false,
    refreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    androidx.compose.runtime.CompositionLocalProvider(LocalQuietPanel provides quiet) {
    Column(modifier.fillMaxSize()) {
    Refreshable(refreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.weight(1f).fillMaxWidth()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KursbulTheme.colors.bg)
            .verticalScroll(rememberScrollState()),
    ) {
        val bottom = if (quiet) KursbulSpacing.s6 + KursbulSpacing.s2 else KursbulSpacing.overlap + KursbulSpacing.s2
        Band(bottom = bottom, content = header)
        Column(
            modifier = Modifier
                .pullUp(if (quiet) KursbulSpacing.s5 else KursbulSpacing.overlap)
                .padding(horizontal = KursbulSpacing.s4),
            verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4),
        ) {
            content()
            Spacer(Modifier.height(KursbulSpacing.s4))
        }
    }
    }
    footer?.invoke()
    }
    }
}

/**
 * Pull down to load the page again (owner 2026-12-23: every page that shows loaded data). Without [onRefresh] the content is drawn as it is.
 * [refreshing] is only the pulled reload: a first load shows the page's own loading block, not the spinner.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Refreshable(refreshing: Boolean, onRefresh: (() -> Unit)?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    if (onRefresh == null) {
        Box(modifier) { content() }
    } else {
        PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = modifier) { content() }
    }
}

/** A white card with the page's 16 dp corners. No border, no divider. */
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
    PlaceholderPage(header = { PageTitle(title) }, extra = extra)
}

/** Same, with its own header. */
@Composable
fun PlaceholderPage(header: @Composable ColumnScope.() -> Unit, extra: @Composable ColumnScope.() -> Unit = {}) {
    PageFrame(header) {
        SurfaceBox {
            Text(
                text = stringResource(R.string.placeholder_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = KursbulTheme.colors.muted,
            )
        }
        extra()
    }
}

/** The page title on the band: white, very heavy, the page's heading. */
@Composable
fun PageTitle(title: String) {
    BandTitle(title)
}

/**
 * What a tab that needs an account shows to someone who is signed out: one short sentence and the two next steps.
 */
@Composable
fun SignInPrompt(title: String, text: String, onSignIn: () -> Unit, onSignUp: () -> Unit) {
    PageFrame(title) {
        SurfaceBox {
            Text(text = text, style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.muted)
            Spacer(Modifier.height(KursbulSpacing.s4))
            PrimaryButton(text = stringResource(R.string.action_sign_in), onClick = onSignIn)
            Spacer(Modifier.height(KursbulSpacing.s3))
            SecondaryButton(text = stringResource(R.string.action_sign_up), onClick = onSignUp)
        }
    }
}
