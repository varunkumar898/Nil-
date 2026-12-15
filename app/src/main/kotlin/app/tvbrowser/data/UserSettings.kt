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
    val recentItems: List<RecentItem> = emptyList()
)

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
            recentItems = recents
        )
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
