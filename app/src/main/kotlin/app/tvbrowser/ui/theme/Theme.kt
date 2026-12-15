package app.tvbrowser.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import app.tvbrowser.data.BrowserTheme

@Composable
fun TVBrowserTheme(
    selectedTheme: BrowserTheme = BrowserTheme.WARM_DARK,
    content: @Composable () -> Unit
) {
    val backgroundColor = Color(selectedTheme.bgHex)
    val colors = darkColorScheme(
        surface = ThemeTokens.SurfaceContainerLow,
        background = backgroundColor,
        primary = ThemeTokens.Primary,
        primaryContainer = ThemeTokens.PrimaryContainer,
        onSurface = ThemeTokens.OnSurface,
        error = ThemeTokens.Error,
    )

    val typography = MaterialTheme.typography.copy(
        headlineMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontSize = ThemeTokens.HeadlineSize,
            color = ThemeTokens.OnSurface
        ),
        bodyMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontSize = ThemeTokens.BodySize,
            color = ThemeTokens.OnSurface
        ),
        labelSmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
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
