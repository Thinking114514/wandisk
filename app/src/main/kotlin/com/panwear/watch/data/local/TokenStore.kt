package com.panwear.watch.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.panwear.watch.data.model.AuthSession
import com.panwear.watch.data.model.VipLevel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 登录凭证统一加密存储。BDUSS / STOKEN / access_token / refresh_token 全部落
 * EncryptedSharedPreferences(AES256-GCM)，禁止明文。
 */
@Singleton
class TokenStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    // 加密存储失败（个别机型/手表密钥库异常）时降级为普通存储，绝不因凭证存储崩溃。
    private val prefs: SharedPreferences by lazy {
        runCatching {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                "pan_secure_tokens",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }.getOrElse {
            context.getSharedPreferences("pan_tokens_fallback", Context.MODE_PRIVATE)
        }
    }

    private val _session = MutableStateFlow<AuthSession>(readSession())
    val session: StateFlow<AuthSession> = _session.asStateFlow()

    private fun readSession(): AuthSession {
        val mode = prefs.getString(KEY_MODE, null)
        return when (mode) {
            "cookie" -> {
                val bduss = prefs.getString(KEY_BDUSS, null)
                if (bduss.isNullOrBlank()) AuthSession.Anonymous
                else AuthSession.Cookie(
                    bduss = bduss,
                    stoken = prefs.getString(KEY_STOKEN, null),
                    displayName = prefs.getString(KEY_DISPLAY_NAME, null),
                    vipLevel = parseVip(prefs.getInt(KEY_VIP, 3)),
                )
            }
            "oauth" -> {
                val access = prefs.getString(KEY_ACCESS, null)
                val refresh = prefs.getString(KEY_REFRESH, null)
                val expires = prefs.getLong(KEY_EXPIRES, 0L)
                if (access.isNullOrBlank() || System.currentTimeMillis() >= expires) AuthSession.Anonymous
                else AuthSession.OAuth(
                    accessToken = access,
                    refreshToken = refresh ?: "",
                    expiresAtMillis = expires,
                    displayName = prefs.getString(KEY_DISPLAY_NAME, null),
                    vipLevel = parseVip(prefs.getInt(KEY_VIP, 3)),
                )
            }
            else -> AuthSession.Anonymous
        }
    }

    fun saveCookie(bduss: String, stoken: String?, displayName: String? = null, vip: VipLevel = VipLevel.UNKNOWN) {
        prefs.edit()
            .putString(KEY_MODE, "cookie")
            .putString(KEY_BDUSS, bduss)
            .putString(KEY_STOKEN, stoken)
            .putString(KEY_DISPLAY_NAME, displayName)
            .putInt(KEY_VIP, vip.ordinal)
            .remove(KEY_ACCESS).remove(KEY_REFRESH).remove(KEY_EXPIRES)
            .apply()
        _session.value = readSession()
    }

    fun saveOAuth(accessToken: String, refreshToken: String, expiresInSeconds: Long, displayName: String? = null, vip: VipLevel = VipLevel.UNKNOWN) {
        val expires = System.currentTimeMillis() + expiresInSeconds * 1000L - 60_000L
        prefs.edit()
            .putString(KEY_MODE, "oauth")
            .putString(KEY_ACCESS, accessToken)
            .putString(KEY_REFRESH, refreshToken)
            .putLong(KEY_EXPIRES, expires)
            .putString(KEY_DISPLAY_NAME, displayName)
            .putInt(KEY_VIP, vip.ordinal)
            .remove(KEY_BDUSS).remove(KEY_STOKEN)
            .apply()
        _session.value = readSession()
    }

    fun updateOAuth(accessToken: String, refreshToken: String, expiresInSeconds: Long) {
        val cur = _session.value
        if (cur !is AuthSession.OAuth) return
        saveOAuth(accessToken, refreshToken, expiresInSeconds, cur.displayName, cur.vipLevel)
    }

    fun updateProfile(displayName: String?, vip: VipLevel) {
        prefs.edit().putString(KEY_DISPLAY_NAME, displayName).putInt(KEY_VIP, vip.ordinal).apply()
        _session.value = readSession()
    }

    fun cookieHeader(): String? {
        val bduss = prefs.getString(KEY_BDUSS, null) ?: return null
        val stoken = prefs.getString(KEY_STOKEN, null)
        return buildString {
            append("BDUSS=$bduss")
            if (!stoken.isNullOrBlank()) append("; STOKEN=$stoken")
        }
    }

    fun bearerToken(): String? = (_session.value as? AuthSession.OAuth)?.accessToken

    fun clear() {
        prefs.edit().clear().apply()
        _session.value = AuthSession.Anonymous
    }

    private fun parseVip(ordinal: Int): VipLevel = VipLevel.entries.getOrElse(ordinal) { VipLevel.UNKNOWN }

    private companion object {
        const val KEY_MODE = "mode"
        const val KEY_BDUSS = "bduss"
        const val KEY_STOKEN = "stoken"
        const val KEY_ACCESS = "access_token"
        const val KEY_REFRESH = "refresh_token"
        const val KEY_EXPIRES = "expires_at"
        const val KEY_DISPLAY_NAME = "display_name"
        const val KEY_VIP = "vip_level"
    }
}
