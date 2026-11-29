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
    class Granted(val accessToken: String) : OwnerAccess
}

/** 사장님 등록(국세청 사업자 진위확인) 진행 상태 */
internal sealed interface OwnerRegistration {
    data object Idle : OwnerRegistration
    data object Submitting : OwnerRegistration
    data class Failed(val message: String) : OwnerRegistration
}

internal class OwnerSessionViewModel(
    private val api: OwnerAuthApi = OwnerAuthApi(),
) : ViewModel() {
    var access by mutableStateOf<OwnerAccess>(OwnerAccess.SignIn())
        private set

    private var tokens: LastEatTokens? = null

    /** 사장님이 아닌(손님) 계정으로 로그인했을 때의 토큰. 사장님 등록에 씁니다. */
    private var memberTokens: LastEatTokens? = null

    /** 역할과 상관없이 카카오 로그인이 끝났는지 (손님 화면의 로그인 상태) */
    var signedIn by mutableStateOf(false)
        private set

    var registration by mutableStateOf<OwnerRegistration>(OwnerRegistration.Idle)
        private set

    /** 손님 → 사장님 등록. 성공하면 새 토큰으로 사장님 화면 권한(Granted)을 얻습니다. */
    fun registerOwner(form: OwnerRegistrationRequest) {
        val session = memberTokens ?: tokens
        if (session == null) {
            access = OwnerAccess.SignIn("로그인이 만료됐어요. 다시 로그인해 주세요.")
            return
        }
        if (registration == OwnerRegistration.Submitting) return
        registration = OwnerRegistration.Submitting
        viewModelScope.launch {
            registration = try {
                val renewed = api.registerOwner(session.accessToken, form)
                memberTokens = null
                tokens = renewed
                signedIn = true
                access = OwnerAccess.Granted(renewed.accessToken)
                OwnerRegistration.Idle
            } catch (error: AuthRequestException) {
                OwnerRegistration.Failed(registrationMessage(error))
            } catch (_: IOException) {
                OwnerRegistration.Failed("서버에 연결하지 못했어요. 잠시 후 다시 시도해 주세요.")
            }
        }
    }

    fun clearRegistrationError() {
        if (registration is OwnerRegistration.Failed) registration = OwnerRegistration.Idle
    }

    /** 처음 화면 다시 보기 등에서 로그인 정보를 지웁니다. */
    fun signOut() {
        tokens = null
        memberTokens = null
        signedIn = false
        registration = OwnerRegistration.Idle
        access = OwnerAccess.SignIn()
    }

    private fun registrationMessage(error: AuthRequestException): String = when (error.errorCode) {
        "BUSINESS_NOT_VERIFIED" -> "국세청 정보와 일치하지 않아요. 사업자등록번호·개업일·대표자 이름을 확인해 주세요."
        "BUSINESS_NOT_ACTIVE" -> "휴업 또는 폐업 상태인 사업자예요. 계속사업자만 등록할 수 있어요."
        "DUPLICATE_BUSINESS_NUMBER" -> "이미 등록된 사업자등록번호예요."
        "BUSINESS_VERIFICATION_UNAVAILABLE" -> "국세청 확인 서비스가 잠시 불안정해요. 잠시 후 다시 시도해 주세요."
        "INVALID_INPUT" -> "입력값을 다시 확인해 주세요."
        else -> if (error.statusCode == 401) "로그인이 만료됐어요. 다시 로그인해 주세요." else "등록하지 못했어요. 잠시 후 다시 시도해 주세요."
    }
    private var retryOwnerRead = true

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
        signedIn = true
        if (role == "OWNER") {
            tokens = session
            memberTokens = null
            return OwnerAccess.Granted(session.accessToken)
        }
        // 손님 계정: 사장님 화면 권한은 없지만, 사장님 등록과 손님 화면에서 쓰도록 토큰을 남겨 둠
        tokens = null
        memberTokens = session
        return OwnerAccess.Denied
    }

    private fun signInAgain(): OwnerAccess {
        tokens = null
        memberTokens = null
        signedIn = false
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
