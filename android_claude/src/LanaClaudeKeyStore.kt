package ai.dreibus.lanalive

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Claude API key, encrypted with an Android Keystore AES key. Never logged; excluded from backups. */
internal class LanaClaudeKeyStore(context: Context, private val provider: String = "claude") {
    private val file = File(context.noBackupFilesDir, "lana-$provider-key.enc")
    private val alias = "lana_${provider}_key"

    fun hasKey(): Boolean = file.isFile

    fun save(key: String) {
        val clean = key.trim()
        require(clean.length in 20..300 && clean.none { it.isWhitespace() }) { "key" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, secret()) }
        val packed = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(cipher.doFinal(clean.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(packed)
        if (!tmp.renameTo(file)) { tmp.delete(); throw IllegalStateException("Не удалось сохранить ключ.") }
    }

    /** Returns the key or null when absent or unreadable. */
    fun load(): String? = runCatching {
        val (iv, data) = file.readText().split(":").let { it[0] to it[1] }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        String(cipher.doFinal(Base64.decode(data, Base64.NO_WRAP)), Charsets.UTF_8)
    }.getOrNull()

    fun delete() { file.delete() }

    private fun secret(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build())
        return gen.generateKey()
    }

}
