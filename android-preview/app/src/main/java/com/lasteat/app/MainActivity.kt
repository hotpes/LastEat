package com.lasteat.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kakao.sdk.common.KakaoSdk
import com.kakao.sdk.common.model.ClientError
import com.kakao.sdk.common.model.ClientErrorCause
import com.kakao.sdk.user.UserApiClient
import com.kakao.vectormap.KakaoMapSdk
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

class MainActivity : ComponentActivity() {
    private val ownerSession by viewModels<OwnerSessionViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val kakaoKey = BuildConfig.KAKAO_NATIVE_APP_KEY
        if (kakaoKey.isNotEmpty()) {
            KakaoSdk.init(applicationContext, kakaoKey)
            KakaoMapSdk.init(applicationContext, kakaoKey) // 카카오맵: 키가 있을 때만 실제 지도 사용
        }
        setContent {
            // 온보딩(스플래시 → 역할 선택 → 주민/사장님) 후 손님 앱·사장님 앱으로 이어집니다. AppRoot.kt 참고
            AppRoot(
                ownerSession = ownerSession,
                kakaoConfigured = kakaoKey.isNotEmpty(),
                onSignIn = { ownerSession.signIn(::requestKakaoToken) },
            )
        }
    }

    private suspend fun requestKakaoToken(): String? = suspendCancellableCoroutine { continuation ->
        UserApiClient.instance.loginWithKakao(this) { token, error ->
            if (continuation.isActive) {
                when {
                    error is ClientError && error.reason == ClientErrorCause.Cancelled ->
                        continuation.resume(null)
                    error != null -> continuation.resumeWithException(IOException("Kakao login failed", error))
                    else -> continuation.resume(token?.accessToken)
                }
            }
        }
    }
}
