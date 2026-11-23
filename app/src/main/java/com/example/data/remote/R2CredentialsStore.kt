package com.example.data.remote

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class R2CredentialsStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun saveConfig(config: R2Config) {
        val clean = R2Config(
            accountIdOrEndpoint = config.accountIdOrEndpoint.trim(),
            bucketName = config.normalizedBucketName,
            accessKeyId = config.accessKeyId.trim(),
            secretAccessKey = config.secretAccessKey.trim(),
            publicBaseUrl = config.normalizedPublicBaseUrl
        )
        val encryptedSecret = encryptSecret(clean.secretAccessKey)
        prefs.edit()
            .putString(KEY_ACCOUNT, clean.accountIdOrEndpoint)
            .putString(KEY_BUCKET, clean.bucketName)
            .putString(KEY_ACCESS_ID, clean.accessKeyId)
            .putString(KEY_SECRET_ENC, encryptedSecret)
            .putString(KEY_PUBLIC_BASE, clean.publicBaseUrl)
            .apply()
    }

    fun loadConfig(): R2Config? {
        val account = prefs.getString(KEY_ACCOUNT, null)?.trim().orEmpty()
        val bucket = prefs.getString(KEY_BUCKET, null)?.trim().orEmpty()
        val accessKey = prefs.getString(KEY_ACCESS_ID, null)?.trim().orEmpty()
        val secretEnc = prefs.getString(KEY_SECRET_ENC, null).orEmpty()
        val publicBase = prefs.getString(KEY_PUBLIC_BASE, null)?.trim().orEmpty()
        if (account.isBlank() || bucket.isBlank() || accessKey.isBlank() || secretEnc.isBlank()) {
            return null
        }
        val decryptedSecret = decryptSecret(secretEnc) ?: return null
        return R2Config(
            accountIdOrEndpoint = account,
            bucketName = bucket,
            accessKeyId = accessKey,
            secretAccessKey = decryptedSecret,
            publicBaseUrl = publicBase
        )
    }

    fun clearConfig() {
        prefs.edit().clear().apply()
    }

    private fun getOrCreateAesKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    private fun encryptSecret(plainText: String): String {
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val dataB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
            "$ivB64:$dataB64"
        }.getOrElse { err ->
            Log.e(TAG, "Failed encrypting R2 secret via Android Keystore", err)
            ""
        }
    }

    private fun decryptSecret(payload: String): String? {
        val parts = payload.split(':')
        if (parts.size != 2) return null
        return runCatching {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.onFailure { err ->
            Log.w(TAG, "Failed decrypting R2 secret", err)
        }.getOrNull()
    }

    private companion object {
        const val TAG = "R2CredentialsStore"
        const val PREFS_NAME = "silverscreen_r2_curator_prefs"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "silverscreen_r2_aes_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_ACCOUNT = "r2_account"
        const val KEY_BUCKET = "r2_bucket"
        const val KEY_ACCESS_ID = "r2_access_id"
        const val KEY_SECRET_ENC = "r2_secret_enc"
        const val KEY_PUBLIC_BASE = "r2_public_base"
    }
}
