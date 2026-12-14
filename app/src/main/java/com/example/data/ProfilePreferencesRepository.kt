package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.denaDiagDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "dena_diag_prefs"
)

data class UserProfileOverrides(
  val selectedProtocol: String? = null,
  val customHeader: String? = null,
  val ecuNotes: String? = null,
  val pollingIntervalMs: Long? = null,
  val lastDeviceAddress: String? = null
)

class ProfilePreferencesRepository(private val context: Context) {

  private object Keys {
    val SELECTED_PROTOCOL = stringPreferencesKey("selected_protocol")
    val CUSTOM_HEADER = stringPreferencesKey("custom_header")
    val ECU_NOTES = stringPreferencesKey("ecu_notes")
    val POLLING_INTERVAL_MS = longPreferencesKey("polling_interval_ms")
    val LAST_DEVICE_ADDRESS = stringPreferencesKey("last_device_address")
  }

  val overridesFlow: Flow<UserProfileOverrides> = context.denaDiagDataStore.data.map { prefs ->
    UserProfileOverrides(
      selectedProtocol = prefs[Keys.SELECTED_PROTOCOL],
      customHeader = prefs[Keys.CUSTOM_HEADER],
      ecuNotes = prefs[Keys.ECU_NOTES],
      pollingIntervalMs = prefs[Keys.POLLING_INTERVAL_MS],
      lastDeviceAddress = prefs[Keys.LAST_DEVICE_ADDRESS]
    )
  }

  suspend fun saveProfileSettings(
    protocol: String,
    customHeader: String,
    ecuNotes: String
  ) {
    context.denaDiagDataStore.edit { prefs ->
      prefs[Keys.SELECTED_PROTOCOL] = protocol.trim().uppercase()
      prefs[Keys.CUSTOM_HEADER] = customHeader.trim().uppercase()
      prefs[Keys.ECU_NOTES] = ecuNotes.trim()
    }
  }

  suspend fun savePollingInterval(intervalMs: Long) {
    context.denaDiagDataStore.edit { prefs ->
      prefs[Keys.POLLING_INTERVAL_MS] = intervalMs
    }
  }

  suspend fun saveLastDeviceAddress(address: String) {
    context.denaDiagDataStore.edit { prefs ->
      prefs[Keys.LAST_DEVICE_ADDRESS] = address
    }
  }
}
