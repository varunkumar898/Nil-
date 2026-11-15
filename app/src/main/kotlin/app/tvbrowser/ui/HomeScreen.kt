package app.tvbrowser.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tvbrowser.ui.theme.ThemeTokens
import app.tvbrowser.data.Pin
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import app.tvbrowser.ui.HomeViewModel

@Composable
fun HomeScreen(viewModel: HomeViewModel = viewModel()) {
    val pins = viewModel.pins.collectAsState(initial = emptyList())
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ThemeTokens.Background)
            .padding(ThemeTokens.OverscanMargin)
    ) {
        TopBar()
        Spacer(modifier = Modifier.height(ThemeTokens.SpacingStep))
        Omnibar()
        Spacer(modifier = Modifier.height(ThemeTokens.SpacingStep))
        PinGrid(pins = pins.value)
    }
}

@Composable
fun TopBar() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left side empty per spec
        Box(modifier = Modifier.weight(1f))
        // Right side: placeholder icons for connection, clock, avatar
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(id = android.R.drawable.stat_notify_sync),
                contentDescription = "Connection",
                tint = ThemeTokens.OnSurface,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "12:34",
                color = ThemeTokens.OnSurface,
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                painter = painterResource(id = android.R.drawable.sym_def_app_icon),
                contentDescription = "Profile",
                tint = ThemeTokens.Primary,
                modifier = Modifier.size(32.dp)
            )
        }
    }
}

@Composable
fun Omnibar() {
    // Simplified omnibar placeholder – a box with focus handling
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(76.dp)
            .background(ThemeTokens.SurfaceContainerMid, shape = androidx.compose.foundation.shape.RoundedCornerShape(ThemeTokens.CornerRadius))
            .focusable()
    ) {
        Text(
            text = "Search or type address…",
            color = ThemeTokens.Muted,
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 16.dp),
            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
fun PinGrid(pins: List<Pin>) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(7),
        horizontalArrangement = Arrangement.spacedBy(ThemeTokens.SpacingStep),
        verticalArrangement = Arrangement.spacedBy(ThemeTokens.SpacingStep),
        modifier = Modifier.fillMaxSize()
    ) {
        items(pins) { pin ->
            PinTile(pin = pin)
        }
        // Add Portal tile
        item {
            AddPortalTile()
        }
    }
}

@Composable
fun PinTile(pin: Pin) {
    Box(
        modifier = Modifier
            .size(width = 140.dp, height = 140.dp)
            .background(ThemeTokens.SurfaceContainerHigh, shape = androidx.compose.foundation.shape.RoundedCornerShape(ThemeTokens.CornerRadius))
            .clickable { /* TODO: open pin */ }
            .focusable()
    ) {
        // Placeholder favicon
        Icon(
            painter = painterResource(id = android.R.drawable.ic_menu_compass),
            contentDescription = null,
            tint = ThemeTokens.Primary,
            modifier = Modifier.size(48.dp).align(Alignment.Center)
        )
        Text(
            text = pin.title,
            color = ThemeTokens.OnSurface,
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            maxLines = 1,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp)
        )
    }
}

@Composable
fun AddPortalTile() {
    Box(
        modifier = Modifier
            .size(width = 140.dp, height = 140.dp)
            .background(ThemeTokens.SurfaceContainerMid, shape = androidx.compose.foundation.shape.RoundedCornerShape(ThemeTokens.CornerRadius))
            .clickable { /* TODO: open add dialog */ }
            .focusable()
    ) {
        Icon(
            painter = painterResource(id = android.R.drawable.ic_input_add),
            contentDescription = "Add Portal",
            tint = ThemeTokens.Primary,
            modifier = Modifier.size(48.dp).align(Alignment.Center)
        )
        Text(
            text = "Add Portal",
            color = ThemeTokens.OnSurface,
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp)
        )
    }
}
