package app.tvbrowser.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tvbrowser.data.AccentColor
import app.tvbrowser.data.BrowserTheme
import app.tvbrowser.data.Pin
import app.tvbrowser.data.PinDao
import app.tvbrowser.data.SearchEngine
import app.tvbrowser.data.SearchRepository
import app.tvbrowser.data.SettingsRepository
import app.tvbrowser.data.TvSearchResult
import app.tvbrowser.data.UserSettings
import app.tvbrowser.util.AdBlockMatcher
import app.tvbrowser.util.InputResolver
import app.tvbrowser.util.NavigationTarget
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import app.tvbrowser.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val pinDao: PinDao,
    private val settingsRepository: SettingsRepository,
    private val searchRepository: SearchRepository
) : ViewModel() {

    val pins: StateFlow<List<Pin>> = pinDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<UserSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    val adBlockMatcher = AdBlockMatcher()

    private val _activeUrl = MutableStateFlow<String?>(null)
    val activeUrl: StateFlow<String?> = _activeUrl.asStateFlow()

    private val _searchResults = MutableStateFlow<List<TvSearchResult>?>(null)
    val searchResults: StateFlow<List<TvSearchResult>?> = _searchResults.asStateFlow()

    private val _searchFallbackUrl = MutableStateFlow<String?>(null)
    val searchFallbackUrl: StateFlow<String?> = _searchFallbackUrl.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _suggestions = MutableStateFlow<List<String>>(emptyList())
    val suggestions: StateFlow<List<String>> = _suggestions.asStateFlow()

    private var suggestJob: Job? = null

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    init {
        viewModelScope.launch {
            if (pinDao.count() == 0) {
                val defaults = listOf(
                    Pin(title = "YouTube", url = "https://www.youtube.com", order = 0),
                    Pin(title = "Wikipedia", url = "https://www.wikipedia.org", order = 1),
                    Pin(title = "DuckDuckGo", url = "https://duckduckgo.com", order = 2),
                    Pin(title = "Archive", url = "https://archive.org", order = 3)
                )
                defaults.forEach { pinDao.insert(it) }
            }
        }
    }

    fun navigateToInput(raw: String) {
        when (val target = InputResolver.resolveInput(raw, settings.value.searchEngine)) {
            is NavigationTarget.Empty -> Unit
            is NavigationTarget.Url -> {
                openUrl(target.url)
            }
            is NavigationTarget.Search -> {
                _searchFallbackUrl.value = target.searchUrl
                _isSearching.value = true
                viewModelScope.launch {
                    val results = searchRepository.search(target.query)
                    _isSearching.value = false
                    if (results.isEmpty()) {
                        _activeUrl.value = target.searchUrl
                    } else {
                        _searchResults.value = results
                    }
                }
            }
            is NavigationTarget.BlockedScheme -> {
                _statusBanner.value = "Blocked unsafe scheme: ${target.scheme}"
            }
        }
    }

    fun updateQuerySuggestions(query: String) {
        suggestJob?.cancel()
        if (query.trim().length < 2) {
            _suggestions.value = emptyList()
            return
        }
        suggestJob = viewModelScope.launch {
            delay(300)
            _suggestions.value = searchRepository.suggest(query)
        }
    }

    fun checkForOtaUpdate() {
        viewModelScope.launch {
            _statusBanner.value = "Checking for updates..."
            val msg = withContext(Dispatchers.IO) {
                runCatching {
                    val client = OkHttpClient()
                    val req = Request.Builder()
                        .url("https://api.github.com/repos/varunkumar898/Nil-/releases/latest")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use "Up to date (v${BuildConfig.VERSION_NAME})"
                        val tag = JSONObject(resp.body?.string() ?: "{}").optString("tag_name")
                        if (tag.isNotBlank() && tag.removePrefix("v") != BuildConfig.VERSION_NAME) {
                            "Update available: $tag"
                        } else {
                            "Up to date (v${BuildConfig.VERSION_NAME})"
                        }
                    }
                }.getOrElse { "Update check failed (offline)" }
            }
            _statusBanner.value = msg
        }
    }

    fun clearSearchResults() {
        _searchResults.value = null
        _searchFallbackUrl.value = null
    }

    fun openUrl(url: String, title: String? = null) {
        _searchResults.value = null
        _activeUrl.value = url
        if (!settings.value.incognitoMode) {
            val label = title?.takeIf { it.isNotBlank() }
                ?: InputResolver.formatDisplayUrl(url).substringBefore('/')
            viewModelScope.launch { settingsRepository.addRecent(label, url) }
        }
    }

    fun recordVisit(url: String, title: String?) {
        if (!settings.value.incognitoMode && url.startsWith("http")) {
            val label = title?.takeIf { it.isNotBlank() }
                ?: InputResolver.formatDisplayUrl(url).substringBefore('/')
            viewModelScope.launch { settingsRepository.addRecent(label, url) }
        }
    }

    fun closeBrowser() {
        _activeUrl.value = null
    }

    fun pinSite(rawUrl: String, pageTitle: String?) {
        val cleanHost = InputResolver.formatDisplayUrl(rawUrl).substringBefore('/')
        if (cleanHost.isEmpty()) return
        val normalizedUrl = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
            rawUrl
        } else {
            "https://$cleanHost"
        }
        val title = pageTitle?.takeIf { it.isNotBlank() }
            ?: cleanHost.substringBefore('.').replaceFirstChar { it.uppercase() }

        viewModelScope.launch {
            val existing = pinDao.findByUrl(normalizedUrl)
            if (existing == null) {
                pinDao.insert(Pin(title = title, url = normalizedUrl, order = pins.value.size))
                _statusBanner.value = "Pinned $title"
            } else {
                _statusBanner.value = "$title already pinned"
            }
        }
    }

    fun removePin(pin: Pin) {
        viewModelScope.launch { pinDao.delete(pin) }
    }

    fun setTheme(theme: BrowserTheme) {
        viewModelScope.launch { settingsRepository.setTheme(theme) }
    }

    fun setAccentColor(accent: AccentColor) {
        viewModelScope.launch { settingsRepository.setAccentColor(accent) }
    }

    fun setSearchEngine(engine: SearchEngine) {
        viewModelScope.launch { settingsRepository.setSearchEngine(engine) }
    }

    fun toggleIncognito() {
        val next = !settings.value.incognitoMode
        viewModelScope.launch {
            settingsRepository.setIncognito(next)
            if (next) settingsRepository.clearRecents()
        }
    }

    fun toggleAdBlocker() {
        viewModelScope.launch { settingsRepository.setAdBlocker(!settings.value.adBlockerEnabled) }
    }

    fun toggleAutoCorrect() {
        viewModelScope.launch { settingsRepository.setAutoCorrect(!settings.value.autoCorrectEnabled) }
    }

    fun notifyBlockedRedirect(targetUrl: String) {
        _statusBanner.value = "Auto-closed external app redirect"
    }

    fun showMessage(msg: String) {
        _statusBanner.value = msg
    }

    fun clearBanner() {
        _statusBanner.value = null
    }
}
