package app.tvbrowser.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tvbrowser.data.AccentColor
import app.tvbrowser.data.BrowserTheme
import app.tvbrowser.data.Pin
import app.tvbrowser.data.PinDao
import app.tvbrowser.data.SearchEngine
import app.tvbrowser.data.SettingsRepository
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
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val pinDao: PinDao,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val pins: StateFlow<List<Pin>> = pinDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<UserSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    val adBlockMatcher = AdBlockMatcher()

    private val _activeUrl = MutableStateFlow<String?>(null)
    val activeUrl: StateFlow<String?> = _activeUrl.asStateFlow()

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
            is NavigationTarget.Url -> _activeUrl.value = target.url
            is NavigationTarget.Search -> _activeUrl.value = target.searchUrl
            is NavigationTarget.BlockedScheme -> {
                _statusBanner.value = "Blocked unsafe scheme: ${target.scheme}"
            }
        }
    }

    fun openUrl(url: String) {
        _activeUrl.value = url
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
        viewModelScope.launch { settingsRepository.setIncognito(!settings.value.incognitoMode) }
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

    fun clearBanner() {
        _statusBanner.value = null
    }
}
