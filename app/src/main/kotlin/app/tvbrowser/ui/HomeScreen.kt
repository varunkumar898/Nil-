package app.tvbrowser.ui

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.tvbrowser.data.AccentColor
import app.tvbrowser.data.BrowserTheme
import app.tvbrowser.data.Pin
import app.tvbrowser.data.RecentItem
import app.tvbrowser.data.SearchCategory
import app.tvbrowser.data.SearchEngine
import app.tvbrowser.data.TvSearchResponse
import app.tvbrowser.data.TvSearchResult
import app.tvbrowser.data.UserSettings
import app.tvbrowser.ui.theme.ThemeTokens
import app.tvbrowser.util.InputResolver
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(viewModel: HomeViewModel) {
    val pins by viewModel.pins.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val activeUrl by viewModel.activeUrl.collectAsState()
    val searchResponse by viewModel.searchResponse.collectAsState()
    val searchFallbackUrl by viewModel.searchFallbackUrl.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val lastFocusedResultUrl by viewModel.lastFocusedResultUrl.collectAsState()
    val suggestions by viewModel.suggestions.collectAsState()
    val availableUpdate by viewModel.availableUpdate.collectAsState()
    val pendingSettingsUpdate by viewModel.pendingSettingsUpdate.collectAsState()
    val statusBanner by viewModel.statusBanner.collectAsState()

    val context = LocalContext.current
    LaunchedEffect(Unit) {
        val pkg = androidx.webkit.WebViewCompat.getCurrentWebViewPackage(context)
        val major = pkg?.versionName?.substringBefore('.')?.toIntOrNull() ?: 0
        if (pkg == null || major in 1..89) {
            viewModel.showMessage("System WebView is outdated (${pkg?.versionName ?: "missing"}). Update Android System WebView in Play Store.")
        }
    }
    var showInlineKeyboard by remember { mutableStateOf(false) }
    var isPinMode by remember { mutableStateOf(false) }
    var showProfileDrawer by remember { mutableStateOf(false) }
    var editingPin by remember { mutableStateOf<Pin?>(null) }
    var queryBuffer by remember { mutableStateOf("") }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrEmpty()) {
                queryBuffer = spoken
                viewModel.navigateToInput(spoken)
            }
        }
    }

    if (activeUrl != null) {
        WebViewScreen(
            initialUrl = activeUrl!!,
            settings = settings,
            adBlockMatcher = viewModel.adBlockMatcher,
            onPinSite = { url, title, mode, zoom -> viewModel.pinSite(url, title, mode, zoom) },
            onVisit = { url, title -> viewModel.recordVisit(url, title) },
            onChangeSiteMode = { url, mode -> viewModel.setSiteMode(url, mode) },
            onChangeSiteZoom = { url, zoom -> viewModel.setSiteZoom(url, zoom) },
            onAllowDrm = { url -> viewModel.allowDrmForDomain(url) },
            onBlockedRedirect = { url -> viewModel.notifyBlockedRedirect(url) },
            onExitToHome = { viewModel.closeBrowser() }
        )
        return
    }

    BackHandler(enabled = showProfileDrawer || showInlineKeyboard || searchResponse != null) {
        when {
            showProfileDrawer -> showProfileDrawer = false
            showInlineKeyboard -> showInlineKeyboard = false
            searchResponse != null -> viewModel.clearSearchResults()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(settings.theme.bgHex))
            .onPreviewKeyEvent { ev ->
                if (ev.nativeKeyEvent.action == android.view.KeyEvent.ACTION_DOWN &&
                    (ev.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_VOICE_ASSIST ||
                        ev.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_ASSIST ||
                        ev.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_SEARCH)
                ) {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                        )
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to search")
                    }
                    runCatching { voiceLauncher.launch(intent) }
                        .onFailure { viewModel.showMessage("Voice search not available on this TV") }
                    true
                } else {
                    false
                }
            }
    ) {
        if (searchResponse != null && !showInlineKeyboard) {
            OrganicSearchResultsScreen(
                response = searchResponse!!,
                isSearching = isSearching,
                lastFocusedUrl = lastFocusedResultUrl,
                bgColor = Color(settings.theme.bgHex),
                accentColor = Color(settings.accentColor.hex),
                onEditSearch = {
                    queryBuffer = searchResponse!!.query
                    viewModel.clearSearchResults()
                    showInlineKeyboard = true
                },
                onOpenResult = { url, title -> viewModel.openSearchResult(url, title) },
                onRetrySearch = { viewModel.retrySearch() },
                onSelectSuggestion = { query ->
                    queryBuffer = query
                    viewModel.navigateToInput(query)
                },
                onOpenProfile = { showProfileDrawer = true },
                onBackHome = { viewModel.clearSearchResults() }
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(ThemeTokens.OverscanMargin),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
            TopStatusBar(
                incognitoMode = settings.incognitoMode,
                onOpenProfile = { showProfileDrawer = true }
            )

            // Center Omnibar with inline Mic button inside the bar
            OmnibarButton(
                queryBuffer = queryBuffer,
                keyboardOpen = showInlineKeyboard,
                accentColor = Color(settings.accentColor.hex),
                modifier = Modifier.fillMaxWidth(),
                onClick = { showInlineKeyboard = !showInlineKeyboard },
                onMicClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                        )
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to search")
                    }
                    runCatching { voiceLauncher.launch(intent) }
                        .onFailure { viewModel.showMessage("Voice search not available on this TV") }
                }
            )

            if (!settings.incognitoMode) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PinnedSitesGrid(
                        pins = pins,
                        onOpenPin = { pin -> viewModel.openPin(pin) },
                        onLongPressPin = { pin -> editingPin = pin },
                        onAddPortal = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = cm.primaryClip?.getItemAt(0)?.text?.toString()?.trim()
                            if (!clip.isNullOrEmpty() && (clip.startsWith("http://") || clip.startsWith("https://") || clip.contains("."))) {
                                queryBuffer = clip
                            }
                            isPinMode = true
                            showInlineKeyboard = true
                        }
                    )
                    if (settings.recentItems.isNotEmpty()) {
                        RecentItemsRow(
                            items = settings.recentItems.take(5),
                            accentColor = Color(settings.accentColor.hex),
                            onOpen = { item -> viewModel.openUrl(item.url, item.title) },
                            onLongPressPin = { item -> viewModel.pinSite(item.url, item.title) }
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(1.dp))
            }
        }
        }

        if (showInlineKeyboard) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 28.dp)
                    .fillMaxWidth(0.72f)
                    .background(ThemeTokens.SurfaceContainerLow.copy(alpha = 0.96f), RoundedCornerShape(20.dp))
                    .border(2.dp, Color(settings.accentColor.hex).copy(alpha = 0.7f), RoundedCornerShape(20.dp))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (suggestions.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(suggestions) { suggestion ->
                                DrawerChip(
                                    label = suggestion,
                                    selected = false,
                                    accentColor = Color(settings.accentColor.hex),
                                    onClick = {
                                        queryBuffer = suggestion
                                        showInlineKeyboard = false
                                        viewModel.navigateToInput(suggestion)
                                    }
                                )
                            }
                        }
                    }
                    InlineTvKeyboard(
                        goLabel = if (isPinMode) "PIN" else "GO",
                        onKey = { ch ->
                            queryBuffer += ch
                            viewModel.updateQuerySuggestions(queryBuffer)
                        },
                        onBackspace = {
                            if (queryBuffer.isNotEmpty()) {
                                queryBuffer = queryBuffer.dropLast(1)
                                viewModel.updateQuerySuggestions(queryBuffer)
                            }
                        },
                        onClear = {
                            queryBuffer = ""
                            viewModel.updateQuerySuggestions("")
                        },
                        onGo = {
                            showInlineKeyboard = false
                            if (isPinMode) {
                                isPinMode = false
                                viewModel.pinSite(queryBuffer, null)
                                queryBuffer = ""
                            } else {
                                viewModel.navigateToInput(queryBuffer)
                            }
                        }
                    )
                }
            }
        }

        if (showProfileDrawer) {
            ProfileSettingsDrawer(
                settings = settings,
                onToggleAdBlocker = { viewModel.toggleAdBlocker() },
                onToggleAutoCorrect = { viewModel.toggleAutoCorrect() },
                onToggleIncognito = { viewModel.toggleIncognito() },
                onSelectTheme = { viewModel.setTheme(it) },
                onSelectAccent = { viewModel.setAccentColor(it) },
                onSelectEngine = { viewModel.setSearchEngine(it) },
                pendingUpdateVersion = pendingSettingsUpdate?.version,
                onCheckUpdate = {
                    if (pendingSettingsUpdate != null) viewModel.installAvailableUpdate()
                    else viewModel.checkForOtaUpdate()
                },
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }

        editingPin?.let { pin ->
            val removeFocus = remember { FocusRequester() }
            LaunchedEffect(pin.id) { runCatching { removeFocus.requestFocus() } }
            Dialog(
                onDismissRequest = { editingPin = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.45f)
                        .background(ThemeTokens.SurfaceContainerLow, RoundedCornerShape(20.dp))
                        .border(2.dp, Color(settings.accentColor.hex), RoundedCornerShape(20.dp))
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "${pin.title} (${pin.siteMode})",
                        color = Color(settings.accentColor.hex),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    DrawerChip(
                        label = "Change Mode (${pin.siteMode})",
                        selected = false,
                        accentColor = Color(settings.accentColor.hex),
                        modifier = Modifier.focusRequester(removeFocus),
                        onClick = {
                            viewModel.cyclePinMode(pin)
                            editingPin = null
                        }
                    )
                    DrawerChip(
                        label = "Rename (add ' TV')",
                        selected = false,
                        accentColor = Color(settings.accentColor.hex),
                        onClick = {
                            viewModel.renamePin(pin, "${pin.title} TV")
                            editingPin = null
                        }
                    )
                    DrawerChip(
                        label = "Remove Pin",
                        selected = false,
                        accentColor = ThemeTokens.Error,
                        onClick = {
                            viewModel.removePin(pin)
                            editingPin = null
                        }
                    )
                }
            }
        }

        availableUpdate?.let { release ->
            val updateBtnFocus = remember { FocusRequester() }
            LaunchedEffect(release.version) {
                updateBtnFocus.requestFocus()
            }
            Dialog(
                onDismissRequest = { viewModel.dismissUpdateDialog() },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .background(ThemeTokens.SurfaceContainerLow, RoundedCornerShape(20.dp))
                        .border(2.dp, Color(settings.accentColor.hex), RoundedCornerShape(20.dp))
                        .padding(28.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "What's new in v${release.version}",
                        color = Color(settings.accentColor.hex),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = release.changelog.ifBlank { "Nil Search capsules, desktop WebView mode, and TV remote improvements." },
                        color = ThemeTokens.OnSurface,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier.focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DrawerChip(
                            label = "Update Now",
                            selected = true,
                            accentColor = Color(settings.accentColor.hex),
                            modifier = Modifier.focusRequester(updateBtnFocus),
                            onClick = { viewModel.installAvailableUpdate() }
                        )
                        DrawerChip(
                            label = "Remind Me Later",
                            selected = false,
                            accentColor = Color(settings.accentColor.hex),
                            onClick = { viewModel.dismissUpdateDialog() }
                        )
                    }
                }
            }
        }

        statusBanner?.let { msg ->
            LaunchedEffect(msg) {
                delay(2500)
                viewModel.clearBanner()
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp)
                    .background(ThemeTokens.SurfaceContainerHigh, RoundedCornerShape(12.dp))
                    .border(1.dp, ThemeTokens.PrimaryContainer, RoundedCornerShape(12.dp))
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text(text = msg, color = ThemeTokens.OnSurface)
            }
        }
    }
}

@Composable
private fun TopStatusBar(
    incognitoMode: Boolean,
    onOpenProfile: () -> Unit
) {
    var timeText by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        while (true) {
            timeText = fmt.format(Date())
            delay(30_000)
        }
    }

    var focused by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (incognitoMode) {
            Text(
                text = "Incognito",
                color = ThemeTokens.Primary,
                modifier = Modifier
                    .background(ThemeTokens.SurfaceContainerHigh, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
        }
        Text(text = timeText, color = ThemeTokens.OnSurface)
        Spacer(modifier = Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .size(40.dp)
                .scale(if (focused) ThemeTokens.FocusScale else 1f)
                .background(ThemeTokens.PrimaryContainer, CircleShape)
                .border(
                    width = if (focused) 2.dp else 0.dp,
                    color = if (focused) ThemeTokens.Primary else Color.Transparent,
                    shape = CircleShape
                )
                .onFocusChanged { focused = it.isFocused }
                .clickable { onOpenProfile() },
            contentAlignment = Alignment.Center
        ) {
            Text(text = "P", color = ThemeTokens.Background, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun OmnibarButton(
    queryBuffer: String,
    keyboardOpen: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onMicClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    var micFocused by remember { mutableStateOf(false) }
    val bg = if (focused) ThemeTokens.FocusFill else ThemeTokens.SurfaceContainerMid
    val borderColor = if (focused) accentColor else ThemeTokens.SurfaceContainerHigh

    Row(
        modifier = modifier
            .height(68.dp)
            .scale(if (focused || micFocused) 1.01f else 1f)
            .background(bg, RoundedCornerShape(ThemeTokens.CornerRadius))
            .border(2.dp, if (micFocused) accentColor else borderColor, RoundedCornerShape(ThemeTokens.CornerRadius))
            .padding(start = 24.dp, end = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .onFocusChanged { focused = it.isFocused }
                .clickable { onClick() },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = queryBuffer.ifEmpty { "Search or enter address" },
                color = if (queryBuffer.isEmpty()) ThemeTokens.Muted else ThemeTokens.OnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            if (keyboardOpen) {
                Text(
                    text = "Hide Keys",
                    color = accentColor,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
        }
        Box(
            modifier = Modifier
                .size(38.dp)
                .background(
                    if (micFocused) accentColor.copy(alpha = 0.25f) else Color.Transparent,
                    CircleShape
                )
                .border(
                    width = if (micFocused) 2.dp else 0.dp,
                    color = if (micFocused) accentColor else Color.Transparent,
                    shape = CircleShape
                )
                .onFocusChanged { micFocused = it.isFocused }
                .clickable { onMicClick() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = app.tvbrowser.R.drawable.ic_mic),
                contentDescription = "Voice search",
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun PinnedSitesGrid(
    pins: List<Pin>,
    onOpenPin: (Pin) -> Unit,
    onLongPressPin: (Pin) -> Unit,
    onAddPortal: () -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(7),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().height(160.dp)
    ) {
        items(pins, key = { it.id }) { pin ->
            PinTile(
                pin = pin,
                onClick = { onOpenPin(pin) },
                onLongClick = { onLongPressPin(pin) }
            )
        }
        item {
            AddTile(onClick = onAddPortal)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinTile(pin: Pin, onClick: () -> Unit, onLongClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .height(110.dp)
            .scale(if (focused) ThemeTokens.FocusScale else 1f)
            .background(
                if (focused) ThemeTokens.FocusFill else ThemeTokens.SurfaceContainerHigh,
                RoundedCornerShape(ThemeTokens.CornerRadius)
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) ThemeTokens.FocusBorder else ThemeTokens.SurfaceContainerLow,
                shape = RoundedCornerShape(ThemeTokens.CornerRadius)
            )
            .onFocusChanged { focused = it.isFocused }
            .combinedClickable(
                onClick = { onClick() },
                onLongClick = { onLongClick() }
            )
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(ThemeTokens.SurfaceContainerLow, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = pin.title.take(1).uppercase(),
                color = ThemeTokens.Primary,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = pin.title,
            color = ThemeTokens.OnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AddTile(onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .height(110.dp)
            .scale(if (focused) ThemeTokens.FocusScale else 1f)
            .background(
                if (focused) ThemeTokens.FocusFill else ThemeTokens.SurfaceContainerMid,
                RoundedCornerShape(ThemeTokens.CornerRadius)
            )
            .border(
                width = 2.dp,
                color = if (focused) ThemeTokens.FocusBorder else ThemeTokens.PrimaryContainer.copy(alpha = 0.5f),
                shape = RoundedCornerShape(ThemeTokens.CornerRadius)
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(text = "+", color = ThemeTokens.Primary, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = "Add", color = ThemeTokens.Primary)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentItemsRow(
    items: List<RecentItem>,
    accentColor: Color,
    onOpen: (RecentItem) -> Unit,
    onLongPressPin: (RecentItem) -> Unit
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(items) { item ->
            var focused by remember { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .background(
                        if (focused) ThemeTokens.FocusFill else ThemeTokens.SurfaceContainerMid,
                        RoundedCornerShape(10.dp)
                    )
                    .border(
                        width = if (focused) 2.dp else 1.dp,
                        color = if (focused) accentColor else ThemeTokens.SurfaceContainerHigh,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .onFocusChanged { focused = it.isFocused }
                    .combinedClickable(
                        onClick = { onOpen(item) },
                        onLongClick = { onLongPressPin(item) }
                    )
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = item.title,
                    color = ThemeTokens.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun InlineTvKeyboard(
    goLabel: String = "GO",
    onKey: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onGo: () -> Unit
) {
    val firstKeyFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        firstKeyFocus.requestFocus()
    }
    val rows = listOf(
        listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
        listOf("a", "s", "d", "f", "g", "h", "j", "k", "l", "DEL"),
        listOf("z", "x", "c", "v", "b", "n", "m", ".", "SPACE"),
        listOf("CLR", goLabel)
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        rows.forEachIndexed { rowIdx, row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEachIndexed { colIdx, label ->
                    val weight = when (label) {
                        goLabel -> 4f
                        "SPACE" -> 2f
                        else -> 1f
                    }
                    val mod = Modifier.weight(weight).let { m ->
                        if (rowIdx == 0 && colIdx == 0) m.focusRequester(firstKeyFocus) else m
                    }
                    KeyButton(
                        label = label,
                        highlighted = label == goLabel,
                        modifier = mod,
                        onClick = {
                            when (label) {
                                "DEL" -> onBackspace()
                                "SPACE" -> onKey(" ")
                                "CLR" -> onClear()
                                goLabel -> onGo()
                                else -> onKey(label)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun KeyButton(
    label: String,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> ThemeTokens.PrimaryContainer
        highlighted -> ThemeTokens.Primary
        else -> ThemeTokens.SurfaceContainerHigh
    }
    val fg = if (focused || highlighted) ThemeTokens.Background else ThemeTokens.OnSurface

    Box(
        modifier = modifier
            .height(44.dp)
            .background(bg, RoundedCornerShape(10.dp))
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) ThemeTokens.Primary else Color.Transparent,
                shape = RoundedCornerShape(10.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, color = fg, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun OrganicSearchResultsScreen(
    response: TvSearchResponse,
    isSearching: Boolean,
    lastFocusedUrl: String?,
    bgColor: Color,
    accentColor: Color,
    onEditSearch: () -> Unit,
    onOpenResult: (String, String) -> Unit,
    onRetrySearch: () -> Unit,
    onSelectSuggestion: (String) -> Unit,
    onOpenProfile: () -> Unit,
    onBackHome: () -> Unit
) {
    var selectedCategory by remember(response.query) { mutableStateOf(SearchCategory.ALL) }
    val webResults = remember(response, selectedCategory) {
        val base = response.results.filter { it.category != SearchCategory.IMAGES }
        when (selectedCategory) {
            SearchCategory.ALL -> base.ifEmpty { response.results }
            SearchCategory.IMAGES -> response.results.filter { it.category == SearchCategory.IMAGES }
            SearchCategory.VIDEOS -> response.results.filter { it.category == SearchCategory.VIDEOS }
        }
    }
    val imageResults = remember(response) {
        response.results.filter { it.category == SearchCategory.IMAGES }.take(8)
    }
    val retryFocusRequester = remember { FocusRequester() }
    val restoreFocusRequester = remember { FocusRequester() }

    LaunchedEffect(response.query, response.results.size, lastFocusedUrl, isSearching) {
        if (!isSearching && lastFocusedUrl != null && response.results.any { it.url == lastFocusedUrl }) {
            runCatching { restoreFocusRequester.requestFocus() }
        } else if (!isSearching && (response.errorMessage != null || response.results.isEmpty())) {
            runCatching { retryFocusRequester.requestFocus() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .padding(horizontal = 36.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header: Brand + Persistent Searchbar + Home + Account
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(accentColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "N", color = ThemeTokens.Background, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "Nil Search",
                    color = ThemeTokens.OnSurface,
                    style = MaterialTheme.typography.headlineMedium
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(ThemeTokens.SurfaceContainerMid, RoundedCornerShape(24.dp))
                    .border(1.dp, accentColor.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                    .clickable { onEditSearch() }
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    text = response.query,
                    color = ThemeTokens.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            DrawerChip(
                label = "Home",
                selected = false,
                accentColor = accentColor,
                onClick = onBackHome
            )

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(ThemeTokens.PrimaryContainer, CircleShape)
                    .clickable { onOpenProfile() },
                contentAlignment = Alignment.Center
            ) {
                Text(text = "P", color = ThemeTokens.Background, fontWeight = FontWeight.Bold)
            }
        }

        // Category Tabs: All / Images / Videos
        Row(
            modifier = Modifier.focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SearchCategory.entries.forEach { cat ->
                DrawerChip(
                    label = cat.label,
                    selected = selectedCategory == cat,
                    accentColor = accentColor,
                    onClick = { selectedCategory = cat }
                )
            }
        }

        when {
            isSearching -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        androidx.compose.material3.CircularProgressIndicator(color = accentColor)
                        Text(
                            text = "Searching Nil Search...",
                            color = ThemeTokens.OnSurface,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }

            response.errorMessage != null -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = response.errorMessage,
                            color = ThemeTokens.OnSurface,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        DrawerChip(
                            label = "Retry",
                            selected = true,
                            accentColor = accentColor,
                            onClick = onRetrySearch,
                            modifier = Modifier.focusRequester(retryFocusRequester)
                        )
                    }
                }
            }

            response.results.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "No results found for \"${response.query}\"",
                            color = ThemeTokens.OnSurface,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        DrawerChip(
                            label = "Retry",
                            selected = true,
                            accentColor = accentColor,
                            onClick = onRetrySearch,
                            modifier = Modifier.focusRequester(retryFocusRequester)
                        )
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Web results first
                    items(webResults, key = { it.url }) { item ->
                        val cardMod = if (item.url == lastFocusedUrl) {
                            Modifier.fillMaxWidth().focusRequester(restoreFocusRequester)
                        } else {
                            Modifier.fillMaxWidth()
                        }
                        OrganicResultCard(
                            item = item,
                            accentColor = accentColor,
                            modifier = cardMod,
                            onClick = { onOpenResult(item.url, item.title) }
                        )
                    }

                    // 2. Optional row of image results
                    if (selectedCategory == SearchCategory.ALL && imageResults.isNotEmpty()) {
                        item(key = "image_row_header") {
                            Text(
                                text = "Images",
                                color = accentColor,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                        item(key = "image_row") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(imageResults, key = { it.url }) { img ->
                                    val cardMod = if (img.url == lastFocusedUrl) {
                                        Modifier.width(260.dp).focusRequester(restoreFocusRequester)
                                    } else {
                                        Modifier.width(260.dp)
                                    }
                                    OrganicResultCard(
                                        item = img,
                                        accentColor = accentColor,
                                        modifier = cardMod,
                                        onClick = { onOpenResult(img.url, img.title) }
                                    )
                                }
                            }
                        }
                    }

                    // 3. Related searches
                    if (response.suggestions.isNotEmpty()) {
                        item(key = "related_header") {
                            Text(
                                text = "Related searches",
                                color = accentColor,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                        item(key = "related_row") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(response.suggestions) { suggestion ->
                                    DrawerChip(
                                        label = suggestion,
                                        selected = false,
                                        accentColor = accentColor,
                                        onClick = { onSelectSuggestion(suggestion) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrganicResultCard(
    item: TvSearchResult,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val platformName = remember(item.url) {
        val host = InputResolver.formatDisplayUrl(item.url).substringBefore('/')
        when {
            host.contains("youtube") -> "YouTube"
            host.contains("wikipedia") -> "Wikipedia"
            host.contains("reddit") -> "Reddit"
            host.contains("archive") -> "Archive.org"
            else -> host.substringBefore('.').replaceFirstChar { it.uppercase() }
        }
    }
    val capsuleShape = RoundedCornerShape(32.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .scale(if (focused) 1.02f else 1f)
            .clip(capsuleShape)
            .background(
                if (focused) ThemeTokens.FocusFill else ThemeTokens.SurfaceContainerLow,
                capsuleShape
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) accentColor else ThemeTokens.SurfaceContainerHigh,
                shape = capsuleShape
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 28.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = platformName,
            color = accentColor,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = item.url,
            color = ThemeTokens.Muted,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${item.title} · ${item.snippet}",
            color = ThemeTokens.OnSurface,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ProfileSettingsDrawer(
    settings: UserSettings,
    onToggleAdBlocker: () -> Unit,
    onToggleAutoCorrect: () -> Unit,
    onToggleIncognito: () -> Unit,
    onSelectTheme: (BrowserTheme) -> Unit,
    onSelectAccent: (AccentColor) -> Unit,
    onSelectEngine: (SearchEngine) -> Unit,
    pendingUpdateVersion: String?,
    onCheckUpdate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = Color(settings.accentColor.hex)
    Column(
        modifier = modifier
            .fillMaxWidth(0.45f)
            .fillMaxHeight()
            .background(ThemeTokens.SurfaceContainerLow, RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp))
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp))
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(text = "Settings", color = accent, style = MaterialTheme.typography.headlineMedium)

        DrawerToggleRow("Ad Blocker", settings.adBlockerEnabled, onToggleAdBlocker)
        DrawerToggleRow("Auto-Correct", settings.autoCorrectEnabled, onToggleAutoCorrect)
        DrawerToggleRow("Incognito", settings.incognitoMode, onToggleIncognito)
        if (pendingUpdateVersion != null) {
            DrawerToggleRow("Update v$pendingUpdateVersion", true, onCheckUpdate)
        }

        Text(text = "Theme", color = ThemeTokens.Muted)
        Row(
            modifier = Modifier.focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BrowserTheme.entries.forEach { theme ->
                DrawerChip(
                    label = theme.label,
                    selected = settings.theme == theme,
                    accentColor = accent,
                    onClick = { onSelectTheme(theme) }
                )
            }
        }

        Text(text = "Color", color = ThemeTokens.Muted)
        Row(
            modifier = Modifier.focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AccentColor.entries.forEach { colorOption ->
                var focused by remember { mutableStateOf(false) }
                val selected = settings.accentColor == colorOption
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .background(Color(colorOption.hex), CircleShape)
                        .border(
                            width = if (focused) 3.dp else if (selected) 2.dp else 1.dp,
                            color = when {
                                focused -> ThemeTokens.OnSurface
                                selected -> ThemeTokens.Background
                                else -> ThemeTokens.SurfaceContainerHigh
                            },
                            shape = CircleShape
                        )
                        .onFocusChanged { focused = it.isFocused }
                        .clickable { onSelectAccent(colorOption) }
                )
            }
        }

        Text(text = "Search Engine", color = ThemeTokens.Muted)
        Row(
            modifier = Modifier.focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SearchEngine.entries.take(4).forEach { engine ->
                DrawerChip(
                    label = engine.label,
                    selected = settings.searchEngine == engine,
                    accentColor = accent,
                    onClick = { onSelectEngine(engine) }
                )
            }
        }
    }
}

@Composable
private fun DrawerToggleRow(label: String, enabled: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (focused) ThemeTokens.FocusFill else ThemeTokens.SurfaceContainerMid,
                RoundedCornerShape(12.dp)
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) ThemeTokens.FocusBorder else ThemeTokens.SurfaceContainerHigh,
                shape = RoundedCornerShape(12.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = ThemeTokens.OnSurface)
        Text(
            text = if (enabled) "ON" else "OFF",
            color = if (enabled) ThemeTokens.Primary else ThemeTokens.Muted,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun DrawerChip(
    label: String,
    selected: Boolean,
    accentColor: Color = ThemeTokens.PrimaryContainer,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val chipShape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .clip(chipShape)
            .background(
                if (selected) accentColor else ThemeTokens.SurfaceContainerHigh,
                chipShape
            )
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) accentColor else Color.Transparent,
                shape = chipShape
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            color = if (selected) ThemeTokens.Background else ThemeTokens.OnSurface
        )
    }
}
