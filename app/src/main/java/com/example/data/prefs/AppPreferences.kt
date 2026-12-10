package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.SavedSignature
import com.example.domain.model.SortOrder
import com.example.ui.theme.AppThemeMode
import com.example.util.AppLogger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sawlim_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

class AppPreferences(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val USER_NAME = stringPreferencesKey("user_name")
        val DEFAULT_SORT = stringPreferencesKey("default_sort")
        val GRID_MODE = booleanPreferencesKey("grid_mode")
        val BROWSE_ROOT_URI = stringPreferencesKey("browse_root_uri")
        val LAST_TOOL_OPTIONS_JSON = stringPreferencesKey("last_tool_options_json")
        val SAVED_SIGNATURES_JSON = stringPreferencesKey("saved_signatures_json")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PERMISSION_PROMPT_DISMISSED = booleanPreferencesKey("permission_prompt_dismissed")
    }

    private val safePrefsFlow: Flow<Preferences> = context.dataStore.data.catch { exception ->
        AppLogger.e("DataStore read error, emitting defaults", exception)
        emit(emptyPreferences())
    }

    val onboardingDone: Flow<Boolean> = safePrefsFlow.map { prefs ->
        prefs[Keys.ONBOARDING_DONE] ?: false
    }

    val userName: Flow<String> = safePrefsFlow.map { prefs ->
        prefs[Keys.USER_NAME]?.takeIf { it.isNotBlank() } ?: DEFAULT_USER_NAME
    }

    val defaultSort: Flow<SortOrder> = safePrefsFlow.map { prefs ->
        SortOrder.fromKey(prefs[Keys.DEFAULT_SORT] ?: SortOrder.RECENT.key)
    }

    val gridMode: Flow<Boolean> = safePrefsFlow.map { prefs ->
        prefs[Keys.GRID_MODE] ?: false
    }

    val browseRootUri: Flow<String?> = safePrefsFlow.map { prefs ->
        prefs[Keys.BROWSE_ROOT_URI]
    }

    val themeMode: Flow<AppThemeMode> = safePrefsFlow.map { prefs ->
        AppThemeMode.fromKey(prefs[Keys.THEME_MODE])
    }

    val permissionPromptDismissed: Flow<Boolean> = safePrefsFlow.map { prefs ->
        prefs[Keys.PERMISSION_PROMPT_DISMISSED] ?: false
    }

    val savedSignatures: Flow<List<SavedSignature>> = safePrefsFlow.map { prefs ->
        val raw = prefs[Keys.SAVED_SIGNATURES_JSON] ?: return@map emptyList()
        try {
            json.decodeFromString<List<SavedSignature>>(raw)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    suspend fun setOnboardingDone(done: Boolean) {
        safeEdit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun setUserName(name: String) {
        val cleaned = name.trim().ifEmpty { DEFAULT_USER_NAME }
        safeEdit { it[Keys.USER_NAME] = cleaned }
    }

    suspend fun setDefaultSort(sortOrder: SortOrder) {
        safeEdit { it[Keys.DEFAULT_SORT] = sortOrder.key }
    }

    suspend fun setGridMode(grid: Boolean) {
        safeEdit { it[Keys.GRID_MODE] = grid }
    }

    suspend fun setBrowseRootUri(uri: String?) {
        safeEdit { prefs ->
            if (uri == null) prefs.remove(Keys.BROWSE_ROOT_URI)
            else prefs[Keys.BROWSE_ROOT_URI] = uri
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        safeEdit { prefs ->
            prefs[Keys.THEME_MODE] = mode.key
        }
    }

    suspend fun setPermissionPromptDismissed(dismissed: Boolean) {
        safeEdit { prefs ->
            prefs[Keys.PERMISSION_PROMPT_DISMISSED] = dismissed
        }
    }

    suspend fun saveSignature(signature: SavedSignature) {
        safeEdit { prefs ->
            val current = prefs[Keys.SAVED_SIGNATURES_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<SavedSignature>>(raw) }.getOrDefault(emptyList())
            }.orEmpty()
            val updated = (listOf(signature) + current.filterNot { it.id == signature.id }).take(12)
            prefs[Keys.SAVED_SIGNATURES_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun deleteSignature(id: String) {
        safeEdit { prefs ->
            val current = prefs[Keys.SAVED_SIGNATURES_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<SavedSignature>>(raw) }.getOrDefault(emptyList())
            }.orEmpty()
            prefs[Keys.SAVED_SIGNATURES_JSON] = json.encodeToString(current.filterNot { it.id == id })
        }
    }

    private suspend fun safeEdit(transform: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        try {
            context.dataStore.edit(transform)
        } catch (io: IOException) {
            AppLogger.e("DataStore edit failed", io)
        }
    }

    companion object {
        const val DEFAULT_USER_NAME = "Salim"
    }
}
