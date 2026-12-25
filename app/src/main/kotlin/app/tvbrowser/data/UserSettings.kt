package app.tvbrowser.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore(name = "tvbrowser_settings")

enum class SiteMode(val label: String, val userAgent: String) {
    TV(
        label = "TV",
        userAgent = "Mozilla/5.0 (SMART-TV; Linux; Tizen 6.5) AppleWebKit/537.36 (KHTML, like Gecko) 85.0.4183.93/6.5 TV Safari/537.36"
    ),
    DESKTOP(
        label = "Desktop",
        userAgent = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    ),
    MOBILE(
        label = "Mobile",
        userAgent = "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    );

    companion object {
        fun normalizeDomain(url: String): String {
            return url.trim()
                .removePrefix("https://")
                .removePrefix("http://")
                .removePrefix("www.")
                .removePrefix("m.")
                .substringBefore('/')
                .substringBefore(':')
                .lowercase()
        }

        fun defaultForDomain(domain: String): SiteMode {
            return if (domain == "youtube.com" || domain.endsWith(".youtube.com")) TV else DESKTOP
        }

        fun applyUrlRewrite(url: String, mode: SiteMode): String {
            val domain = normalizeDomain(url)
            if (mode == TV && (domain == "youtube.com" || domain.endsWith(".youtube.com"))) {
                val path = url.substringAfter("youtube.com", "")
                if (path.isEmpty() || path == "/" || path.startsWith("/?")) {
                    return "https://www.youtube.com/tv"
                }
            }
            return url
        }
    }
}

enum class BrowserTheme(val label: String, val bgHex: Long) {
    WARM_DARK("Warm", 0xFF131411),
    OLED_BLACK("Black", 0xFF000000),
    SLATE("Slate", 0xFF181A1F)
}

enum class AccentColor(val label: String, val hex: Long) {
    CHAMPAGNE("Champagne", 0xFFE3C288),
    EMERALD("Emerald", 0xFF6EE7B7),
    CORAL("Coral", 0xFFFCA5A5),
    AMBER("Amber", 0xFFFBBF24),
    SILVER("Silver", 0xFFE2E8F0)
}

enum class SearchEngine(
    val label: String,
    val searchTemplate: String
) {
    NIL("Nil Search", "https://duckduckgo.com/?q=%s"),
    GOOGLE("Google", "https://www.google.com/search?q=%s"),
    BRAVE("Brave", "https://search.brave.com/search?q=%s"),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    BING("Bing", "https://www.bing.com/search?q=%s"),
    STARTPAGE("Startpage", "https://www.startpage.com/do/search?query=%s")
}

data class RecentItem(
    val title: String,
    val url: String
)

data class UserSettings(
    val theme: BrowserTheme = BrowserTheme.WARM_DARK,
    val accentColor: AccentColor = AccentColor.CHAMPAGNE,
    val searchEngine: SearchEngine = SearchEngine.NIL,
    val incognitoMode: Boolean = false,
    val adBlockerEnabled: Boolean = true,
    val autoCorrectEnabled: Boolean = false,
    val recentItems: List<RecentItem> = emptyList(),
    val domainSiteModes: Map<String, SiteMode> = emptyMap(),
    val domainZooms: Map<String, Int> = emptyMap(),
    val drmAllowedDomains: Set<String> = emptySet()
) {
    fun siteModeFor(url: String): SiteMode {
        val domain = SiteMode.normalizeDomain(url)
        return domainSiteModes[domain] ?: SiteMode.defaultForDomain(domain)
    }

    fun zoomFor(url: String): Int {
        val domain = SiteMode.normalizeDomain(url)
        return domainZooms[domain] ?: 100
    }
}

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val ACCENT = stringPreferencesKey("accent")
        val SEARCH_ENGINE = stringPreferencesKey("search_engine")
        val INCOGNITO = booleanPreferencesKey("incognito")
        val ADBLOCKER = booleanPreferencesKey("adblocker")
        val AUTOCORRECT = booleanPreferencesKey("autocorrect")
        val RECENT = stringPreferencesKey("recent_items")
        val DOMAIN_MODES = stringPreferencesKey("domain_site_modes")
        val DOMAIN_ZOOMS = stringPreferencesKey("domain_zooms")
        val DRM_DOMAINS = stringPreferencesKey("drm_allowed_domains")
    }

    val settings: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val recents = (prefs[Keys.RECENT] ?: "")
            .split("\n")
            .filter { it.contains("|") }
            .map {
                val parts = it.split("|", limit = 2)
                RecentItem(parts[0], parts[1])
            }
            .take(5)
        val domainModes = (prefs[Keys.DOMAIN_MODES] ?: "")
            .split("\n")
            .filter { it.contains("=") }
            .mapNotNull { line ->
                val parts = line.split("=", limit = 2)
                runCatching { parts[0] to SiteMode.valueOf(parts[1]) }.getOrNull()
            }
            .toMap()
        val domainZooms = (prefs[Keys.DOMAIN_ZOOMS] ?: "")
            .split("\n")
            .filter { it.contains("=") }
            .mapNotNull { line ->
                val parts = line.split("=", limit = 2)
                parts[1].toIntOrNull()?.let { parts[0] to it }
            }
            .toMap()
        val drmDomains = (prefs[Keys.DRM_DOMAINS] ?: "")
            .split("\n")
            .filter { it.isNotBlank() }
            .toSet()
        UserSettings(
            theme = runCatching {
                BrowserTheme.valueOf(prefs[Keys.THEME] ?: BrowserTheme.WARM_DARK.name)
            }.getOrDefault(BrowserTheme.WARM_DARK),
            accentColor = runCatching {
                AccentColor.valueOf(prefs[Keys.ACCENT] ?: AccentColor.CHAMPAGNE.name)
            }.getOrDefault(AccentColor.CHAMPAGNE),
            searchEngine = runCatching {
                SearchEngine.valueOf(prefs[Keys.SEARCH_ENGINE] ?: SearchEngine.GOOGLE.name)
            }.getOrDefault(SearchEngine.GOOGLE),
            incognitoMode = prefs[Keys.INCOGNITO] ?: false,
            adBlockerEnabled = prefs[Keys.ADBLOCKER] ?: true,
            autoCorrectEnabled = prefs[Keys.AUTOCORRECT] ?: false,
            recentItems = recents,
            domainSiteModes = domainModes,
            domainZooms = domainZooms,
            drmAllowedDomains = drmDomains
        )
    }

    suspend fun setDomainZoom(urlOrDomain: String, zoomPercent: Int) {
        val domain = SiteMode.normalizeDomain(urlOrDomain)
        if (domain.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.DOMAIN_ZOOMS] ?: "")
                .split("\n")
                .filter { it.contains("=") }
                .associate {
                    val p = it.split("=", limit = 2)
                    p[0] to p[1]
                }
                .toMutableMap()
            current[domain] = zoomPercent.coerceIn(50, 200).toString()
            prefs[Keys.DOMAIN_ZOOMS] = current.entries.joinToString("\n") { "${it.key}=${it.value}" }
        }
    }

    suspend fun setDomainSiteMode(urlOrDomain: String, mode: SiteMode) {
        val domain = SiteMode.normalizeDomain(urlOrDomain)
        if (domain.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.DOMAIN_MODES] ?: "")
                .split("\n")
                .filter { it.contains("=") }
                .associate {
                    val p = it.split("=", limit = 2)
                    p[0] to p[1]
                }
                .toMutableMap()
            current[domain] = mode.name
            prefs[Keys.DOMAIN_MODES] = current.entries.joinToString("\n") { "${it.key}=${it.value}" }
        }
    }

    suspend fun allowDrmForDomain(urlOrDomain: String) {
        val domain = SiteMode.normalizeDomain(urlOrDomain)
        if (domain.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.DRM_DOMAINS] ?: "")
                .split("\n")
                .filter { it.isNotBlank() }
                .toMutableSet()
            current.add(domain)
            prefs[Keys.DRM_DOMAINS] = current.joinToString("\n")
        }
    }

    suspend fun addRecent(title: String, url: String) {
        context.dataStore.edit { prefs ->
            val existing = (prefs[Keys.RECENT] ?: "")
                .split("\n")
                .filter { it.contains("|") }
                .map {
                    val parts = it.split("|", limit = 2)
                    RecentItem(parts[0], parts[1])
                }
                .filterNot { it.url == url }
            val updated = (listOf(RecentItem(title.replace("|", " "), url)) + existing).take(5)
            prefs[Keys.RECENT] = updated.joinToString("\n") { "${it.title}|${it.url}" }
        }
    }

    suspend fun clearRecents() {
        context.dataStore.edit { it.remove(Keys.RECENT) }
    }

    suspend fun setTheme(theme: BrowserTheme) {
        context.dataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setAccentColor(accent: AccentColor) {
        context.dataStore.edit { it[Keys.ACCENT] = accent.name }
    }

    suspend fun setSearchEngine(engine: SearchEngine) {
        context.dataStore.edit { it[Keys.SEARCH_ENGINE] = engine.name }
    }

    suspend fun setIncognito(enabled: Boolean) {
        context.dataStore.edit { it[Keys.INCOGNITO] = enabled }
    }

    suspend fun setAdBlocker(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ADBLOCKER] = enabled }
    }

    suspend fun setAutoCorrect(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTOCORRECT] = enabled }
    }
}
