package com.lasteat.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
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
    private val businessCertificate by viewModels<BusinessCertificateViewModel>()
    private val storeSelection by viewModels<OwnerStoreSelectionViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ownerSession.restore(TokenStore(applicationContext)) // 저장해 둔 로그인 복원
        val kakaoKey = BuildConfig.KAKAO_NATIVE_APP_KEY
        if (kakaoKey.isNotEmpty()) {
            KakaoSdk.init(applicationContext, kakaoKey)
            // 네이티브 지도는 ARM 기기에서만. x86 에뮬레이터는 웹 지도를 써서 여기서 초기화하지 않음
            if (NativeKakaoMap.supported) runCatching { KakaoMapSdk.init(applicationContext, kakaoKey) }
        }
        setContent {
            // 온보딩(스플래시 → 역할 선택 → 주민 / 제휴 소개 → 사장님 OwnerEntryFlow) 후 각 앱으로. AppRoot.kt 참고
            AppRoot(
                ownerSession = ownerSession,
                kakaoConfigured = kakaoKey.isNotEmpty(),
                onSignIn = { ownerSession.signIn(::requestKakaoToken) },
                certificate = businessCertificate,
                storeSelection = storeSelection,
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
