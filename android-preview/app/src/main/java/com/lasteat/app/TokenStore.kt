package com.lasteat.app

import android.content.Context

/**
 * 로그인 토큰 저장 (앱을 다시 켜도 로그인 유지).
 * 추가 라이브러리 없이 앱 전용 SharedPreferences 에 둡니다. 다른 앱은 읽을 수 없는 공간이지만 암호화는 아니므로,
 * 출시 전에는 androidx.security(EncryptedSharedPreferences)로 바꾸는 걸 권장합니다.
 */
internal class TokenStore(context: Context) {
    private val prefs = context.getSharedPreferences("lasteat_session", Context.MODE_PRIVATE)

    fun load(): LastEatTokens? {
        val access = prefs.getString("access", null) ?: return null
        val refresh = prefs.getString("refresh", null) ?: return null
        return if (access.isBlank() || refresh.isBlank()) null else LastEatTokens(access, refresh)
    }

    fun save(tokens: LastEatTokens?) {
        val editor = prefs.edit()
        if (tokens == null) editor.remove("access").remove("refresh")
        else editor.putString("access", tokens.accessToken).putString("refresh", tokens.refreshToken)
        editor.apply()
    }
}
