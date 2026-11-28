package com.jonfu.plurmeet.service

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Keystore-backed EncryptedSharedPreferences for crew key material.
 * Android counterpart to iOS Keychain (`KeychainStore` / `CrewKeychain`).
 */
class SecureKeyStore(context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context.applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context.applicationContext,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    fun save(material: CrewKeyMaterial) {
        prefs.edit()
            .putString(account(material.crewId), json.encodeToString(material))
            .apply()
    }

    fun load(crewId: String): CrewKeyMaterial? {
        val raw = prefs.getString(account(crewId), null) ?: return null
        return runCatching { json.decodeFromString<CrewKeyMaterial>(raw) }.getOrNull()
    }

    fun delete(crewId: String) {
        prefs.edit().remove(account(crewId)).apply()
    }

    private fun account(crewId: String) = "crew-key-${crewId.uppercase()}"

    companion object {
        private const val PREFS_NAME = "plurmeet_crew_keys_prefs"
    }
}
