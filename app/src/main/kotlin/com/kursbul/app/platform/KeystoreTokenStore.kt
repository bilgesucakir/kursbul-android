package com.kursbul.app.platform

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kursbul.core.auth.BlobStorage
import com.kursbul.core.auth.CipheredTokenStore
import com.kursbul.core.auth.TokenCipher
import com.kursbul.core.auth.TokenStore
import kotlinx.coroutines.flow.first
import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val KEY_ALIAS = "kursbul.refresh"
private const val ANDROID_KEYSTORE = "AndroidKeyStore"
private const val TRANSFORMATION = "AES/GCM/NoPadding"
private const val IV_BYTES = 12
private const val TAG_BITS = 128

/**
 * `files/datastore/kursbul_secure.preferences_pb`. It sits in the `file` domain, which `data_extraction_rules.xml` and
 * `backup_rules.xml` exclude (and `allowBackup` is false), so it is never backed up or copied to a new phone.
 */
private val Context.secureDataStore: DataStore<Preferences> by preferencesDataStore(name = "kursbul_secure")

/**
 * The refresh token on this phone: encrypted with an AES-256-GCM key that lives in the Android Keystore (alias
 * `kursbul.refresh`, the key never leaves it), the IV and ciphertext in a DataStore preference. The logic (clear on a
 * failed decryption, drop a token that cannot be saved) is in `core`'s [CipheredTokenStore]; this class only wires the
 * Android pieces. Cleared on sign-out; if the key is gone (restore, lock-screen reset) the person is simply signed out.
 */
class KeystoreTokenStore(context: Context) :
    TokenStore by CipheredTokenStore(KeystoreAesCipher(KEY_ALIAS), DataStoreBlobStorage(context.applicationContext.secureDataStore))

private class DataStoreBlobStorage(private val store: DataStore<Preferences>) : BlobStorage {
    private val key = stringPreferencesKey("refresh_token_enc")

    override suspend fun read(): String? = store.data.first()[key]

    override suspend fun write(value: String) {
        store.edit { it[key] = value }
    }

    override suspend fun clear() {
        store.edit { it.remove(key) }
    }
}

/** Blob = 12-byte IV, then ciphertext and GCM tag. */
internal class KeystoreAesCipher(private val alias: String) : TokenCipher {
    private val keyStore: KeyStore get() = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private fun existingKey(): SecretKey? = keyStore.getKey(alias, null) as? SecretKey

    private fun createKey(): SecretKey {
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).run {
            init(spec)
            generateKey()
        }
    }

    override fun encrypt(plain: ByteArray): ByteArray {
        val cipher = try {
            Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, existingKey() ?: createKey()) }
        } catch (e: InvalidKeyException) {
            // A key that cannot be used any more (invalidated): make a new one, once.
            keyStore.deleteEntry(alias)
            Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, createKey()) }
        }
        return cipher.iv + cipher.doFinal(plain)
    }

    override fun decrypt(blob: ByteArray): ByteArray {
        if (blob.size <= IV_BYTES) throw GeneralSecurityException("too short")
        val key = existingKey() ?: throw GeneralSecurityException("key missing")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, blob.copyOfRange(0, IV_BYTES)))
        return cipher.doFinal(blob, IV_BYTES, blob.size - IV_BYTES)
    }
}
