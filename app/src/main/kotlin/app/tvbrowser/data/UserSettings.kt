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

enum class SearchEngine(
    val label: String,
    val searchTemplate: String
) {
    GOOGLE("Google", "https://www.google.com/search?q=%s"),
    BRAVE("Brave", "https://search.brave.com/search?q=%s"),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    BING("Bing", "https://www.bing.com/search?q=%s"),
    STARTPAGE("Startpage", "https://www.startpage.com/do/search?query=%s")
}

data class UserSettings(
    val theme: BrowserTheme = BrowserTheme.WARM_DARK,
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    val incognitoMode: Boolean = false,
    val adBlockerEnabled: Boolean = true,
    val autoCorrectEnabled: Boolean = false
)

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val SEARCH_ENGINE = stringPreferencesKey("search_engine")
        val INCOGNITO = booleanPreferencesKey("incognito")
        val ADBLOCKER = booleanPreferencesKey("adblocker")
        val AUTOCORRECT = booleanPreferencesKey("autocorrect")
    }

    val settings: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            theme = runCatching {
                BrowserTheme.valueOf(prefs[Keys.THEME] ?: BrowserTheme.WARM_DARK.name)
            }.getOrDefault(BrowserTheme.WARM_DARK),
            searchEngine = runCatching {
                SearchEngine.valueOf(prefs[Keys.SEARCH_ENGINE] ?: SearchEngine.GOOGLE.name)
            }.getOrDefault(SearchEngine.GOOGLE),
            incognitoMode = prefs[Keys.INCOGNITO] ?: false,
            adBlockerEnabled = prefs[Keys.ADBLOCKER] ?: true,
            autoCorrectEnabled = prefs[Keys.AUTOCORRECT] ?: false
        )
    }

    suspend fun setTheme(theme: BrowserTheme) {
        context.dataStore.edit { it[Keys.THEME] = theme.name }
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
