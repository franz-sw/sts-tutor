package de.franzsw.ststutor.settings.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import de.franzsw.ststutor.settings.domain.SecureCredentialStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.secureCredentialsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "secure_credentials",
)

class AndroidSecureCredentialStore(
    context: Context,
) : SecureCredentialStore {

    private val dataStore = context.applicationContext.secureCredentialsDataStore

    override suspend fun saveApiKey(providerId: String, apiKey: String) {
        val normalizedProvider = providerId.trim()
        val normalizedKey = apiKey.trim()
        if (normalizedProvider.isEmpty() || normalizedKey.isEmpty()) return

        val encrypted = withContext(Dispatchers.IO) {
            encrypt(normalizedKey)
        }
        dataStore.edit { prefs ->
            prefs[preferenceKey(normalizedProvider)] = encrypted
        }
    }

    override suspend fun getApiKey(providerId: String): String? {
        val normalizedProvider = providerId.trim()
        if (normalizedProvider.isEmpty()) return null

        val key = preferenceKey(normalizedProvider)
        val encoded = dataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .first()[key]
            ?: return null

        return withContext(Dispatchers.IO) {
            try {
                decrypt(encoded)
            } catch (_: GeneralSecurityException) {
                clearCorruptedEntry(key)
                null
            } catch (_: IllegalArgumentException) {
                clearCorruptedEntry(key)
                null
            }
        }
    }

    override suspend fun clearApiKey(providerId: String) {
        val normalizedProvider = providerId.trim()
        if (normalizedProvider.isEmpty()) return

        dataStore.edit { prefs ->
            prefs.remove(preferenceKey(normalizedProvider))
        }
    }

    override suspend fun hasApiKey(providerId: String): Boolean =
        !getApiKey(providerId).isNullOrBlank()

    override fun observeHasKey(providerId: String): Flow<Boolean> {
        val normalizedProvider = providerId.trim()
        val key = preferenceKey(normalizedProvider)
        return dataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .map { prefs -> !prefs[key].isNullOrBlank() }
    }

    private suspend fun clearCorruptedEntry(key: Preferences.Key<String>) {
        dataStore.edit { prefs ->
            prefs.remove(key)
        }
    }

    private fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        // AndroidKeyStore generates the AES/GCM IV itself when
        // randomized encryption is required (the default for keys
        // created by getOrCreateSecretKey()). Supplying a caller-provided
        // IV on encryption throws InvalidAlgorithmParameterException:
        // "Caller-provided IV not permitted", so the generated IV must be
        // read back from the initialized cipher instead.
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv?.copyOf()
            ?: throw IllegalStateException("AndroidKeyStore did not expose a GCM IV")
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ciphertextBase64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        return "$ivBase64$PAYLOAD_DELIMITER$ciphertextBase64"
    }

    private fun decrypt(encoded: String): String {
        val parts = encoded.split(PAYLOAD_DELIMITER, limit = 2)
        if (parts.size != 2) {
            throw IllegalArgumentException("Malformed encrypted payload")
        }
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        if (iv.size != GCM_IV_LENGTH_BYTES) {
            throw IllegalArgumentException("Invalid IV length")
        }
        val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        val plaintextBytes = cipher.doFinal(ciphertext)
        return plaintextBytes.toString(Charsets.UTF_8)
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existingKey = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existingKey != null) {
            return existingKey
        }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(AES_KEY_SIZE_BITS)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun preferenceKey(providerId: String): Preferences.Key<String> =
        stringPreferencesKey("api_key_$providerId")

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "ststutor_api_key_master"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val AES_KEY_SIZE_BITS = 256
        const val GCM_IV_LENGTH_BYTES = 12
        const val GCM_TAG_LENGTH_BITS = 128
        const val PAYLOAD_DELIMITER = ":"
    }
}
