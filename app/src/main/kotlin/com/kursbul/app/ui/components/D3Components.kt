package com.kursbul.app.ui.components

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.kursbul.app.R
import com.kursbul.app.ui.theme.KursbulColors
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme
import com.kursbul.app.ui.theme.KursbulType
import com.kursbul.core.model.CourseType

// The shared pieces of Design 3.0 (docs/design-3.0.md): the navy band, the type colours, the type pills, the cards and the segmented switch.

/** The five course types in the order the web shows them. */
val CourseTypesInOrder: List<CourseType> =
    listOf(CourseType.SPORTS, CourseType.ART, CourseType.MUSIC, CourseType.CRAFTS_HOBBIES, CourseType.EDUCATION)

/** A type's full colour (always used as a fill with [KursbulColors.onType] on it). Unknown falls back to the action blue. */
fun KursbulColors.typeColor(type: CourseType): Color = when (type) {
    CourseType.SPORTS -> typeSports
    CourseType.ART -> typeArt
    CourseType.MUSIC -> typeMusic
    CourseType.CRAFTS_HOBBIES -> typeCrafts
    CourseType.EDUCATION -> typeEducation
    CourseType.UNKNOWN -> primary
}

/** A type's icon: volleyball, pencil, note, sewing button, open book. */
@DrawableRes
fun CourseType.iconRes(): Int? = when (this) {
    CourseType.SPORTS -> R.drawable.ic_type_sports
    CourseType.ART -> R.drawable.ic_type_art
    CourseType.MUSIC -> R.drawable.ic_type_music
    CourseType.CRAFTS_HOBBIES -> R.drawable.ic_type_crafts
    CourseType.EDUCATION -> R.drawable.ic_type_education
    CourseType.UNKNOWN -> null
}

/** Pulls a piece up over the thing above it by [by] (the web `margin-top: calc(-1 * var(--d3-overlap))`): the card that rises over the band. */
fun Modifier.pullUp(by: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val shift = by.roundToPx().coerceAtMost(placeable.height)
    layout(placeable.width, placeable.height - shift) { placeable.place(0, -shift) }
}

/** The five-colour stripe at the foot of the band (`--d3-h-stripe`): one fifth each, in the order of the types. */
@Composable
fun TypeStripe(modifier: Modifier = Modifier) {
    val colors = KursbulTheme.colors
    Row(modifier = modifier.fillMaxWidth().height(KursbulSpacing.stripe)) {
        for (type in CourseTypesInOrder) {
            Box(Modifier.weight(1f).fillMaxWidth().height(KursbulSpacing.stripe).background(colors.typeColor(type)))
        }
    }
}

/**
 * The faint court lines: the outer rectangle, the centre line, two boxes at the ends and a centre circle, 8 % of the on-band colour
 * (the web `CourtLines`). Decoration only: it has no semantics.
 */
fun Modifier.courtLines(color: Color, alpha: Float = 0.08f): Modifier = drawBehind {
    val line = Stroke(width = 1.5.dp.toPx())
    val c = color.copy(alpha = alpha)
    val sx = size.width / 1200f
    val sy = size.height / 520f
    drawRect(c, Offset(40f * sx, 40f * sy), Size(1120f * sx, 440f * sy), style = line)
    drawLine(c, Offset(600f * sx, 40f * sy), Offset(600f * sx, 480f * sy), strokeWidth = line.width)
    drawRect(c, Offset(40f * sx, 150f * sy), Size(150f * sx, 220f * sy), style = line)
    drawRect(c, Offset(1010f * sx, 150f * sy), Size(150f * sx, 220f * sy), style = line)
    drawCircle(c, radius = size.height * 0.31f, center = Offset(size.width / 2f, size.height / 2f), style = line)
}

/**
 * The navy head band of a page (web `.d3-band`): the court lines at 8 %, the content, the five-colour stripe at the bottom. It reaches under the
 * status bar and pads itself for it. [bottom] is the room under the content; the card below usually rises over it with [pullUp].
 * [stripe] = false leaves the stripe out (the conversation head, where it only adds noise above the messages).
 */
@Composable
fun Band(
    modifier: Modifier = Modifier,
    bottom: Dp = KursbulSpacing.overlap + KursbulSpacing.s2,
    stripe: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = KursbulTheme.colors
    Box(modifier = modifier.fillMaxWidth().background(colors.band).courtLines(colors.onBand)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = KursbulSpacing.s4, end = KursbulSpacing.s4, top = KursbulSpacing.s3, bottom = bottom),
            verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3),
            content = content,
        )
        if (stripe) TypeStripe(Modifier.align(Alignment.BottomCenter))
    }
}

/** The page title on the band (web h1 on `.d3-band`): white, very heavy, tight; it is the page's heading. */
@Composable
fun BandTitle(text: String, modifier: Modifier = Modifier, @androidx.annotation.DrawableRes trailingIcon: Int? = null) {
    val size = KursbulType.bandTitle
    val inline = trailingIcon?.let { drawable ->
        mapOf(
            "trailing" to androidx.compose.foundation.text.InlineTextContent(
                androidx.compose.ui.text.Placeholder(size, size, androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter),
            ) { Icon(painterResource(drawable), contentDescription = null, tint = KursbulTheme.colors.onBand, modifier = Modifier.fillMaxSize()) },
        )
    }.orEmpty()
    Text(
        text = androidx.compose.ui.text.buildAnnotatedString {
            append(text)
            if (trailingIcon != null) {
                append(" ")
                appendInlineContent("trailing", "›")
            }
        },
        inlineContent = inline,
        style = MaterialTheme.typography.headlineMedium.copy(
            fontSize = KursbulType.bandTitle,
            fontWeight = FontWeight(KursbulType.BLACK_WEIGHT),
            letterSpacing = KursbulType.bandTitleTracking,
            lineHeight = KursbulType.bandTitle * 1.05f,
        ),
        color = KursbulTheme.colors.onBand,
        modifier = modifier.semantics { heading() },
    )
}

/** The sentence under a band title. */
@Composable
fun BandLead(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge.copy(fontSize = KursbulType.lead),
        color = KursbulTheme.colors.onBandSoft,
        modifier = modifier,
    )
}

/** A white pill on the band (a back button, a link): glass fill, white text. */
@Composable
fun BandChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    fill: Color? = null,
    ink: Color? = null,
) {
    val colors = KursbulTheme.colors
    val face = fill ?: colors.glass
    val textColor = ink ?: colors.onBand
    Row(
        modifier = modifier
            .heightIn(min = KursbulSpacing.target)
            .clip(KursbulShapes.pill)
            .background(face)
            .selectable(selected = false, role = Role.Button, onClick = onClick)
            .padding(horizontal = KursbulSpacing.s4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
    ) {
        if (icon != null) Icon(painterResource(icon), contentDescription = null, tint = textColor, modifier = Modifier.size(20.dp))
        Text(text = text, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = textColor)
    }
}

/** The coloured circle with a type's icon in it (the "dot" of a type pill). */
@Composable
fun TypeDot(type: CourseType, modifier: Modifier = Modifier, inverted: Boolean = false) {
    val colors = KursbulTheme.colors
    val fill = if (inverted) colors.onType else colors.typeColor(type)
    val ink = if (inverted) colors.typeColor(type) else colors.onType
    Box(modifier = modifier.size(KursbulSpacing.typeDot).background(fill, KursbulShapes.pill), contentAlignment = Alignment.Center) {
        type.iconRes()?.let { Icon(painterResource(it), contentDescription = null, tint = ink, modifier = Modifier.size(KursbulSpacing.typeDotIcon)) }
    }
}

/**
 * Design 3.0, Kurs ara: the five course types as pills on the band, scrolling sideways. A chosen type is filled with its colour and the dark
 * text; each pill says "chosen" to screen readers, so colour is never the only signal. [nameOf] is the type's written name.
 */
@Composable
fun TypePills(selected: Set<CourseType>, onToggle: (CourseType) -> Unit, nameOf: (CourseType) -> String, modifier: Modifier = Modifier) {
    val colors = KursbulTheme.colors
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
    ) {
        for (type in CourseTypesInOrder) {
            val on = type in selected
            Row(
                modifier = Modifier
                    .heightIn(min = KursbulSpacing.touch)
                    .clip(KursbulShapes.pill)
                    .background(if (on) colors.typeColor(type) else colors.glass)
                    .toggleable(value = on, role = Role.Checkbox, onValueChange = { onToggle(type) })
                    .padding(start = KursbulSpacing.s1 + 1.dp, end = KursbulSpacing.s4),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
            ) {
                TypeDot(type, inverted = on)
                Text(
                    text = nameOf(type),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (on) colors.onType else colors.onBand,
                    maxLines = 1,
                )
            }
        }
    }
}

/** A white card (16 dp corners, no border) that holds a page's content. */
@Composable
fun D3Card(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(KursbulSpacing.s4), content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier.fillMaxWidth().background(KursbulTheme.colors.surface, KursbulShapes.card).padding(padding),
        content = content,
    )
}

/** A row inside a card as its own quiet block (the web's `--field` rows: sessions, blocked kurums, payments). */
@Composable
fun FieldBlock(modifier: Modifier = Modifier, shape: androidx.compose.ui.graphics.Shape = KursbulShapes.card, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier.fillMaxWidth().background(KursbulTheme.colors.field, shape).padding(horizontal = 14.dp, vertical = 11.dp),
        content = content,
    )
}

/** A white card with a thick coloured bar on its [top] (a course, the code's info box) or its left edge (an application), cut by the card's corners. */
@Composable
fun BarCard(bar: Color, modifier: Modifier = Modifier, top: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val thick = if (top) 8.dp else 7.dp
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(KursbulShapes.card)
            .background(KursbulTheme.colors.surface)
            .drawBehind { drawRect(bar, size = if (top) Size(size.width, thick.toPx()) else Size(thick.toPx(), size.height)) }
            .padding(KursbulSpacing.s4)
            .padding(top = if (top) thick else 0.dp, start = if (top) 0.dp else KursbulSpacing.s1),
        content = content,
    )
}

/** A solid pill on the band: the course type in its colour (with the icon) or the branch in the action blue (web `.typepill`, `.tag`). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun TypeAndBranch(type: CourseType, typeName: String?, branch: String, modifier: Modifier = Modifier) {
    val colors = KursbulTheme.colors
    androidx.compose.foundation.layout.FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
        verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
    ) {
        val style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
        if (typeName != null) {
            Row(
                modifier = Modifier
                    .heightIn(min = KursbulSpacing.touch)
                    .background(colors.typeColor(type), KursbulShapes.pill)
                    .padding(start = KursbulSpacing.s1 + 1.dp, end = KursbulSpacing.s4),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
            ) {
                TypeDot(type, inverted = true)
                Text(text = typeName, style = style, color = if (type == CourseType.UNKNOWN) colors.onPrimary else colors.onType)
            }
        }
        if (branch.isNotEmpty()) {
            Row(
                modifier = Modifier.heightIn(min = KursbulSpacing.touch).background(colors.primary, KursbulShapes.pill).padding(horizontal = KursbulSpacing.s4),
                verticalAlignment = Alignment.CenterVertically,
            ) { Text(text = branch, style = style, color = colors.onPrimary) }
        }
    }
}

/** A small glass label on the band (web `.glass`): a badge, a place, a count. [solid]: white with navy text ("not accepting"). */
@Composable
fun GlassPill(text: String, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null, solid: Boolean = false) {
    val colors = KursbulTheme.colors
    val ink = if (solid) colors.band else colors.onBand
    Row(
        modifier = modifier
            .heightIn(min = KursbulSpacing.s6)
            .background(if (solid) colors.onBand else colors.glassStrong, KursbulShapes.pill)
            .padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s1),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s2),
    ) {
        if (icon != null) Icon(painterResource(icon), contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
        Text(text = text, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = ink)
    }
}

/** A coloured circle with an icon (web `.dot`): key facts of a course, contact rows, venues. */
@Composable
fun IconCircle(@DrawableRes icon: Int, fill: Color, ink: Color, modifier: Modifier = Modifier, size: Dp = 38.dp) {
    Box(modifier = modifier.size(size).background(fill, KursbulShapes.pill), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), contentDescription = null, tint = ink, modifier = Modifier.size(size * 0.53f))
    }
}

/** A section of a page: a card whose heading has a coloured bar in front of it (the web card heading). */
@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    accent: Color = KursbulTheme.colors.primary,
    /** An optional small button at the right end of the title row (Düzenle). */
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = KursbulTheme.colors
    D3Card(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
            // The kurum panel has a small round dot instead of the bar (web `.hdot`)
            if (LocalQuietPanel.current) {
                Box(Modifier.size(KursbulSpacing.s3).background(accent, KursbulShapes.pill))
            } else {
                Box(Modifier.size(width = 7.dp, height = 23.dp).background(accent, RoundedCornerShape(4.dp)))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = KursbulType.cardTitle, fontWeight = FontWeight(KursbulType.BLACK_WEIGHT), letterSpacing = (-0.025).em),
                color = colors.ink,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            if (action != null) action()
        }
        Column(modifier = Modifier.padding(top = KursbulSpacing.s3), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s3), content = content)
    }
}

/**
 * A segmented switch (the web Görünüm one): one rounded track in the field colour, the chosen segment filled with the action blue.
 * Each segment is a radio button of one group; [label] names the group for screen readers.
 */
@Composable
fun <T> SegmentedSwitch(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val colors = KursbulTheme.colors
    Row(
        modifier = modifier.fillMaxWidth().background(colors.field, KursbulShapes.pill).padding(KursbulSpacing.s1),
        horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
    ) {
        for ((value, name) in options) {
            val on = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = KursbulSpacing.segment)
                    .clip(KursbulShapes.pill)
                    .background(if (on) colors.primary else Color.Transparent)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onSelect(value) })
                    .padding(horizontal = KursbulSpacing.s3),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (on) colors.onPrimary else colors.muted,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

/** The danger button of a dialog: the art coral with the dark type text on it (never white on coral). [soft]: on a page, the web's red tint. */
@Composable
fun DangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @androidx.annotation.DrawableRes icon: Int? = null,
    soft: Boolean = false,
    /** false: as wide as its text. */
    wide: Boolean = true,
    /** A low box close around its text, for a page's head; the area to tap stays 48 dp. */
    compact: Boolean = false,
) {
    val colors = KursbulTheme.colors
    val fill = if (soft) colors.errorSoft.compositeOver(colors.surface) else colors.danger
    val ink = if (soft) colors.error else colors.onDanger
    if (compact) {
        androidx.compose.material3.Surface(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.semantics { role = androidx.compose.ui.semantics.Role.Button },
            shape = controlShape(),
            color = if (enabled) fill else fill.copy(alpha = 0.5f),
            contentColor = ink,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s1),
                modifier = Modifier.padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s2),
            ) {
                if (icon != null) Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
                Text(text = text, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
            }
        }
        return
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = (if (wide) modifier.fillMaxWidth() else modifier).defaultMinSize(minHeight = KursbulSpacing.target),
        shape = controlShape(),
        colors = ButtonDefaults.buttonColors(
            containerColor = fill,
            contentColor = ink,
            disabledContainerColor = fill.copy(alpha = 0.5f),
            disabledContentColor = ink,
        ),
    ) {
        if (icon != null) {
            ButtonIcon(icon)
            androidx.compose.foundation.layout.Spacer(Modifier.width(KursbulSpacing.s2))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (soft) FontWeight.SemiBold else FontWeight.ExtraBold), maxLines = 1)
    }
}

/** The panel's green "yes" (web `.btn.go`): Yayınla, Kabul et. The sports green with the dark type text and a tick. */
@Composable
fun GoButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, busy: Boolean = false) =
    ExcelButton(text = text, onClick = onClick, modifier = modifier, enabled = enabled, busy = busy, icon = com.kursbul.app.R.drawable.ic_check)

/** The navy strip behind the status bar: pages scroll under it, so the white status icons stay readable (the web sticky header). */
@Composable
fun StatusBarScrim(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(KursbulTheme.colors.band))
}

/**
 * The buttons of a confirmation dialog (owner 2026-12-20): the action full width, and "Vazgeç" as a full-width soft button right under
 * it, so the two line up. Pass it as `confirmButton` and leave `dismissButton` out. [confirm] gets the full-width modifier.
 */
@Composable
fun DialogButtons(
    cancelText: String,
    onCancel: () -> Unit,
    cancelEnabled: Boolean = true,
    confirm: @Composable (Modifier) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s2)) {
        confirm(Modifier.fillMaxWidth())
        SecondaryButton(text = cancelText, onClick = onCancel, enabled = cancelEnabled, modifier = Modifier.fillMaxWidth())
    }
}

/** A tab's title on the band with the bell (Bildirimler) at its right end: every tab of the bottom bar has it (owner 2026-12-23). */
@Composable
fun BandTitleWithBell(title: String, onBell: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BandTitle(title, modifier = Modifier.weight(1f))
        NotificationBell(onBell)
    }
}

/**
 * The bell on the band (web SiteHeader): opens Bildirimler; a coral badge with the unread number ("99+" past 99) while anything is unread.
 * The number comes from the app's one counter ([com.kursbul.app.feature.notifications.UnreadNotifications]); it is read out with the name.
 */
@Composable
fun NotificationBell(onClick: () -> Unit) {
    val colors = KursbulTheme.colors
    val unread by com.kursbul.app.feature.auth.LocalAppContainer.current.unreadNotifications.count.collectAsState()
    val label = if (unread > 0) {
        androidx.compose.ui.res.pluralStringResource(com.kursbul.app.R.plurals.notifications_bell_unread, unread, unread)
    } else {
        androidx.compose.ui.res.stringResource(com.kursbul.app.R.string.notifications_open)
    }
    // The badge sits beside the button, not inside it: the button clips its content to its round shape
    Box {
        androidx.compose.material3.IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = label }) {
            Icon(painterResource(com.kursbul.app.R.drawable.ic_tab_bell), contentDescription = null, tint = colors.onBand)
        }
        if (unread > 0) {
            Text(
                text = if (unread > 99) "99+" else unread.toString(),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.onType,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-2).dp, y = 4.dp)
                    .background(colors.typeArt, KursbulShapes.pill)
                    .padding(horizontal = 6.dp, vertical = 1.dp)
                    .clearAndSetSemantics { },
            )
        }
    }
}
