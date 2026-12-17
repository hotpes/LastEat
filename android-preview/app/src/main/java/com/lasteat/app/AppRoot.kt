package com.lasteat.app

import android.widget.Toast
import com.kakao.sdk.user.UserApiClient
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.platform.LocalContext
import com.lasteat.app.onboarding.AppPrefs
import com.lasteat.app.onboarding.AppRole
import com.lasteat.app.onboarding.CustomerKakaoScreen
import com.lasteat.app.onboarding.CustomerStartScreen
import com.lasteat.app.onboarding.LocationGuideScreen
import com.lasteat.app.onboarding.LocationHelper
import com.lasteat.app.onboarding.NeighborhoodSelectScreen
import com.lasteat.app.onboarding.OnbTheme
import com.lasteat.app.onboarding.OnboardingSamples
import com.lasteat.app.onboarding.PartnerIntroScreen
import com.lasteat.app.onboarding.RoleSelectScreen
import com.lasteat.app.onboarding.SplashScreen
import com.lasteat.app.onboarding.TermsKind
import com.lasteat.app.onboarding.TermsDocumentScreen
import com.lasteat.app.onboarding.TermsScreen
import com.lasteat.app.ui.customer.CustomerPreviewApp
import kotlinx.coroutines.launch

/** 앱 전체 화면 */
internal enum class AppScreen {
    Splash, RoleSelect,
    CustomerStart, CustomerKakao, CustomerTerms, LocationGuide, Neighborhood,
    PartnerIntro, // 제휴 소개 (사장님용 랜딩)
    CustomerHome, Owner,
}

/**
 * 앱 시작 흐름
 *
 *  스플래시 → 역할 선택
 *   ├ 동네 주민: 로그인 선택 ─┬ 카카오 로그인 → (첫 로그인) 약관 ┐
 *   │                      └ 둘러보기(비로그인) ──────────────┤
 *   │       위치 권한 안내 ─ 허용 → 손님 앱(CustomerPreviewApp)  ◀┘
 *   │                    └ 거부/직접 선택 → 동네 선택 → 손님 앱
 *   └ 사장님: 제휴 소개 → OwnerEntryFlow (가게 선택 → 사업자등록증 확인 → 로그인 → 등록 → 사장님 홈)
 *
 * - 랜딩(손님용) = 역할 선택 화면, 제휴(사장님용) = 제휴 소개 화면
 *
 * - 사장님 쪽 화면·등록·세션은 owner_sprint3 의 코드를 그대로 씁니다. 여기서는 진입만 연결합니다.
 * - 카카오 로그인 세션은 OwnerSessionViewModel(hasSession)을 손님 쪽에서도 같이 씁니다.
 * - 손님 지도·주변 식당·서버 데이터는 김우중 님 CustomerPreviewApp 을 그대로 쓰고, 동네 좌표만 넘깁니다.
 * - 카카오 앱 키가 없는 빌드는 손님 로그인을 시연용으로 처리합니다.
 */
@Composable
internal fun AppRoot(
    ownerSession: OwnerSessionViewModel,
    kakaoConfigured: Boolean,
    onSignIn: () -> Unit,
    certificate: BusinessCertificateViewModel,
    storeSelection: OwnerStoreSelectionViewModel,
) {
    val context = LocalContext.current
    val prefs = remember { AppPrefs(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val customerState = rememberSaveableStateHolder()

    var neighborhood by remember { mutableStateOf(prefs.neighborhood) }
    var mapCenter by remember { mutableStateOf(prefs.mapCenter ?: OnboardingSamples.centerOf(prefs.neighborhood)) }
    var demoSignedIn by remember { mutableStateOf(prefs.demoSignedIn) }
    var waitingLogin by remember { mutableStateOf(false) }
    var locating by remember { mutableStateOf(false) }

    val access = ownerSession.access
    // 손님 화면 서버 요청(마감할인 예약·저장·내 정보)에 쓰는 로그인 토큰
    val sessionAuth = remember(ownerSession) {
        object : com.lasteat.app.ui.customer.CustomerAuth {
            override suspend fun token(): String? = ownerSession.accessToken
            override suspend fun refresh(): String? = ownerSession.refreshAccessToken()
        }
    }
    val signedIn = if (kakaoConfigured) ownerSession.hasSession else demoSignedIn

    // ── 뒤로가기 스택 ─────────────────────────────
    val stack = rememberSaveable(
        saver = listSaver<SnapshotStateList<AppScreen>, String>(
            save = { list -> list.map { it.name } },
            restore = { names -> names.map(AppScreen::valueOf).toMutableStateList() },
        ),
    ) { mutableListOf(AppScreen.Splash).toMutableStateList() }
    val top = stack.last()
    fun push(s: AppScreen) { stack.add(s) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun resetTo(s: AppScreen) { stack.clear(); stack.add(s) }
    // 사장님 흐름(OwnerEntryFlow)은 자체 뒤로가기 처리
    BackHandler(enabled = stack.size > 1 && top != AppScreen.Owner) { pop() }

    fun setNeighborhood(name: String, center: Pair<Double, Double>? = null) {
        neighborhood = name; prefs.neighborhood = name
        mapCenter = center ?: OnboardingSamples.centerOf(name); prefs.mapCenter = mapCenter
    }

    fun goCustomerHome() {
        prefs.role = AppRole.Customer
        resetTo(AppScreen.CustomerHome)
    }

    fun afterCustomerLogin() {
        when {
            !prefs.customerTermsAgreed -> push(AppScreen.CustomerTerms)
            AppScreen.CustomerHome in stack -> resetTo(AppScreen.CustomerHome)
            else -> push(AppScreen.LocationGuide)
        }
    }

    fun customerKakaoLogin() {
        if (kakaoConfigured) {
            waitingLogin = true
            onSignIn() // 카카오 SDK → POST /auth/kakao
        } else {
            demoSignedIn = true; prefs.demoSignedIn = true
            afterCustomerLogin()
        }
    }

    /**
     * 사장님 흐름 열기. 처음이면 제휴 소개부터, 이미 사장님 권한이 있으면 바로 관리(OwnerEntryFlow)로.
     * 역할 선택이나 손님 홈 위에 쌓아서, 닫으면 원래 화면으로 돌아갑니다.
     */
    fun openOwner() {
        if (access is OwnerAccess.Granted) {
            prefs.role = AppRole.Owner
            push(AppScreen.Owner)
        } else {
            push(AppScreen.PartnerIntro)
        }
    }

    // 손님 카카오 로그인 결과 기다리기 (역할과 상관없이 세션만 생기면 로그인 성공)
    LaunchedEffect(access, ownerSession.hasSession, waitingLogin) {
        if (!waitingLogin || access == OwnerAccess.Checking) return@LaunchedEffect
        waitingLogin = false
        if (ownerSession.hasSession) {
            afterCustomerLogin()
        } else {
            val message = (access as? OwnerAccess.SignIn)?.message ?: "로그인하지 못했어요. 다시 시도해 주세요."
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    // 약관 전문: 동의 화면의 '>' 와 My 탭 하단 링크에서 열림
    var marketingAgreed by remember { mutableStateOf(prefs.marketingAgreed) }
    var openedTerm by rememberSaveable { mutableStateOf<String?>(null) }
    val openTerm: (String) -> Unit = { openedTerm = it }

    // 약관 전문은 지금 화면 위에 겹쳐 띄움 (아래 동의 화면의 체크 상태가 유지되도록)
    Box(Modifier.fillMaxSize()) {
    when (top) {
        AppScreen.Splash -> OnbTheme {
            SplashScreen {
                resetTo(
                    when (prefs.role) {
                        AppRole.Customer -> AppScreen.CustomerHome
                        AppRole.Owner -> AppScreen.Owner
                        null -> AppScreen.RoleSelect
                    },
                )
            }
        }

        AppScreen.RoleSelect -> OnbTheme {
            RoleSelectScreen { role -> if (role == AppRole.Customer) push(AppScreen.CustomerStart) else openOwner() }
        }

        // ── 동네 주민 ─────────────────────────────
        AppScreen.CustomerStart -> OnbTheme {
            CustomerStartScreen(onKakao = { push(AppScreen.CustomerKakao) }, onGuest = { push(AppScreen.LocationGuide) }, onBack = ::pop)
        }

        AppScreen.CustomerKakao -> OnbTheme {
            CustomerKakaoScreen(
                onLogin = ::customerKakaoLogin,
                onGuest = { if (AppScreen.CustomerHome in stack) pop() else push(AppScreen.LocationGuide) },
                onBack = ::pop,
            )
        }

        AppScreen.CustomerTerms -> OnbTheme {
            TermsScreen(
                kind = TermsKind.Customer,
                onAgree = { marketing ->
                    prefs.customerTermsAgreed = true; prefs.marketingAgreed = marketing; marketingAgreed = marketing
                    if (AppScreen.CustomerHome in stack) resetTo(AppScreen.CustomerHome) else push(AppScreen.LocationGuide)
                },
                onBack = ::pop,
                onOpenTerm = openTerm,
            )
        }

        AppScreen.LocationGuide -> OnbTheme {
            LocationGuideScreen(
                onGranted = {
                    // 현재 위치 → 동네 이름 (Geocoder). 못 찾으면 동네 직접 선택으로
                    if (!locating) scope.launch {
                        locating = true
                        val place = LocationHelper.currentPlace(context)
                        locating = false
                        if (place != null) {
                            setNeighborhood(place.name, place.lat to place.lng)
                            goCustomerHome()
                        } else {
                            Toast.makeText(context, "현재 위치를 찾지 못했어요. 동네를 직접 골라 주세요.", Toast.LENGTH_SHORT).show()
                            push(AppScreen.Neighborhood)
                        }
                    }
                },
                onManual = { push(AppScreen.Neighborhood) },
                onBack = ::pop,
            )
        }

        AppScreen.Neighborhood -> OnbTheme {
            val fromHome = AppScreen.CustomerHome in stack
            NeighborhoodSelectScreen(
                current = neighborhood,
                fromHome = fromHome,
                onConfirm = { n ->
                    setNeighborhood(n.name, n.lat to n.lng)
                    if (fromHome) pop() else goCustomerHome()
                },
                onBack = ::pop,
            )
        }

        // ── 제휴 소개 (사장님용 랜딩) ─────────────────────────────
        AppScreen.PartnerIntro -> OnbTheme {
            PartnerIntroScreen(
                onStart = {
                    prefs.role = AppRole.Owner
                    push(AppScreen.Owner)
                },
                onBack = ::pop,
            )
        }

        // ── 사장님 (owner_sprint3) ─────────────────────────────
        AppScreen.Owner -> OwnerEntryFlow(
            selection = storeSelection,
            certificate = certificate,
            session = ownerSession,
            kakaoConfigured = kakaoConfigured,
            onSignIn = onSignIn,
            onClose = {
                // 제휴 소개를 거쳐 왔으면 소개 화면으로, 바로 열었으면 이전 화면으로, 처음 실행이면 역할 선택으로
                if (stack.size > 1) pop() else resetTo(AppScreen.RoleSelect)
                if (AppScreen.CustomerHome in stack) prefs.role = AppRole.Customer
            },
        )

        // ── 손님 홈 ─────────────────────────────
        AppScreen.CustomerHome -> customerState.SaveableStateProvider("customer") {
            run {
                CustomerPreviewApp(
                    neighborhood = neighborhood,
                    startLat = mapCenter.first,
                    startLng = mapCenter.second,
                    signedIn = signedIn,
                    onNeighborhoodClick = { push(AppScreen.Neighborhood) },
                    onLogin = { push(AppScreen.CustomerKakao) },
                    ownerMenuTitle = if (access is OwnerAccess.Granted) "우리 가게 관리하기" else "우리 식당 등록하기",
                    onOwnerClick = ::openOwner,
                    auth = if (kakaoConfigured) sessionAuth else null,
                    onOpenTerm = openTerm,
                    marketing = marketingAgreed,
                    onMarketing = { marketingAgreed = it; prefs.marketingAgreed = it },
                    onSignOut = {
                        ownerSession.signOut()
                        demoSignedIn = false
                        if (kakaoConfigured) UserApiClient.instance.logout { }
                        Toast.makeText(context, "로그아웃했어요.", Toast.LENGTH_SHORT).show()
                    },
                    onWithdrawn = {
                        ownerSession.signOut()
                        demoSignedIn = false
                        if (kakaoConfigured) UserApiClient.instance.unlink { } // 카카오 앱 연결도 끊음
                        prefs.clear()
                        setNeighborhood(prefs.neighborhood)
                        Toast.makeText(context, "탈퇴했어요. 그동안 이용해 주셔서 감사해요.", Toast.LENGTH_LONG).show()
                        resetTo(AppScreen.RoleSelect)
                    },
                    // 시연·테스트용 '처음 화면 다시 보기'는 디버그 빌드에서만 보임
                    onResetOnboarding = if (!BuildConfig.DEBUG) null else ({
                        prefs.clear()
                        ownerSession.signOut()
                        demoSignedIn = false
                        setNeighborhood(prefs.neighborhood)
                        resetTo(AppScreen.RoleSelect)
                    }),
                )
            }
        }
    }
    openedTerm?.let { label ->
        OnbTheme { TermsDocumentScreen(label) { openedTerm = null } }
    }
    }
}
