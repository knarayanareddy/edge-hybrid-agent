package com.edgehybrid.agent.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Single source of truth for the visual language.
 *
 * Direction: ChatGPT's message-first layout with Apple's type scale and material
 * restraint. The rules that produce that look:
 *
 *  - **Content is the interface.** Chrome recedes; there is no heavy card stack.
 *  - **One accent, used sparingly.** It marks the primary action or the active
 *    selection, never decoration.
 *  - **Type does the hierarchy.** Size and weight, not colour and not boxes.
 *  - **Separators over borders.** Hairlines and surface shifts, not outlined boxes.
 *
 * This replaces the previous `AuraTokens` object. That palette was a second,
 * competing colour system: it was referenced from exactly one screen
 * (`LibraryMemoryScreen.kt`) while the theme that actually rendered was the
 * scheme in `Theme.kt`. Two palettes meant one screen looked like a different
 * app from the rest. Everything now resolves through [MaterialTheme.colorScheme].
 */
object AuraTokens {

    // ---- Accent (Apple System Blue / Cobalt) -----------------------------
    val Accent = Color(0xFF007AFF)
    val AccentHover = Color(0xFF0062CC)
    val AccentPressed = Color(0xFF004EA2)
    val OnAccent = Color(0xFFFFFFFF)

    /** Low-emphasis wash for selected rows and chips. */
    val AccentSubtle = Color(0xFFE5F1FF)
    val AccentSubtleDark = Color(0xFF142B47)

    // ---- Light surfaces (Apple iOS grouped #F2F2F7 + #FFFFFF cards) ------
    val CanvasLight = Color(0xFFF2F2F7)
    val SurfaceLight = Color(0xFFFFFFFF)
    val SurfaceRaisedLight = Color(0xFFFFFFFF)
    val SurfaceSunkenLight = Color(0xFFE5E5EA)

    // ---- Dark surfaces (Apple iOS #000000 + #1C1C1E cards) ---------------
    val CanvasDark = Color(0xFF000000)
    val SurfaceDark = Color(0xFF1C1C1E)
    val SurfaceRaisedDark = Color(0xFF2C2C2E)
    val SurfaceSunkenDark = Color(0xFF1C1C1E)

    // ---- Text ------------------------------------------------------------
    val TextPrimaryLight = Color(0xFF000000)
    val TextSecondaryLight = Color(0xFF6C6C70)
    val TextTertiaryLight = Color(0xFF8E8E93)
    val TextPrimaryDark = Color(0xFFFFFFFF)
    val TextSecondaryDark = Color(0xFF8E8E93)
    val TextTertiaryDark = Color(0xFF636366)

    // ---- Lines -----------------------------------------------------------
    val SeparatorLight = Color(0x1F000000)
    val SeparatorDark = Color(0x29FFFFFF)
    val BorderLight = Color(0xFFD1D1D6)
    val BorderDark = Color(0xFF38383A)

    // ---- Semantic --------------------------------------------------------
    val Success = Color(0xFF1F9D55)
    val SuccessDark = Color(0xFF32D074)
    val Warning = Color(0xFFB7791F)
    val WarningDark = Color(0xFFE3A008)
    val Danger = Color(0xFFD0342C)
    val DangerDark = Color(0xFFFF453A)

    /** Soft danger wash for destructive chips and inline errors. */
    val ErrorContainer = Color(0xFFFCE8E6)
    val ErrorContainerDark = Color(0xFF3A1512)

    // ---- Spacing scale (4pt grid) ----------------------------------------
    // Named so layout code stops inventing one-off dp values.
    object Space {
        val xs = 4
        val sm = 8
        val md = 12
        val lg = 16
        val xl = 24
        val xxl = 32
    }

    // ---- Corner radii ----------------------------------------------------
    // Continuous-feeling radii: small for controls, larger for message bubbles.
    object Radius {
        val control = 12
        val bubble = 20
        val sheet = 28
        val pill = 999
    }
}