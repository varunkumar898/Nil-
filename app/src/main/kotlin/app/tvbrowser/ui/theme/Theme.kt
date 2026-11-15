package app.tvbrowser.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontVariationSettings
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp

@Composable
fun TVBrowserTheme(content: @Composable () -> Unit) {
    // Map ThemeTokens to Material3 color scheme
    val colors = darkColorScheme(
        surface = ThemeTokens.SurfaceContainerLow,
        background = ThemeTokens.Background,
        primary = ThemeTokens.Primary,
        primaryContainer = ThemeTokens.PrimaryContainer,
        onSurface = ThemeTokens.OnSurface,
        error = ThemeTokens.Error,
    )

    // Simple typography using the token font names – assumes fonts are added in res/font
    val typography = MaterialTheme.typography.copy(
        headlineMedium = TextStyle(
            fontFamily = FontFamily(Font(resId = R.font.epilogue)),
            fontSize = ThemeTokens.HeadlineSize,
            color = ThemeTokens.OnSurface
        ),
        bodyMedium = TextStyle(
            fontFamily = FontFamily(Font(resId = R.font.space_grotesk)),
            fontSize = ThemeTokens.BodySize,
            color = ThemeTokens.OnSurface
        ),
        labelSmall = TextStyle(
            fontFamily = FontFamily(Font(resId = R.font.space_grotesk)),
            fontSize = ThemeTokens.SmallLabelSize,
            color = ThemeTokens.OnSurface
        )
    )

    MaterialTheme(
        colorScheme = colors,
        typography = typography,
        shapes = MaterialTheme.shapes.copy(
            medium = RoundedCornerShape(ThemeTokens.CornerRadius)
        ),
        content = content
    )
}
