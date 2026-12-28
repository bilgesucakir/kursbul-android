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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kursbul.app.R
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.app.ui.theme.KursbulType
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle

/**
 * A full-screen page above the tabs (sign in, sign up, ...), laid out like the web `AuthFrame` of Design 3.0: the navy band with the big centred
 * wordmark ("kurs" white, "bul" sky blue) and the one sentence on what Kursbul is, then a card (16 dp corners, no border) that rises over the
 * band's foot, with the title centred and the content. Handles the status bar and the keyboard itself.
 */
@Composable
fun AuthFrame(
    title: String?,
    modifier: Modifier = Modifier,
    showWordmark: Boolean = true,
    /** Sign-up for a kurum account: the sentence says what a kurum gets (owner 2026-12-28, as web and iOS). */
    forProvider: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = KursbulTheme.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
            .imePadding()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Band {
            if (showWordmark) {
                Column(
                    modifier = Modifier.fillMaxWidth().widthIn(max = KursbulSpacing.authWidth),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
                ) {
                    KursbulWordmark(size = KursbulType.bandAuthBrand, onBand = true)
                    Text(
                        text = stringResource(if (forProvider) R.string.auth_purpose_provider else R.string.auth_purpose),
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = KursbulType.lead),
                        color = colors.onBandSoft,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .pullUp(KursbulSpacing.overlap)
                .widthIn(max = KursbulSpacing.authWidth)
                .fillMaxWidth()
                .padding(horizontal = KursbulSpacing.s4)
                .background(colors.surface, KursbulShapes.card)
                .padding(KursbulSpacing.s5),
            verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s4),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = KursbulType.cardTitle, fontWeight = FontWeight(KursbulType.BLACK_WEIGHT)),
                    color = colors.ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
            }
            content()
        }
        Spacer(Modifier.windowInsetsPadding(WindowInsets.navigationBars).heightIn(min = KursbulSpacing.s5))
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

/** "Kurslara göz at" with a search icon: the way into the guest search from the sign-in screen. */
@Composable
fun BrowseLink(text: String, onClick: () -> Unit) {
    val colors = KursbulTheme.colors
    TextButton(onClick = onClick, modifier = Modifier.defaultMinSize(minHeight = KursbulSpacing.target), shape = KursbulShapes.control) {
        Icon(painter = painterResource(R.drawable.ic_tab_search), contentDescription = null, tint = colors.primaryText, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(KursbulSpacing.s2))
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = colors.primaryText)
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
    note: String?,
    /** The youngest and oldest age the year list offers (the account form asks 18 and over; an applicant can be any age). */
    minAge: Int = 18,
    maxAge: Int = 100,
) {
    val colors = KursbulTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    val days = (1..31).map { it to it.toString() }
    val months = (1..12).map { it to Month.of(it).getDisplayName(TextStyle.FULL_STANDALONE, locale) }
    val thisYear = LocalDate.now().year
    val years = (thisYear - minAge downTo thisYear - maxAge).map { it to it.toString() }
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
        if (note != null) Text(text = note, style = MaterialTheme.typography.bodySmall, color = colors.muted)
    }
}

/**
 * Google and Apple buttons, the same on the web and in iOS: both white, the same height and corners, the brand mark at the left edge and
 * the text centred (res/drawable/ic_google_g, ic_apple_logo). The thin grey outline (#747775) is Google's own brand rule for its
 * white button; Apple's twin has the same shape. They stay white in the dark theme too, as the web buttons do.
 */
@Composable
fun SocialButtons(onGoogle: () -> Unit, onApple: () -> Unit, enabled: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
        GoogleButton(text = stringResource(R.string.login_google), onClick = onGoogle, enabled = enabled)
        BrandButton(
            text = stringResource(R.string.login_apple),
            logo = R.drawable.ic_apple_logo,
            tintLogo = Color.Black,
            onClick = onApple,
            enabled = enabled,
        )
    }
}

/** Google's button alone, for linking an account (Giriş yöntemleri). */
@Composable
fun GoogleButton(text: String, onClick: () -> Unit, enabled: Boolean) =
    BrandButton(text = text, logo = R.drawable.ic_google_g, tintLogo = null, onClick = onClick, enabled = enabled)

/** White face, Google's #1F1F1F text and #747775 outline (brand rule); the same numbers for both buttons. */
private val BRAND_FACE = Color(0xFFFFFFFF)
private val BRAND_INK = Color(0xFF1F1F1F)
private val BRAND_OUTLINE = Color(0xFF747775)
private val BRAND_SHAPE = RoundedCornerShape(50)

@Composable
private fun BrandButton(
    text: String,
    @DrawableRes logo: Int,
    tintLogo: Color?,
    onClick: () -> Unit,
    enabled: Boolean,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(BRAND_FACE.copy(alpha = if (enabled) 1f else 0.6f), BRAND_SHAPE)
            .border(1.dp, BRAND_OUTLINE, BRAND_SHAPE)
            .clip(BRAND_SHAPE)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = KursbulSpacing.s2),
        contentAlignment = Alignment.Center,
    ) {
        // The mark sits at the left edge and the text stays centred on the whole button, as on the web buttons.
        Image(
            painter = painterResource(logo),
            contentDescription = null,
            colorFilter = tintLogo?.let { ColorFilter.tint(it) },
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 14.dp).size(20.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
            color = BRAND_INK,
            modifier = Modifier.padding(horizontal = 44.dp),
            textAlign = TextAlign.Center,
        )
    }
}
