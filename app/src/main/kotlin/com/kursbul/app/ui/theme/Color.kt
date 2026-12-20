package com.kursbul.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Every colour role of Design 3.0, palette "Arena" (kursbul-vue-ui `src/styles/tokens.css`, the `--d3-*` tokens; guide DESIGN-3.0.md).
 * Never write a colour into a screen: take it from [KursbulTheme.colors]. The old Grafit names (bg, surface, primary, ...) are kept and now
 * carry the Design 3.0 values, so every screen follows the theme; the new names below the "Design 3.0" comment are the ones Grafit did not have.
 * The full token table (web name, Compose name, light, dark) is in `docs/design-3.0.md`.
 */
@Immutable
class KursbulColors(
    /** Page background (`--d3-page`). */
    val bg: Color,
    /** Cards and sheets (`--d3-surface`). */
    val surface: Color,
    val raised: Color,
    val sunk: Color,
    /** Field and chip background (`--d3-field`). */
    val field: Color,
    val fieldHover: Color,
    val ink: Color,
    val muted: Color,
    val faint: Color,
    val line: Color,
    val control: Color,
    /** The action blue (`--d3-action`): buttons, selected items. The same in both themes. */
    val primary: Color,
    val primaryHover: Color,
    val onPrimary: Color,
    /** Text links and text on a tinted button (`--d3-link`). */
    val primaryText: Color,
    val primarySoft: Color,
    val primarySoftHover: Color,
    /** Small error text (`--d3-error-text`). */
    val error: Color,
    val errorSoft: Color,
    /** Green text and icon (`--d3-ok-text`). */
    val success: Color,
    val successSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val neutralSoft: Color,
    val excel: Color,
    val excelText: Color,
    val excelSoft: Color,
    val excelSoftHover: Color,
    /** The dimmed page behind a dialog (`--d3-scrim`). */
    val backdrop: Color,
    val isDark: Boolean,
    // ---- Design 3.0 ----
    /** The navy head band (`--d3-band`), the same in both themes. */
    val band: Color,
    val band2: Color,
    /** Text and icons on the band. */
    val onBand: Color,
    val onBandSoft: Color,
    /** A pill on the band (`--d3-glass`). */
    val glass: Color,
    val glassStrong: Color,
    /** The five course-type colours: always a fill, always with [onType] on it, never white. */
    val typeSports: Color,
    val typeArt: Color,
    val typeMusic: Color,
    val typeCrafts: Color,
    val typeEducation: Color,
    /** The dark text on a type colour (`--d3-on-type`). */
    val onType: Color,
    /** The saved heart (`--d3-saved`): a deeper coral on white, the art coral in dark. */
    val saved: Color,
    /** The search field on the band: white with dark text in both themes. */
    val fieldLight: Color,
    val inkLight: Color,
    val faintLight: Color,
) {
    /** The focus ring is the action blue on the page (`--focus`). */
    val focus: Color get() = primary

    /** The focus ring on the band is yellow (`.d3-band`). */
    val focusOnBand: Color get() = typeMusic

    /** The danger button: the art coral with the dark type text on it. */
    val danger: Color get() = typeArt
    val onDanger: Color get() = onType
}

/** `rgb(r g b / a)` from the CSS tokens. */
private fun rgba(r: Int, g: Int, b: Int, a: Float) = Color(r / 255f, g / 255f, b / 255f, a)

// The parts that are the same in both themes.
private val Band = Color(0xFF002A5E)
private val Band2 = Color(0xFF0A3772)
private val Action = Color(0xFF0067E6)
private val ActionHover = Color(0xFF0056C2)
private val TypeSports = Color(0xFF2EE88F)
private val TypeArt = Color(0xFFFF5A5A)
private val TypeMusic = Color(0xFFFFDD00)
private val TypeCrafts = Color(0xFFFF9F1C)
private val TypeEducation = Color(0xFF5AB8FF)
private val OnType = Color(0xFF001A3D)

/** Light (the default). */
internal val LightKursbulColors = KursbulColors(
    bg = Color(0xFFEEF2F7),
    surface = Color(0xFFFFFFFF),
    raised = Color(0xFFFFFFFF),
    sunk = Color(0xFFE6EBF2),
    field = Color(0xFFE6EBF2),
    fieldHover = Color(0xFFDAE1EB),
    ink = Color(0xFF0D1726),
    muted = Color(0xFF46536A),
    faint = Color(0xFF66728A),
    line = Color(0xFFE5E7EB),
    control = Color(0xFF8A919C),
    primary = Action,
    primaryHover = ActionHover,
    onPrimary = Color(0xFFFFFFFF),
    primaryText = Color(0xFF0060D6),
    primarySoft = rgba(0, 103, 230, 0.10f),
    primarySoftHover = rgba(0, 103, 230, 0.17f),
    error = Color(0xFFB3202C),
    errorSoft = rgba(179, 32, 44, 0.09f),
    success = Color(0xFF12764A),
    successSoft = rgba(18, 118, 74, 0.10f),
    warning = Color(0xFF8A5A00),
    warningSoft = rgba(214, 150, 20, 0.14f),
    neutralSoft = rgba(70, 83, 106, 0.10f),
    excel = Color(0xFF1D6F42),
    excelText = Color(0xFF175C36),
    excelSoft = rgba(29, 111, 66, 0.12f),
    excelSoftHover = rgba(29, 111, 66, 0.20f),
    backdrop = rgba(0, 18, 45, 0.55f),
    isDark = false,
    band = Band,
    band2 = Band2,
    onBand = Color(0xFFFFFFFF),
    onBandSoft = rgba(255, 255, 255, 0.85f),
    glass = rgba(255, 255, 255, 0.10f),
    glassStrong = rgba(255, 255, 255, 0.14f),
    typeSports = TypeSports,
    typeArt = TypeArt,
    typeMusic = TypeMusic,
    typeCrafts = TypeCrafts,
    typeEducation = TypeEducation,
    onType = OnType,
    saved = Color(0xFFD92D3A),
    fieldLight = Color(0xFFFFFFFF),
    inkLight = Color(0xFF0D1726),
    faintLight = Color(0xFF66728A),
)

/** Dark: deep navy page, the same action blue and the same band. Follows the device setting. */
internal val DarkKursbulColors = KursbulColors(
    bg = Color(0xFF07111F),
    surface = Color(0xFF0F1C30),
    raised = Color(0xFF162640),
    sunk = Color(0xFF1A2A42),
    field = Color(0xFF1A2A42),
    fieldHover = Color(0xFF243857),
    ink = Color(0xFFEEF3FA),
    muted = Color(0xFFA9B6C8),
    faint = Color(0xFF8494AA),
    line = Color(0xFF23262D),
    control = Color(0xFF6F757F),
    primary = Action,
    primaryHover = ActionHover,
    onPrimary = Color(0xFFFFFFFF),
    primaryText = Color(0xFF5AA6FF),
    primarySoft = rgba(90, 166, 255, 0.14f),
    primarySoftHover = rgba(90, 166, 255, 0.22f),
    error = Color(0xFFFF8C8C),
    errorSoft = rgba(255, 122, 122, 0.13f),
    success = Color(0xFF2EE88F),
    successSoft = rgba(46, 232, 143, 0.13f),
    warning = Color(0xFFF5B84A),
    warningSoft = rgba(245, 184, 74, 0.12f),
    neutralSoft = rgba(169, 182, 200, 0.12f),
    excel = Color(0xFF4FBF86),
    excelText = Color(0xFF6FD6A0),
    excelSoft = rgba(79, 191, 134, 0.14f),
    excelSoftHover = rgba(79, 191, 134, 0.23f),
    backdrop = rgba(0, 18, 45, 0.55f),
    isDark = true,
    band = Band,
    band2 = Band2,
    onBand = Color(0xFFFFFFFF),
    onBandSoft = rgba(255, 255, 255, 0.85f),
    glass = rgba(255, 255, 255, 0.10f),
    glassStrong = rgba(255, 255, 255, 0.14f),
    typeSports = TypeSports,
    typeArt = TypeArt,
    typeMusic = TypeMusic,
    typeCrafts = TypeCrafts,
    typeEducation = TypeEducation,
    onType = OnType,
    saved = TypeArt,
    fieldLight = Color(0xFFFFFFFF),
    inkLight = Color(0xFF0D1726),
    faintLight = Color(0xFF66728A),
)

/** The colour of MapLibre's own default marker (the web venue maps use that marker unchanged). */
internal val MapDefaultMarkerColor = Color(0xFF3FB1CE)
