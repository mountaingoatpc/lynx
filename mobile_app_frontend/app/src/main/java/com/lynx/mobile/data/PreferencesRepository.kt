package com.lynx.mobile.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("lynx_prefs")

class PreferencesRepository(private val context: Context) {
    companion object {
        val SERVER_URL = stringPreferencesKey("server_url")
        val AUTH_TOKEN = stringPreferencesKey("auth_token")
        const val DEFAULT_SERVER = "http://10.0.2.2:8090"
    }

    val serverUrl: Flow<String> = context.dataStore.data.map {
        it[SERVER_URL] ?: DEFAULT_SERVER
    }

    val authToken: Flow<String?> = context.dataStore.data.map { it[AUTH_TOKEN] }

    suspend fun setServerUrl(url: String) {
        context.dataStore.edit { it[SERVER_URL] = url.trimEnd('/') }
    }

    suspend fun setAuthToken(token: String?) {
        context.dataStore.edit {
            if (token == null) it.remove(AUTH_TOKEN) else it[AUTH_TOKEN] = token
        }
    }
}
