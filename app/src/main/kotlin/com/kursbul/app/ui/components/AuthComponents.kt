package com.kursbul.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kursbul.app.R
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.app.ui.theme.KursbulType
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle

/** The widest an auth card gets (the web sign-in card is 448px). */
private val AUTH_WIDTH = 448.dp

/**
 * A full-screen page above the tabs (sign in, sign up, ...): the wordmark on top, then the title and the content,
 * centred in a column no wider than the web sign-in card. Handles the status bar and the keyboard itself.
 */
@Composable
fun AuthFrame(
    title: String?,
    modifier: Modifier = Modifier,
    showWordmark: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(KursbulTheme.colors.bg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = AUTH_WIDTH)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s5),
            verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4),
        ) {
            if (showWordmark) KursbulWordmark(size = KursbulType.display)
            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = KursbulTheme.colors.ink,
                    modifier = Modifier.semantics { heading() },
                )
            }
            content()
        }
    }
}

/** A line of text and, after it, a plain blue link ("Hesabınız yok mu? Kayıt ol"). */
@Composable
fun LinkLine(text: String, linkText: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = text, style = MaterialTheme.typography.bodyLarge, color = KursbulTheme.colors.muted)
        QuietButton(text = linkText, onClick = onClick)
    }
}

/**
 * Day / month / year in Turkish order (gün, ay, yıl), like the web `BirthDateSelect`. Years start 18 years ago.
 * [error] is the problem text under the three boxes; [note] the standing hint.
 */
@Composable
fun BirthDateFields(
    day: Int?,
    month: Int?,
    year: Int?,
    onDay: (Int?) -> Unit,
    onMonth: (Int?) -> Unit,
    onYear: (Int?) -> Unit,
    error: String?,
    note: String,
) {
    val colors = KursbulTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    val days = (1..31).map { it to it.toString() }
    val months = (1..12).map { it to Month.of(it).getDisplayName(TextStyle.FULL_STANDALONE, locale) }
    val thisYear = LocalDate.now().year
    val years = (thisYear - 18 downTo thisYear - 100).map { it to it.toString() }
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
        Text(text = stringResource(R.string.field_birth_date), style = MaterialTheme.typography.labelLarge, color = colors.ink)
        Row(horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2), modifier = Modifier.fillMaxWidth()) {
            DropdownField(stringResource(R.string.date_day), days, day, { onDay(it) }, Modifier.weight(0.8f), invalid = error != null)
            DropdownField(stringResource(R.string.date_month), months, month, { onMonth(it) }, Modifier.weight(1.5f), invalid = error != null)
            DropdownField(stringResource(R.string.date_year), years, year, { onYear(it) }, Modifier.weight(1.1f), invalid = error != null)
        }
        if (error != null) {
            Text(text = error, style = MaterialTheme.typography.labelMedium, color = colors.error)
        }
        Text(text = note, style = MaterialTheme.typography.bodySmall, color = colors.muted)
    }
}

/**
 * Google and Apple buttons with each brand's official mark (res/drawable/ic_google_g, ic_apple_logo): Google's light-blue / dark variant and Apple's
 * white-with-outline / black variant, 4dp corners, 48dp high.
 */
@Composable
fun SocialButtons(onGoogle: () -> Unit, onApple: () -> Unit, enabled: Boolean) {
    val dark = KursbulTheme.colors.isDark
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BrandButton(
            text = stringResource(R.string.login_google),
            logo = R.drawable.ic_google_g,
            tintLogo = false,
            onClick = onGoogle,
            enabled = enabled,
            face = if (dark) Color(0xFF131314) else Color(0xFFF0F4F9),
            ink = if (dark) Color(0xFFE3E3E3) else Color(0xFF1F1F1F),
            outline = if (dark) Color(0xFF8E918F) else null,
        )
        BrandButton(
            text = stringResource(R.string.login_apple),
            logo = R.drawable.ic_apple_logo,
            tintLogo = true,
            onClick = onApple,
            enabled = enabled,
            face = if (dark) Color(0xFF000000) else Color(0xFFFFFFFF),
            ink = if (dark) Color(0xFFFFFFFF) else Color(0xFF000000),
            outline = if (dark) null else Color(0xFF000000),
        )
    }
}

@Composable
private fun BrandButton(
    text: String,
    @DrawableRes logo: Int,
    tintLogo: Boolean,
    onClick: () -> Unit,
    enabled: Boolean,
    face: Color,
    ink: Color,
    outline: Color?,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(face.copy(alpha = if (enabled) 1f else 0.6f), RoundedCornerShape(4.dp))
            .then(if (outline != null) Modifier.border(1.dp, outline, RoundedCornerShape(4.dp)) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = KursbulSpacing.s4, vertical = KursbulSpacing.s2),
        contentAlignment = Alignment.Center,
    ) {
        // The mark sits at the left edge and the text stays centred on the whole button, as on the web buttons.
        Image(
            painter = painterResource(logo),
            contentDescription = null,
            colorFilter = if (tintLogo) ColorFilter.tint(ink) else null,
            modifier = Modifier.align(Alignment.CenterStart).size(20.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
            color = ink,
        )
    }
}
