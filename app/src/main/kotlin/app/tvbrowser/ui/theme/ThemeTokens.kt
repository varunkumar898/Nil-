package app.tvbrowser.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Theme tokens as specified in the prompt
object ThemeTokens {
    // Colours (Warm dark palette)
    val Background = Color(0xFF131411)
    val SurfaceContainerLow = Color(0xFF1B1C19)
    val SurfaceContainerMid = Color(0xFF1F201D)
    val SurfaceContainerHigh = Color(0xFF292A27)
    val Primary = Color(0xFFE3C288) // champagne
    val PrimaryContainer = Color(0xFFBFA069)
    val OnSurface = Color(0xFFE4E2DD)
    val Muted = Color(0xFFD0C5B6)
    val Error = Color(0xFFFFB4AB)

    // Focus styling
    val FocusBorder = Color(0xFFBFA069)
    val FocusFill = Color(0x26C6A677) // rgba(198,166,117,0.15)
    val FocusGlow = Color(0x33E3C288) // soft champagne glow (approx)

    // Typography (assumes fonts are added under res/font)
    const val HeadlineFont = "epilogue"
    const val BodyFont = "space_grotesk"
    val HeadlineSize = 24.sp
    val BodySize = 16.sp
    val SmallLabelSize = 14.sp

    // Layout tokens (compact TV overscan so UI fills the full screen)
    val OverscanMargin = 24.dp
    val SpacingStep = 8.dp
    val CornerRadius = 16.dp // conflict noted in DECISIONS.md
    val FocusScale = 1.05f
    val ImageTileScale = 1.02f
}
