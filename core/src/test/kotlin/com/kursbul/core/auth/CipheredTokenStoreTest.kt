package com.kursbul.core.auth

import com.kursbul.core.testing.assertEquals
import com.kursbul.core.testing.assertFalse
import com.kursbul.core.testing.assertNull
import com.kursbul.core.testing.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.security.GeneralSecurityException

class CipheredTokenStoreTest {
    /** Not real encryption: flips every byte, so a value is never stored as it is. */
    private class FlipCipher : TokenCipher {
        var failDecrypt = false
        var failEncrypt = false

        override fun encrypt(plain: ByteArray): ByteArray {
            if (failEncrypt) throw GeneralSecurityException("key problem")
            return ByteArray(plain.size) { (plain[it].toInt() xor 0x5A).toByte() }
        }

        override fun decrypt(blob: ByteArray): ByteArray {
            if (failDecrypt) throw GeneralSecurityException("key gone")
            return ByteArray(blob.size) { (blob[it].toInt() xor 0x5A).toByte() }
        }
    }

    private class MemoryStorage(var value: String? = null) : BlobStorage {
        override suspend fun read(): String? = value

        override suspend fun write(value: String) {
            this.value = value
        }

        override suspend fun clear() {
            value = null
        }
    }

    @Test
    fun savedTokenComesBackAndIsNotStoredAsPlainText() = runTest {
        val storage = MemoryStorage()
        val store = CipheredTokenStore(FlipCipher(), storage)
        store.save("refresh-token-value")
        assertFalse(storage.value!!.contains("refresh-token-value"))
        assertEquals("refresh-token-value", store.load())
    }

    @Test
    fun nothingStoredMeansSignedOut() = runTest {
        assertNull(CipheredTokenStore(FlipCipher(), MemoryStorage()).load())
    }

    @Test
    fun clearForgetsTheToken() = runTest {
        val storage = MemoryStorage()
        val store = CipheredTokenStore(FlipCipher(), storage)
        store.save("abc")
        store.clear()
        assertNull(storage.value)
        assertNull(store.load())
    }

    @Test
    fun aValueThatCannotBeDecryptedIsClearedAndTreatedAsSignedOut() = runTest {
        val cipher = FlipCipher()
        val storage = MemoryStorage()
        val store = CipheredTokenStore(cipher, storage)
        store.save("abc")
        cipher.failDecrypt = true
        assertNull(store.load())
        assertNull(storage.value, "the damaged value is removed")
    }

    @Test
    fun aValueThatIsNotBase64IsClearedToo() = runTest {
        val storage = MemoryStorage("%%% not base64 %%%")
        assertNull(CipheredTokenStore(FlipCipher(), storage).load())
        assertNull(storage.value)
    }

    @Test
    fun anEncryptionFailureDropsTheTokenInsteadOfCrashingTheSignIn() = runTest {
        val cipher = FlipCipher()
        val storage = MemoryStorage("old")
        val store = CipheredTokenStore(cipher, storage)
        cipher.failEncrypt = true
        store.save("abc")
        assertTrue(storage.value == null)
    }
}
