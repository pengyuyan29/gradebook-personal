package cn.gradebook.personal.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 个人单机版偏好设置与新教育加密会话存储（使用 AndroidKeyStore AES-GCM 加密保护新教育 Token）。
 */
class PersonalPrefsStore(context: Context) {
    private val prefs = context.getSharedPreferences("gradebook_personal", Context.MODE_PRIVATE)

    var theme: String
        get() = prefs.getString("theme", "system")!!
        set(value) { prefs.edit().putString("theme", value).apply() }

    var reduceTransparency: Boolean
        get() = prefs.getBoolean("reduceTransparency", false)
        set(value) { prefs.edit().putBoolean("reduceTransparency", value).apply() }

    var reduceMotion: Boolean
        get() = prefs.getBoolean("reduceMotion", false)
        set(value) { prefs.edit().putBoolean("reduceMotion", value).apply() }

    var glassOpacity: Float
        get() = prefs.getFloat("glass_opacity", 0.25f).coerceIn(0.05f, 0.90f)
        set(value) { prefs.edit().putFloat("glass_opacity", value.coerceIn(0.05f, 0.90f)).apply() }

    var glassBlur: Float
        get() = prefs.getFloat("glass_blur", 1.0f).coerceIn(0.2f, 2.4f)
        set(value) { prefs.edit().putFloat("glass_blur", value.coerceIn(0.2f, 2.4f)).apply() }

    var equippedAchievementId: String?
        get() = prefs.getString("equipped_achievement_id", null)
        set(value) {
            prefs.edit().apply {
                if (value.isNullOrBlank()) remove("equipped_achievement_id")
                else putString("equipped_achievement_id", value)
            }.apply()
        }

    var lastSyncAtMs: Long
        get() = prefs.getLong("xjy_last_sync_ms", 0L)
        set(value) { prefs.edit().putLong("xjy_last_sync_ms", value).apply() }

    var preferAssignedScore: Boolean
        get() = prefs.getBoolean("xjy_prefer_assigned", false)
        set(value) { prefs.edit().putBoolean("xjy_prefer_assigned", value).apply() }

    var autoFetchPapers: Boolean
        get() = prefs.getBoolean("xjy_auto_fetch_papers", true)
        set(value) { prefs.edit().putBoolean("xjy_auto_fetch_papers", value).apply() }

    var preserveManualOverrides: Boolean
        get() = prefs.getBoolean("xjy_preserve_manual", true)
        set(value) { prefs.edit().putBoolean("xjy_preserve_manual", value).apply() }

    var ignoredUpdateCode: Int
        get() = prefs.getInt("ignored_update_code", 0)
        set(value) { prefs.edit().putInt("ignored_update_code", value).apply() }

    var lastSeenGuideCode: Int
        get() = prefs.getInt("last_seen_guide_code", 0)
        set(value) { prefs.edit().putInt("last_seen_guide_code", value).apply() }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("gradebook-personal-xjy", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(
                    "gradebook-personal-xjy",
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
        }.generateKey()
    }

    fun saveXinJiaoYuSession(session: XinJiaoYuSession) {
        val raw = session.toJson().toString()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val encrypted = cipher.doFinal(raw.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString("xjy_session_enc", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString("xjy_session_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .apply()
    }

    fun loadXinJiaoYuSession(): XinJiaoYuSession? {
        val saved = prefs.getString("xjy_session_enc", null) ?: return null
        val ivStr = prefs.getString("xjy_session_iv", null) ?: return null
        return runCatching {
            val iv = Base64.decode(ivStr, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            }
            val plain = String(cipher.doFinal(Base64.decode(saved, Base64.NO_WRAP)), Charsets.UTF_8)
            XinJiaoYuSession.fromJson(JSONObject(plain))
        }.getOrElse {
            clearXinJiaoYuSession()
            null
        }
    }

    fun clearXinJiaoYuSession() {
        prefs.edit()
            .remove("xjy_session_enc")
            .remove("xjy_session_iv")
            .apply()
    }

    fun platformLastSyncAt(platform: SyncPlatform): Long =
        if (platform == SyncPlatform.XINJIAOYU) lastSyncAtMs
        else prefs.getLong("sync_last_${platform.id}_ms", 0L)

    fun setPlatformLastSyncAt(platform: SyncPlatform, ms: Long) {
        if (platform == SyncPlatform.XINJIAOYU) lastSyncAtMs = ms
        else prefs.edit().putLong("sync_last_${platform.id}_ms", ms).apply()
    }

    fun saveEncryptedJson(slotKey: String, rawJson: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val encrypted = cipher.doFinal(rawJson.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString("enc_${slotKey}_data", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString("enc_${slotKey}_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .apply()
    }

    fun loadEncryptedJson(slotKey: String): JSONObject? {
        val saved = prefs.getString("enc_${slotKey}_data", null) ?: return null
        val ivStr = prefs.getString("enc_${slotKey}_iv", null) ?: return null
        return runCatching {
            val iv = Base64.decode(ivStr, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            }
            val plain = String(cipher.doFinal(Base64.decode(saved, Base64.NO_WRAP)), Charsets.UTF_8)
            JSONObject(plain)
        }.getOrElse {
            clearEncryptedJson(slotKey)
            null
        }
    }

    fun clearEncryptedJson(slotKey: String) {
        prefs.edit()
            .remove("enc_${slotKey}_data")
            .remove("enc_${slotKey}_iv")
            .apply()
    }
}
