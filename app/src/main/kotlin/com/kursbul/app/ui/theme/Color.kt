package com.kursbul.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Every colour role of the Grafit design (kursbul-vue-ui `src/styles/tokens.css`, DESIGN.md section 2).
 * Never write a colour into a screen: take it from [KursbulTheme.colors]. Names follow the web tokens.
 */
@Immutable
class KursbulColors(
    val bg: Color,
    val surface: Color,
    val raised: Color,
    val sunk: Color,
    val field: Color,
    val fieldHover: Color,
    val ink: Color,
    val muted: Color,
    val faint: Color,
    val line: Color,
    val control: Color,
    val primary: Color,
    val primaryHover: Color,
    val onPrimary: Color,
    val primaryText: Color,
    val primarySoft: Color,
    val primarySoftHover: Color,
    val error: Color,
    val errorSoft: Color,
    val success: Color,
    val successSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val neutralSoft: Color,
    val excel: Color,
    val excelText: Color,
    val excelSoft: Color,
    val excelSoftHover: Color,
    val backdrop: Color,
    val isDark: Boolean,
) {
    /** The focus ring is the primary colour (`--focus`). */
    val focus: Color get() = primary
}

/** `rgb(r g b / a)` from the CSS tokens. */
private fun rgba(r: Int, g: Int, b: Int, a: Float) = Color(r / 255f, g / 255f, b / 255f, a)

/** Light (the default). */
internal val LightKursbulColors = KursbulColors(
    bg = Color(0xFFF4F5F7),
    surface = Color(0xFFFFFFFF),
    raised = Color(0xFFFFFFFF),
    sunk = Color(0xFFF5F6F8),
    field = Color(0xFFEBEEF2),
    fieldHover = Color(0xFFE2E6EB),
    ink = Color(0xFF111317),
    muted = Color(0xFF4B5260),
    faint = Color(0xFF626977),
    line = Color(0xFFE5E7EB),
    control = Color(0xFF8A919C),
    primary = Color(0xFF2456C9),
    primaryHover = Color(0xFF1D47A8),
    onPrimary = Color(0xFFFFFFFF),
    primaryText = Color(0xFF1F4BB3),
    primarySoft = rgba(36, 86, 201, 0.09f),
    primarySoftHover = rgba(36, 86, 201, 0.15f),
    error = Color(0xFFB42323),
    errorSoft = rgba(180, 35, 35, 0.09f),
    success = Color(0xFF157347),
    successSoft = rgba(21, 115, 71, 0.10f),
    warning = Color(0xFF8A5A00),
    warningSoft = rgba(214, 150, 20, 0.14f),
    neutralSoft = rgba(75, 82, 96, 0.10f),
    excel = Color(0xFF1D6F42),
    excelText = Color(0xFF175C36),
    excelSoft = rgba(29, 111, 66, 0.12f),
    excelSoftHover = rgba(29, 111, 66, 0.20f),
    backdrop = rgba(0, 0, 0, 0.45f),
    isDark = false,
)

/** Dark (Grafit): neutral charcoal, one blue. Follows the device setting. */
internal val DarkKursbulColors = KursbulColors(
    bg = Color(0xFF0E0F12),
    surface = Color(0xFF17191E),
    raised = Color(0xFF1F2228),
    sunk = Color(0xFF1B1D22),
    field = Color(0xFF272B33),
    fieldHover = Color(0xFF30343D),
    ink = Color(0xFFF2F3F5),
    muted = Color(0xFFADB2BC),
    faint = Color(0xFF8B919B),
    line = Color(0xFF23262D),
    control = Color(0xFF6F757F),
    primary = Color(0xFF6C9BFF),
    primaryHover = Color(0xFF8DB2FF),
    onPrimary = Color(0xFF0E0F12),
    primaryText = Color(0xFF93B5FF),
    primarySoft = rgba(108, 155, 255, 0.13f),
    primarySoftHover = rgba(108, 155, 255, 0.21f),
    error = Color(0xFFFF8A8A),
    errorSoft = rgba(255, 122, 122, 0.13f),
    success = Color(0xFF4ADE9A),
    successSoft = rgba(74, 222, 154, 0.13f),
    warning = Color(0xFFF5B84A),
    warningSoft = rgba(245, 184, 74, 0.12f),
    neutralSoft = rgba(173, 178, 188, 0.12f),
    excel = Color(0xFF4FBF86),
    excelText = Color(0xFF6FD6A0),
    excelSoft = rgba(79, 191, 134, 0.14f),
    excelSoftHover = rgba(79, 191, 134, 0.23f),
    backdrop = rgba(0, 0, 0, 0.45f),
    isDark = true,
)
