package com.lasteat.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lasteat.app.ui.owner.OwnerReadException
import java.io.IOException
import kotlinx.coroutines.launch

internal sealed interface OwnerAccess {
    data class SignIn(val message: String? = null) : OwnerAccess
    data object Checking : OwnerAccess
    data object Denied : OwnerAccess
    data object TryAgain : OwnerAccess
    class Granted(val accessToken: String, val storeId: Long? = null) : OwnerAccess
}

internal class OwnerSessionViewModel(
    private val api: OwnerAuthApi = OwnerAuthApi(),
) : ViewModel() {
    var access by mutableStateOf<OwnerAccess>(OwnerAccess.SignIn())
        private set

    private var tokenState by mutableStateOf<LastEatTokens?>(null)
    // 토큰이 바뀔 때마다 기기에 저장해서, 앱을 껐다 켜도 로그인이 유지됩니다 (김보성)
    private var tokens: LastEatTokens?
        get() = tokenState
        set(value) {
            tokenState = value
            tokenStore?.save(value)
        }
    private var tokenStore: TokenStore? = null
    val hasSession: Boolean get() = tokens != null

    /** 앱 시작 때 MainActivity 가 한 번 부름: 저장해 둔 로그인 복원 */
    fun restore(store: TokenStore) {
        tokenStore = store
        if (tokenState == null) tokenState = store.load()
    }

    /** 손님 화면용 지금 토큰 */
    val accessToken: String? get() = tokens?.accessToken

    /** 손님 화면 요청이 401 일 때: 새 토큰을 받아 저장. 실패하면 로그아웃 처리 후 null */
    suspend fun refreshAccessToken(): String? {
        val current = tokens ?: return null
        return try {
            api.refresh(current.refreshToken).also { tokens = it }.accessToken
        } catch (error: AuthRequestException) {
            if (error.statusCode == 401) { tokens = null; access = OwnerAccess.SignIn("로그인이 만료됐어요. 다시 로그인해 주세요.") }
            null
        } catch (_: IOException) {
            null
        }
    }

    /** 처음 화면 다시 보기 등: 로그인 정보 지우기 */
    fun signOut() {
        tokens = null
        selectedStoreId = null
        access = OwnerAccess.SignIn()
    }
    var isRegistering by mutableStateOf(false)
        private set
    var registrationError by mutableStateOf<String?>(null)
        private set
    private var retryOwnerRead = true
    private var selectedStoreId: Long? = null

    fun register(draft: OwnerRegistrationDraft, onRegistered: () -> Unit) {
        if (isRegistering) return
        registrationError = draft.store.validationError() ?: draft.certificate.validationError()
        if (registrationError != null) return
        val current = tokens
        if (current == null) {
            access = OwnerAccess.SignIn("가게 등록을 위해 로그인해 주세요.")
            return
        }
        isRegistering = true
        registrationError = null
        viewModelScope.launch {
            try {
                val registered = try {
                    api.register(current.accessToken, draft)
                } catch (error: AuthRequestException) {
                    if (error.statusCode != 401) throw error
                    val renewed = api.refresh(current.refreshToken)
                    tokens = renewed
                    api.register(renewed.accessToken, draft)
                }
                tokens = registered.tokens
                selectedStoreId = registered.storeId
                access = OwnerAccess.Granted(registered.tokens.accessToken, registered.storeId)
                onRegistered()
            } catch (error: AuthRequestException) {
                registrationError = when (error.errorCode) {
                    "BUSINESS_NOT_VERIFIED" -> "등록증 정보가 국세청 정보와 일치하지 않아요. 입력 내용을 확인해 주세요."
                    "BUSINESS_NOT_ACTIVE" -> "휴업 또는 폐업 상태의 사업자는 등록할 수 없어요."
                    "DUPLICATE_BUSINESS_NUMBER" -> "이미 등록된 사업자등록번호예요. 내 가게 관리에서 확인해 주세요."
                    "BUSINESS_VERIFICATION_UNAVAILABLE" -> "사업자 확인 서비스에 연결하지 못했어요. 잠시 후 다시 시도해 주세요."
                    "INVALID_INPUT" -> "가게와 사업자 정보를 다시 확인해 주세요."
                    else -> "가게를 등록하지 못했어요. 잠시 후 다시 시도해 주세요."
                }
                if (error.statusCode == 401) access = signInAgain()
            } catch (_: IOException) {
                registrationError = "등록 결과를 확인하지 못했어요. 내 가게 관리에서 먼저 확인해 주세요."
            } finally {
                isRegistering = false
            }
        }
    }

    fun enterOwner() {
        if (access == OwnerAccess.Checking) return
        retryOwnerRead = true
        val current = tokens
        if (current == null) {
            access = OwnerAccess.SignIn()
            return
        }
        request(onFailure = OwnerAccess.TryAgain) {
            val role = try {
                api.role(current.accessToken)
            } catch (error: AuthRequestException) {
                if (error.statusCode != 401) throw error
                return@request refreshAndCheck(current)
            }
            checkRole(current, role)
        }
    }

    fun signIn(requestKakaoToken: suspend () -> String?) {
        retryOwnerRead = true
        selectedStoreId = null
        request(onFailure = OwnerAccess.SignIn("로그인하지 못했어요. 다시 시도해 주세요.")) {
            val kakaoToken = requestKakaoToken() ?: return@request OwnerAccess.SignIn()
            val login = api.signIn(kakaoToken)
            checkRole(login.tokens, login.role)
        }
    }

    fun onOwnerAccessError(error: OwnerReadException): Boolean {
        if (error.statusCode == 403 && error.errorCode == "FORBIDDEN") {
            tokens = null
            access = OwnerAccess.Denied
            return true
        }
        if (error.statusCode != 401) return false

        val current = tokens
        if (current == null || !retryOwnerRead) {
            access = signInAgain()
        } else {
            retryOwnerRead = false
            request(onFailure = OwnerAccess.TryAgain) { refreshAndCheck(current) }
        }
        return true
    }

    private suspend fun refreshAndCheck(current: LastEatTokens): OwnerAccess {
        return try {
            val renewed = api.refresh(current.refreshToken)
            tokens = renewed
            checkRole(renewed, api.role(renewed.accessToken))
        } catch (error: AuthRequestException) {
            if (error.statusCode != 401) throw error
            signInAgain()
        }
    }

    private fun checkRole(session: LastEatTokens, role: String): OwnerAccess {
        tokens = session
        if (role == "OWNER") {
            return OwnerAccess.Granted(session.accessToken, selectedStoreId)
        }
        return OwnerAccess.Denied
    }

    private fun signInAgain(): OwnerAccess {
        tokens = null
        selectedStoreId = null
        return OwnerAccess.SignIn("로그인이 만료됐어요. 다시 로그인해 주세요.")
    }

    private fun request(onFailure: OwnerAccess, action: suspend () -> OwnerAccess) {
        if (access == OwnerAccess.Checking) return
        access = OwnerAccess.Checking
        viewModelScope.launch {
            access = try {
                action()
            } catch (_: IOException) {
                onFailure
            }
        }
    }
}
