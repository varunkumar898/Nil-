package app.tvbrowser.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tvbrowser.data.AccentColor
import app.tvbrowser.data.BrowserTheme
import app.tvbrowser.data.OtaRelease
import app.tvbrowser.data.OtaUpdater
import app.tvbrowser.data.Pin
import app.tvbrowser.data.PinDao
import app.tvbrowser.data.SearchEngine
import app.tvbrowser.data.SearchRepository
import app.tvbrowser.data.SettingsRepository
import app.tvbrowser.data.SiteMode
import app.tvbrowser.data.TvSearchResponse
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val pinDao: PinDao,
    private val settingsRepository: SettingsRepository,
    private val searchRepository: SearchRepository,
    private val otaUpdater: OtaUpdater
) : ViewModel() {

    val pins: StateFlow<List<Pin>> = pinDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<UserSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    val adBlockMatcher = AdBlockMatcher()

    private val _activeUrl = MutableStateFlow<String?>(null)
    val activeUrl: StateFlow<String?> = _activeUrl.asStateFlow()

    private val _searchResponse = MutableStateFlow<TvSearchResponse?>(null)
    val searchResponse: StateFlow<TvSearchResponse?> = _searchResponse.asStateFlow()

    private val _searchFallbackUrl = MutableStateFlow<String?>(null)
    val searchFallbackUrl: StateFlow<String?> = _searchFallbackUrl.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _lastFocusedResultUrl = MutableStateFlow<String?>(null)
    val lastFocusedResultUrl: StateFlow<String?> = _lastFocusedResultUrl.asStateFlow()

    private val _suggestions = MutableStateFlow<List<String>>(emptyList())
    val suggestions: StateFlow<List<String>> = _suggestions.asStateFlow()

    private val _availableUpdate = MutableStateFlow<OtaRelease?>(null)
    val availableUpdate: StateFlow<OtaRelease?> = _availableUpdate.asStateFlow()

    private val _pendingSettingsUpdate = MutableStateFlow<OtaRelease?>(null)
    val pendingSettingsUpdate: StateFlow<OtaRelease?> = _pendingSettingsUpdate.asStateFlow()

    private var suggestJob: Job? = null
    private var searchJob: Job? = null
    private var lastSearchQuery: String = ""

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
            val found = otaUpdater.checkForUpdate()
            _availableUpdate.value = found
            _pendingSettingsUpdate.value = found
        }
    }

    fun navigateToInput(raw: String) {
        when (val target = InputResolver.resolveInput(raw, settings.value.searchEngine)) {
            is NavigationTarget.Empty -> Unit
            is NavigationTarget.Url -> {
                openUrl(target.url)
            }
            is NavigationTarget.Search -> {
                searchJob?.cancel()
                lastSearchQuery = target.query
                _lastFocusedResultUrl.value = null
                _searchFallbackUrl.value = target.searchUrl
                _isSearching.value = true
                _searchResponse.value = TvSearchResponse(query = target.query, results = emptyList())
                searchJob = viewModelScope.launch {
                    val response = searchRepository.search(target.query)
                    _isSearching.value = false
                    _searchResponse.value = response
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
            val release = otaUpdater.checkForUpdate()
            if (release != null) {
                _availableUpdate.value = release
                _pendingSettingsUpdate.value = release
                _statusBanner.value = "Update v${release.version} ready"
            } else {
                _statusBanner.value = "Up to date (v${BuildConfig.VERSION_NAME})"
            }
        }
    }

    fun installAvailableUpdate() {
        val release = _availableUpdate.value ?: _pendingSettingsUpdate.value ?: return
        viewModelScope.launch {
            _statusBanner.value = "Downloading v${release.version}..."
            val ok = otaUpdater.downloadAndInstall(release)
            if (!ok) _statusBanner.value = "Update download failed"
            _availableUpdate.value = null
        }
    }

    fun dismissUpdateDialog() {
        // Keep in Settings Auto-Update panel after dismissing the startup popup
        _availableUpdate.value = null
    }

    fun retrySearch() {
        if (lastSearchQuery.isNotBlank()) {
            navigateToInput(lastSearchQuery)
        }
    }

    fun clearSearchResults() {
        searchJob?.cancel()
        _isSearching.value = false
        _searchResponse.value = null
        _searchFallbackUrl.value = null
        _lastFocusedResultUrl.value = null
    }

    fun openSearchResult(url: String, title: String?) {
        _lastFocusedResultUrl.value = url
        openUrl(url, title, keepSearchResults = true)
    }

    fun openUrl(url: String, title: String? = null, keepSearchResults: Boolean = false) {
        if (!keepSearchResults) {
            _searchResponse.value = null
            _lastFocusedResultUrl.value = null
        }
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

    fun pinSite(
        rawUrl: String,
        pageTitle: String?,
        mode: SiteMode? = null,
        zoom: Int? = null
    ) {
        val cleanHost = InputResolver.formatDisplayUrl(rawUrl).substringBefore('/')
        if (cleanHost.isEmpty()) return
        val normalizedUrl = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
            rawUrl
        } else {
            "https://$cleanHost"
        }
        val title = pageTitle?.takeIf { it.isNotBlank() }
            ?: cleanHost.substringBefore('.').replaceFirstChar { it.uppercase() }
        val resolvedMode = mode ?: settings.value.siteModeFor(normalizedUrl)
        val resolvedZoom = zoom ?: settings.value.zoomFor(normalizedUrl)

        viewModelScope.launch {
            val existing = pinDao.findByUrl(normalizedUrl)
            if (existing == null) {
                pinDao.insert(
                    Pin(
                        title = title,
                        url = normalizedUrl,
                        order = pins.value.size,
                        siteMode = resolvedMode.name,
                        zoomPercent = resolvedZoom
                    )
                )
                _statusBanner.value = "Pinned $title"
            } else {
                pinDao.update(existing.copy(title = title, siteMode = resolvedMode.name, zoomPercent = resolvedZoom))
                _statusBanner.value = "Updated pin $title"
            }
        }
    }

    fun renamePin(pin: Pin, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch { pinDao.update(pin.copy(title = trimmed)) }
    }

    fun cyclePinMode(pin: Pin) {
        val modes = SiteMode.entries
        val current = runCatching { SiteMode.valueOf(pin.siteMode) }.getOrDefault(SiteMode.DESKTOP)
        val next = modes[(modes.indexOf(current) + 1) % modes.size]
        viewModelScope.launch {
            pinDao.update(pin.copy(siteMode = next.name))
            settingsRepository.setDomainSiteMode(pin.url, next)
        }
    }

    fun openPin(pin: Pin) {
        val mode = runCatching { SiteMode.valueOf(pin.siteMode) }.getOrDefault(SiteMode.DESKTOP)
        viewModelScope.launch {
            settingsRepository.setDomainSiteMode(pin.url, mode)
            settingsRepository.setDomainZoom(pin.url, pin.zoomPercent)
        }
        openUrl(pin.url, pin.title)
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

    fun setSiteMode(url: String, mode: SiteMode) {
        viewModelScope.launch { settingsRepository.setDomainSiteMode(url, mode) }
    }

    fun setSiteZoom(url: String, zoomPercent: Int) {
        viewModelScope.launch { settingsRepository.setDomainZoom(url, zoomPercent) }
    }

    fun allowDrmForDomain(url: String) {
        viewModelScope.launch { settingsRepository.allowDrmForDomain(url) }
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
