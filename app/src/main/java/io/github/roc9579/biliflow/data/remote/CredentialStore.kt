package io.github.roc9579.biliflow.data.remote

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 凭据本地加密存储：AES-256/GCM 密钥放在 Android Keystore，密文与随机 IV 存 SharedPreferences。
 *
 * 只保存用户主动授权后下发的 Cookie 字段与设备指纹；不收集密码、不上传、不打印明文，
 * 支持一键退出清除。参考 BiliPai 的「登录信息仅保存在本地」实践。
 */
class CredentialStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("biliflow_credentials", Context.MODE_PRIVATE)

    private val keyStore: KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun secretKey(): SecretKey {
        (keyStore.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey?.let { return it }
        val spec = KeyGenParameterSpec.Builder(
            ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply { init(spec) }
            .generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(encrypted, Base64.NO_WRAP)
    }

    private fun decrypt(stored: String?): String? {
        if (stored.isNullOrEmpty()) return null
        val parts = stored.split(":", limit = 2)
        if (parts.size != 2) return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                secretKey(),
                GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP))
            )
            String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    private fun put(key: String, value: String) {
        prefs.edit().putString(key, encrypt(value)).apply()
    }

    private fun get(key: String): String? = decrypt(prefs.getString(key, null))

    fun saveBuvid(buvid3: String, buvid4: String) {
        if (buvid3.isNotEmpty()) put("buvid3", buvid3)
        if (buvid4.isNotEmpty()) put("buvid4", buvid4)
    }

    fun saveLogin(sessdata: String, biliJct: String, dedeUserId: String) {
        if (sessdata.isNotEmpty()) put("SESSDATA", sessdata)
        if (biliJct.isNotEmpty()) put("bili_jct", biliJct)
        if (dedeUserId.isNotEmpty()) put("DedeUserID", dedeUserId)
    }

    fun hasBuvid(): Boolean = !get("buvid3").isNullOrEmpty()
    val isLoggedIn: Boolean get() = !get("SESSDATA").isNullOrEmpty()
    fun csrf(): String = get("bili_jct").orEmpty()
    fun mid(): Long = get("DedeUserID")?.toLongOrNull() ?: 0L

    /** 按浏览器正常请求方式组装 Cookie；未登录时也带 buvid 设备指纹。 */
    fun cookieHeader(): String = buildList {
        listOf("buvid3", "buvid4", "DedeUserID", "SESSDATA", "bili_jct").forEach { key ->
            get(key)?.takeIf { it.isNotEmpty() }?.let { add("$key=$it") }
        }
    }.joinToString("; ")

    /** 只含设备指纹的 Cookie，用于拼接待校验的导入凭据，不混入旧登录态。 */
    fun deviceCookieHeader(): String = buildList {
        listOf("buvid3", "buvid4").forEach { key ->
            get(key)?.takeIf { it.isNotEmpty() }?.let { add("$key=$it") }
        }
    }.joinToString("; ")

    /** 退出登录：只清除账号凭据，保留浏览器正常访问也会用的 buvid 设备指纹。 */
    fun clearLogin() {
        prefs.edit()
            .remove("SESSDATA")
            .remove("bili_jct")
            .remove("DedeUserID")
            .apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val ALIAS = "biliflow_credential_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
