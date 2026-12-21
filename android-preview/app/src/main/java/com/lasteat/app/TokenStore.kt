package com.lasteat.app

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
 * 로그인 토큰 저장 (앱을 다시 켜도 로그인 유지).
 * 토큰은 Android Keystore 의 AES 키로 암호화(AES/GCM)해서 앱 전용 SharedPreferences 에 둡니다.
 * 키는 기기 밖으로 꺼낼 수 없어서, 저장 파일이 복사돼도 다른 곳에서 토큰을 읽을 수 없습니다.
 * 예전 버전이 평문으로 저장한 토큰이 있으면 한 번 읽어 암호화해 다시 저장합니다.
 */
internal class TokenStore(context: Context) {
    private val prefs = context.getSharedPreferences("lasteat_session", Context.MODE_PRIVATE)

    fun load(): LastEatTokens? {
        // 예전 평문 저장분 옮기기
        val legacyAccess = prefs.getString("access", null)
        val legacyRefresh = prefs.getString("refresh", null)
        if (legacyAccess != null || legacyRefresh != null) {
            prefs.edit().remove("access").remove("refresh").apply()
            if (!legacyAccess.isNullOrBlank() && !legacyRefresh.isNullOrBlank()) {
                val tokens = LastEatTokens(legacyAccess, legacyRefresh)
                save(tokens)
                return tokens
            }
        }
        val access = prefs.getString("access_enc", null)?.let(::decrypt) ?: return null
        val refresh = prefs.getString("refresh_enc", null)?.let(::decrypt) ?: return null
        return if (access.isBlank() || refresh.isBlank()) null else LastEatTokens(access, refresh)
    }

    fun save(tokens: LastEatTokens?) {
        val editor = prefs.edit()
        val access = tokens?.accessToken?.let(::encrypt)
        val refresh = tokens?.refreshToken?.let(::encrypt)
        if (access == null || refresh == null) editor.remove("access_enc").remove("refresh_enc")
        else editor.putString("access_enc", access).putString("refresh_enc", refresh)
        editor.apply()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    /** 실패하면 null (저장하지 않음 → 다음에 다시 로그인) */
    private fun encrypt(plain: String): String? = runCatching {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val sealed = cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        Base64.encodeToString(sealed, Base64.NO_WRAP)
    }.getOrNull()

    /** 키가 바뀌었거나 값이 깨졌으면 null (다시 로그인) */
    private fun decrypt(encoded: String): String? = runCatching {
        val sealed = Base64.decode(encoded, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 0, IV_SIZE))
        String(cipher.doFinal(sealed, IV_SIZE, sealed.size - IV_SIZE), Charsets.UTF_8)
    }.getOrNull()

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "lasteat_session_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
    }
}
