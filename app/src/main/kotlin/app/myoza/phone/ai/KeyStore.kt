package app.myoza.phone.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import app.myoza.data.repo.KvStore
import app.myoza.data.settings.AiProvider
import app.myoza.phone.BuildConfig
import java.security.KeyStore as JKeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * API keys encrypted with a non-exportable AES-GCM key in the Android Keystore. Ciphertext lives in
 * the kv table under "secret.*", which is excluded from backups and exports. Keys are never logged.
 *
 * Debug builds may fall back to a developer key injected from ~/.myoza/secrets.properties.
 */
class KeyStore(@Suppress("unused") private val context: Context, private val kv: KvStore) {
    private val alias = "myoza_api_keys"

    private fun secretKey(): SecretKey {
        val ks = JKeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(alias, null) as? JKeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        return gen.generateKey()
    }

    suspend fun set(provider: AiProvider, key: String?) {
        if (key.isNullOrBlank()) { kv.putString("secret.${provider.name}", ""); return }
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, secretKey()) }
        val enc = c.doFinal(key.trim().toByteArray())
        kv.putString("secret.${provider.name}", Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(enc, Base64.NO_WRAP))
    }

    suspend fun get(provider: AiProvider): String? {
        val stored = kv.getString("secret.${provider.name}")
        if (!stored.isNullOrBlank()) runCatching {
            val (iv, data) = stored.split(":").let { Base64.decode(it[0], Base64.NO_WRAP) to Base64.decode(it[1], Base64.NO_WRAP) }
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv)) }
            return String(c.doFinal(data))
        }
        if (provider == AiProvider.OPENAI && BuildConfig.DEBUG && BuildConfig.DEV_OPENAI_KEY.isNotBlank()) return BuildConfig.DEV_OPENAI_KEY
        return null
    }

    suspend fun has(provider: AiProvider) = !get(provider).isNullOrBlank()
    suspend fun isDevKey(provider: AiProvider) = provider == AiProvider.OPENAI && kv.getString("secret.OPENAI").isNullOrBlank() && BuildConfig.DEBUG && BuildConfig.DEV_OPENAI_KEY.isNotBlank()

    /** Masked representation for UI, e.g. "sk-…9U0MA". */
    suspend fun masked(provider: AiProvider): String? = get(provider)?.let { if (it.length > 10) it.take(3) + "…" + it.takeLast(5) else "•••" }
}
