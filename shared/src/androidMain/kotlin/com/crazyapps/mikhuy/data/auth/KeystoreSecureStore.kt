package com.crazyapps.mikhuy.data.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Text encrypted with AES-GCM in its own SharedPreferences file. The key lives in the Android Keystore
 * and cannot leave the device. Written by hand because EncryptedSharedPreferences is deprecated.
 * The file is excluded from backups (androidApp/src/main/res/xml).
 */
class KeystoreSecureStore(context: Context) : SecureStore {
    private val preferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override fun read(): String? {
        val parts = preferences.getString(SESSION, null)?.split(':') ?: return null
        val (iv, encrypted) = parts.map { Base64.decode(it, Base64.NO_WRAP) }
        val key = keyStore().getKey(KEY_ALIAS, null) as SecretKey? ?: return null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(encrypted).decodeToString()
    }

    /** commit, not apply: a refresh token works once, so losing the new one would sign the player out. */
    override fun write(value: String?) {
        // The old value goes first: it must not survive when encrypting the new one fails.
        preferences.edit(commit = true) { remove(SESSION) }
        if (value == null) return
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, keyStore().getKey(KEY_ALIAS, null) as SecretKey? ?: newKey())
        val parts = listOf(cipher.iv, cipher.doFinal(value.encodeToByteArray()))
        preferences.edit(commit = true) {
            putString(SESSION, parts.joinToString(":") { Base64.encodeToString(it, Base64.NO_WRAP) })
        }
    }

    private fun keyStore() = KeyStore.getInstance(PROVIDER).apply { load(null) }

    private fun newKey(): SecretKey {
        val purposes = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        val spec = KeyGenParameterSpec.Builder(KEY_ALIAS, purposes)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply { init(spec) }.generateKey()
    }

    private companion object {
        /** Also named in the backup rules of androidApp. */
        const val FILE = "mikhuy_session"
        const val SESSION = "session"
        const val KEY_ALIAS = "mikhuy.session"
        const val PROVIDER = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
    }
}
