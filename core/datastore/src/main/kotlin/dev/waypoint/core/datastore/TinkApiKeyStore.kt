package dev.waypoint.core.datastore

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.waypoint.core.common.coroutines.IoDispatcher
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * AES-256-GCM via Tink. The Tink keyset is itself wrapped by a non-exportable Android
 * Keystore key, so the ciphertext in DataStore is useless off-device (and excluded from
 * backups via backup rules). The provider name is bound as associated data so one key's
 * ciphertext can't be swapped in for another's.
 */
@Singleton
internal class TinkApiKeyStore @Inject constructor(
    @ApplicationContext private val context: Context,
    @SecretsStore private val dataStore: DataStore<Preferences>,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ApiKeyStore {

    private val aead: Aead by lazy {
        AeadConfig.register()
        AndroidKeysetManager.Builder()
            .withSharedPref(context, KEYSET_NAME, KEYSET_PREFS)
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri(MASTER_KEY_URI)
            .build()
            .keysetHandle
            .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
    }

    private fun prefKey(provider: String) = stringPreferencesKey("key_$provider")

    override suspend fun get(provider: String): String? = withContext(io) {
        val stored = dataStore.data.first()[prefKey(provider)] ?: return@withContext null
        runCatching {
            val plain = aead.decrypt(Base64.decode(stored, Base64.NO_WRAP), provider.toByteArray())
            String(plain, Charsets.UTF_8)
        }.getOrNull() // Keystore key lost (e.g. restored to new device): treat as no key.
    }

    override suspend fun set(provider: String, key: String) = withContext(io) {
        val trimmed = key.trim()
        require(trimmed.isNotEmpty()) { "Empty API key" }
        val cipher = aead.encrypt(trimmed.toByteArray(Charsets.UTF_8), provider.toByteArray())
        dataStore.edit { it[prefKey(provider)] = Base64.encodeToString(cipher, Base64.NO_WRAP) }
        Unit
    }

    override suspend fun clear(provider: String) = withContext(io) {
        dataStore.edit { it.remove(prefKey(provider)) }
        Unit
    }

    override fun observeHasKey(provider: String): Flow<Boolean> =
        dataStore.data.map { it[prefKey(provider)] != null }

    private companion object {
        const val KEYSET_NAME = "waypoint_api_keyset"
        const val KEYSET_PREFS = "waypoint_api_keyset_prefs"
        const val MASTER_KEY_URI = "android-keystore://waypoint_api_master_key"
    }
}
