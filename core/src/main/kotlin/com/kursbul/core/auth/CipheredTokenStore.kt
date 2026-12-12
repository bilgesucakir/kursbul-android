package com.kursbul.core.auth

import java.util.Base64

/**
 * Encrypts and decrypts the refresh token. The app's implementation is an AES-GCM key in the Android Keystore;
 * a [blob] is whatever [encrypt] returned (the IV in front of the ciphertext). Any failure is an exception.
 */
public interface TokenCipher {
    public fun encrypt(plain: ByteArray): ByteArray

    public fun decrypt(blob: ByteArray): ByteArray
}

/** One small string on disk (a DataStore preference in the app). */
public interface BlobStorage {
    public suspend fun read(): String?

    public suspend fun write(value: String)

    public suspend fun clear()
}

/**
 * The refresh token as ciphertext in a [BlobStorage]. If the stored value cannot be decrypted (the key is gone after a
 * restore or a lock-screen change, or the value is damaged) the stored value is cleared and the person is signed out:
 * [load] answers null. A token that cannot be saved is dropped as well: the session works until the app is closed.
 * The token itself is never logged.
 */
public class CipheredTokenStore(
    private val cipher: TokenCipher,
    private val storage: BlobStorage,
) : TokenStore {
    override suspend fun load(): String? {
        val stored = storage.read() ?: return null
        val token = try {
            String(cipher.decrypt(Base64.getDecoder().decode(stored)), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
        if (token.isNullOrEmpty()) {
            storage.clear()
            return null
        }
        return token
    }

    override suspend fun save(refreshToken: String) {
        val stored = try {
            Base64.getEncoder().encodeToString(cipher.encrypt(refreshToken.toByteArray(Charsets.UTF_8)))
        } catch (e: Exception) {
            null
        }
        if (stored == null) storage.clear() else storage.write(stored)
    }

    override suspend fun clear() {
        storage.clear()
    }
}
