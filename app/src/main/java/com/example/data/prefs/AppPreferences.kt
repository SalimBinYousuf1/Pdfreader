package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.SortOrder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "sawlim_prefs")

class AppPreferences(private val context: Context) {

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val USER_NAME = stringPreferencesKey("user_name")
        val DEFAULT_SORT = stringPreferencesKey("default_sort")
        val GRID_MODE = booleanPreferencesKey("grid_mode")
        val BROWSE_ROOT_URI = stringPreferencesKey("browse_root_uri")
        val LAST_TOOL_OPTIONS_JSON = stringPreferencesKey("last_tool_options_json")
    }

    val onboardingDone: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.ONBOARDING_DONE] ?: false
    }

    val userName: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.USER_NAME]?.takeIf { it.isNotBlank() } ?: DEFAULT_USER_NAME
    }

    val defaultSort: Flow<SortOrder> = context.dataStore.data.map { prefs ->
        SortOrder.fromKey(prefs[Keys.DEFAULT_SORT] ?: SortOrder.RECENT.key)
    }

    val gridMode: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.GRID_MODE] ?: false
    }

    val browseRootUri: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[Keys.BROWSE_ROOT_URI]
    }

    suspend fun setOnboardingDone(done: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun setUserName(name: String) {
        val cleaned = name.trim().ifEmpty { DEFAULT_USER_NAME }
        context.dataStore.edit { it[Keys.USER_NAME] = cleaned }
    }

    suspend fun setDefaultSort(sortOrder: SortOrder) {
        context.dataStore.edit { it[Keys.DEFAULT_SORT] = sortOrder.key }
    }

    suspend fun setGridMode(grid: Boolean) {
        context.dataStore.edit { it[Keys.GRID_MODE] = grid }
    }

    suspend fun setBrowseRootUri(uri: String?) {
        context.dataStore.edit { prefs ->
            if (uri == null) prefs.remove(Keys.BROWSE_ROOT_URI)
            else prefs[Keys.BROWSE_ROOT_URI] = uri
        }
    }

    companion object {
        const val DEFAULT_USER_NAME = "Salim"
    }
}
