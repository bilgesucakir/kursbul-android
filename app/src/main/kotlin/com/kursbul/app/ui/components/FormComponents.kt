package com.kursbul.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.kursbul.app.R
import com.kursbul.app.ui.ErrorText
import com.kursbul.app.ui.resolve
import com.kursbul.app.ui.theme.KursbulShapes
import com.kursbul.app.ui.theme.KursbulSpacing
import com.kursbul.app.ui.theme.KursbulTheme

// The form parts of the sign-in screens, drawn with our tokens: fields are a soft grey box with no border (blue border only
// when focused, red when invalid), buttons are filled / soft blue / plain text, messages are tinted blocks. No outlines.

/** The text of an [ErrorText] in the current language. */
@Composable
fun ErrorText.text(): String = resolve(LocalResources.current)

/**
 * A labelled text field: the label sits above the box (the web `.field`), the problem or a hint under it.
 * [secret] makes a password field with a Göster / Gizle toggle.
 */
// The value-based TextField with a password transformation is marked deprecated in favour of the state-based secure fields;
// it still works and keeps our ViewModels on plain String state. Move to OutlinedSecureTextField when forms get TextFieldState.
@Suppress("DEPRECATION")
@Composable
fun KursbulTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    hint: String? = null,
    secret: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    /** False for a free text (a note): the box grows to several lines and Enter starts a new one. */
    singleLine: Boolean = true,
    /** Marked as wrong while the words are under another field (the two ages). */
    invalid: Boolean = false,
    /** The davet kodu: large, wide-spaced capitals in the middle of a tall field (web `.code-field`). */
    code: Boolean = false,
) {
    val colors = KursbulTheme.colors
    var visible by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = colors.ink)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().heightIn(min = if (code) 72.dp else KursbulSpacing.target),
            enabled = enabled,
            readOnly = readOnly,
            singleLine = singleLine,
            minLines = if (singleLine) 1 else 3,
            isError = error != null || invalid,
            textStyle = if (code) {
                MaterialTheme.typography.headlineMedium.copy(color = colors.ink, fontWeight = FontWeight.Black, letterSpacing = 0.2.em, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            } else {
                MaterialTheme.typography.bodyLarge.copy(color = colors.ink)
            },
            shape = controlShape(),
            visualTransformation = if (secret && !visible) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (secret) KeyboardType.Password else keyboardType,
                imeAction = imeAction,
                capitalization = if (code) androidx.compose.ui.text.input.KeyboardCapitalization.Characters else androidx.compose.ui.text.input.KeyboardCapitalization.Unspecified,
            ),
            keyboardActions = KeyboardActions(onAny = { onImeAction?.invoke() }),
            trailingIcon = if (secret) {
                {
                    TextButton(onClick = { visible = !visible }) {
                        Text(
                            text = stringResource(if (visible) R.string.action_hide_password else R.string.action_show_password),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.primaryText,
                        )
                    }
                }
            } else {
                null
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.field,
                unfocusedContainerColor = colors.field,
                disabledContainerColor = colors.field,
                errorContainerColor = colors.field,
                focusedBorderColor = colors.focus,
                unfocusedBorderColor = Color.Transparent,
                disabledBorderColor = Color.Transparent,
                errorBorderColor = colors.error,
                focusedTextColor = colors.ink,
                unfocusedTextColor = colors.ink,
                disabledTextColor = colors.faint,
                errorTextColor = colors.ink,
                cursorColor = colors.primary,
                errorCursorColor = colors.error,
            ),
        )
        when {
            error != null -> Text(
                text = error,
                style = MaterialTheme.typography.labelMedium,
                color = colors.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            hint != null -> Text(text = hint, style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
    }
}

@Composable
internal fun ButtonIcon(@androidx.annotation.DrawableRes icon: Int) {
    androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(icon), contentDescription = null, modifier = Modifier.size(KursbulSpacing.icon))
}

/** "Not (isteğe bağlı)": the mark of a field that may stay empty (web FormField `optional`). */
@Composable
fun optional(label: String): String = stringResource(R.string.label_optional, label)

/** The one filled button of a screen. While [busy] it says what it is doing and ignores taps. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    @androidx.annotation.DrawableRes icon: Int? = null,
    padding: PaddingValues = ButtonDefaults.ContentPadding,
    /** The symbol comes after the text (Devam →) instead of before it. */
    iconAfter: Boolean = false,
) {
    val colors = KursbulTheme.colors
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = KursbulSpacing.target),
        shape = controlShape(),
        contentPadding = padding,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.primary,
            contentColor = colors.onPrimary,
            disabledContainerColor = colors.primary.copy(alpha = 0.5f),
            disabledContentColor = colors.onPrimary,
        ),
    ) {
        if (icon != null && !busy && !iconAfter) {
            ButtonIcon(icon)
            androidx.compose.foundation.layout.Spacer(Modifier.width(KursbulSpacing.s2))
        }
        Text(text = if (busy) stringResource(R.string.action_working) else text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        if (icon != null && !busy && iconAfter) {
            androidx.compose.foundation.layout.Spacer(Modifier.width(KursbulSpacing.s2))
            ButtonIcon(icon)
        }
    }
}

/** The soft blue button (no border); [warn] makes it orange, for a step back that keeps the data (Pasife al, web `.btn.warn`). */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @androidx.annotation.DrawableRes icon: Int? = null,
    /** false: as wide as its text (a button at the end of a row), not the whole width. */
    fill: Boolean = true,
    warn: Boolean = false,
    /** Less space inside, so three small actions fit on one line of a card. */
    compact: Boolean = false,
) {
    val colors = KursbulTheme.colors
    val soft = (if (warn) colors.warningSoft else colors.primarySoft).compositeOver(colors.surface)
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = (if (fill) modifier.fillMaxWidth() else modifier).defaultMinSize(minHeight = KursbulSpacing.target),
        shape = controlShape(),
        colors = ButtonDefaults.buttonColors(
            containerColor = soft,
            contentColor = if (warn) colors.warning else colors.primaryText,
            disabledContainerColor = soft.copy(alpha = 0.5f),
            disabledContentColor = colors.faint,
        ),
        contentPadding = if (compact) androidx.compose.foundation.layout.PaddingValues(horizontal = KursbulSpacing.s3) else ButtonDefaults.ContentPadding,
    ) {
        if (icon != null) {
            ButtonIcon(icon)
            androidx.compose.foundation.layout.Spacer(Modifier.width(if (compact) KursbulSpacing.s1 else KursbulSpacing.s2))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

/** Every Excel button of the panel, import and export alike (web `.btn.excel` in the quiet panel): the sports green with dark text. */
@Composable
fun ExcelButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, busy: Boolean = false, @androidx.annotation.DrawableRes icon: Int = R.drawable.ic_download) {
    val colors = KursbulTheme.colors
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = KursbulSpacing.target),
        shape = controlShape(),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.typeSports,
            contentColor = colors.onType,
            disabledContainerColor = colors.typeSports.copy(alpha = 0.5f),
            disabledContentColor = colors.onType,
        ),
    ) {
        if (!busy) {
            ButtonIcon(icon)
            androidx.compose.foundation.layout.Spacer(Modifier.width(KursbulSpacing.s2))
        }
        Text(text = if (busy) stringResource(R.string.action_working) else text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

/** Plain blue text for a small action; [danger] makes it red (a removing action). */
@Composable
fun QuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @androidx.annotation.DrawableRes icon: Int? = null,
    iconAfter: Boolean = false,
    danger: Boolean = false,
) {
    val ink = if (danger) KursbulTheme.colors.error else KursbulTheme.colors.primaryText
    TextButton(
        onClick = onClick,
        enabled = enabled,
        colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = ink),
        modifier = modifier.defaultMinSize(minHeight = KursbulSpacing.target),
        shape = controlShape(),
    ) {
        if (icon != null && !iconAfter) {
            ButtonIcon(icon)
            androidx.compose.foundation.layout.Spacer(Modifier.width(KursbulSpacing.s2))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1)
        if (icon != null && iconAfter) {
            androidx.compose.foundation.layout.Spacer(Modifier.width(KursbulSpacing.s2))
            ButtonIcon(icon)
        }
    }
}

enum class MessageKind { INFO, SUCCESS, WARNING, ERROR }

private const val MESSAGE_MILLIS = 5_000L

/** True inside the kurum panel ([PageFrame] quiet): its messages have ink text on the D3 tints, as the web's `.d3-quiet .alert`. */
val LocalQuietPanel = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Corners of buttons and fields: pills on the user side, 12 dp in the kurum panel (web `--d3-radius-quiet`). */
@Composable
internal fun controlShape(): androidx.compose.foundation.shape.RoundedCornerShape = if (LocalQuietPanel.current) KursbulShapes.quiet else KursbulShapes.control

/** The panel's yellow notice (web `.alert.warning`) with its own content, e.g. the KVKK sentence and its tick box. */
@Composable
fun WarningBox(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val colors = KursbulTheme.colors
    Column(
        modifier = modifier.fillMaxWidth().background(colors.typeMusic.copy(alpha = 0.22f).compositeOver(colors.surface), KursbulShapes.card).padding(KursbulSpacing.s3),
        content = content,
    )
}

/** A tinted block at the top of the content (the web `PageMessage`): errors stay, nothing floats. */
@Composable
fun MessageBox(
    kind: MessageKind,
    text: String,
    modifier: Modifier = Modifier,
    /** Set for the answer to an action: adds the ×, and a good or neutral message closes by itself after 5 seconds, as on the web. */
    onClose: (() -> Unit)? = null,
    action: (@Composable () -> Unit)? = null,
) {
    if (onClose != null && (kind == MessageKind.SUCCESS || kind == MessageKind.INFO)) {
        val close by androidx.compose.runtime.rememberUpdatedState(onClose)
        androidx.compose.runtime.LaunchedEffect(text) {
            kotlinx.coroutines.delay(MESSAGE_MILLIS)
            close()
        }
    }
    val colors = KursbulTheme.colors
    val quiet = LocalQuietPanel.current
    val (soft, ink) = when (kind) {
        MessageKind.INFO -> colors.primarySoft to colors.ink
        MessageKind.WARNING -> if (quiet) colors.typeMusic.copy(alpha = 0.22f) to colors.ink else colors.warningSoft to colors.ink
        MessageKind.SUCCESS -> if (quiet) colors.typeSports.copy(alpha = 0.2f) to colors.ink else colors.successSoft to colors.success
        MessageKind.ERROR -> if (quiet) colors.typeArt.copy(alpha = 0.14f) to colors.error else colors.errorSoft to colors.error
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(soft.compositeOver(colors.surface), KursbulShapes.card)
            .padding(KursbulSpacing.s3)
            .semantics { liveRegion = if (kind == MessageKind.ERROR) LiveRegionMode.Assertive else LiveRegionMode.Polite },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(KursbulSpacing.s3)) {
            Text(text = text, style = MaterialTheme.typography.bodyLarge, color = ink, modifier = Modifier.weight(1f))
            action?.invoke()
            if (onClose != null) {
                androidx.compose.material3.IconButton(onClick = onClose, modifier = Modifier.size(KursbulSpacing.touch)) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.action_close), tint = ink, modifier = Modifier.size(KursbulSpacing.icon))
                }
            }
        }
    }
}

/**
 * A tick box with its sentence. [linkText] opens the legal text in the browser: when the sentence holds these words they are the link themselves
 * (owner 2026-12-28), otherwise the link is under the sentence.
 */
@Composable
fun ConsentRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit, text: String, linkText: String?, onLinkClick: () -> Unit, enabled: Boolean = true) {
    val colors = KursbulTheme.colors
    val at = linkText?.let { text.indexOf(it) } ?: -1
    val sentence = buildAnnotatedString {
        append(text)
        if (linkText != null && at >= 0) {
            val look = TextLinkStyles(SpanStyle(color = colors.primaryText, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline))
            addLink(LinkAnnotation.Clickable("legal", look) { onLinkClick() }, at, at + linkText.length)
        }
    }
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = KursbulSpacing.target)
                .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The whole row is the tap target; the box itself only draws.
            Checkbox(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
                colors = CheckboxDefaults.colors(
                    checkedColor = colors.primary,
                    uncheckedColor = colors.control,
                    checkmarkColor = colors.onPrimary,
                ),
            )
            Spacer(Modifier.width(KursbulSpacing.s2))
            Text(text = sentence, style = MaterialTheme.typography.bodyLarge, color = if (enabled) colors.ink else colors.faint, modifier = Modifier.weight(1f))
        }
        if (linkText != null && at < 0) {
            QuietButton(text = linkText, onClick = onLinkClick, modifier = Modifier.padding(start = KursbulSpacing.s6))
        }
    }
}

/** A labelled choice of a few options as one segmented switch (Kullanıcı / Kurum hesabı, Dil, Tema): the chosen segment is blue. */
@Composable
fun <T> ChoiceTiles(label: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, hint: String? = null) {
    val colors = KursbulTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(KursbulSpacing.s1)) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = colors.ink)
        SegmentedSwitch(options = options, selected = selected, onSelect = onSelect)
        // A short line about the chosen option, under the tiles (for example who an account type is for)
        if (hint != null) Text(text = hint, style = MaterialTheme.typography.bodySmall, color = colors.muted)
    }
}

/** A field that opens a list: the closed box shows the chosen text or the [placeholder]. */
@Composable
fun <T> DropdownField(
    placeholder: String,
    options: List<Pair<T, String>>,
    selected: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    invalid: Boolean = false,
    /** The heading an option stands under (web `optgroup`); written once above the first of them. */
    group: ((T) -> String?)? = null,
) {
    val colors = KursbulTheme.colors
    var open by remember { mutableStateOf(false) }
    val shown = options.firstOrNull { it.first == selected }?.second
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = KursbulSpacing.target)
                .background(colors.field, controlShape())
                .then(if (invalid) Modifier.border(1.dp, colors.error, controlShape()) else Modifier)
                .clickable(role = Role.DropdownList) { open = true }
                .padding(start = KursbulSpacing.s3, end = KursbulSpacing.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = shown ?: placeholder,
                style = MaterialTheme.typography.bodyLarge,
                color = if (shown != null) colors.ink else colors.faint,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Icon(painterResource(R.drawable.ic_chevron_down), contentDescription = null, tint = colors.muted, modifier = Modifier.size(KursbulSpacing.icon))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = colors.raised) {
            options.forEachIndexed { i, (value, name) ->
                val on = name == shown
                val heading = group?.invoke(value)
                if (heading != null && (i == 0 || group(options[i - 1].first) != heading)) {
                    Text(
                        text = heading,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.muted,
                        modifier = Modifier.padding(horizontal = KursbulSpacing.s3, vertical = KursbulSpacing.s2),
                    )
                }
                DropdownMenuItem(
                    // The chosen row is soft blue, as in the web's lists
                    modifier = if (on) Modifier.background(colors.primarySoft) else Modifier,
                    text = {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal),
                            color = if (on) colors.primaryText else colors.ink,
                        )
                    },
                    onClick = {
                        onSelect(value)
                        open = false
                    },
                )
            }
        }
    }
}
