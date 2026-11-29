package com.lasteat.app

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.lasteat.app.onboarding.AppPrefs
import com.lasteat.app.onboarding.AppRole
import com.lasteat.app.onboarding.CustomerKakaoScreen
import com.lasteat.app.onboarding.CustomerStartScreen
import com.lasteat.app.onboarding.DemoOwnerHost
import com.lasteat.app.onboarding.LocationGuideScreen
import com.lasteat.app.onboarding.LocationHelper
import com.lasteat.app.onboarding.NeighborhoodSelectScreen
import com.lasteat.app.onboarding.OnbTheme
import com.lasteat.app.onboarding.OnboardingSamples
import com.lasteat.app.onboarding.OwnerBizScreen
import com.lasteat.app.onboarding.OwnerDoneScreen
import com.lasteat.app.onboarding.OwnerKakaoScreen
import com.lasteat.app.onboarding.OwnerRegistrationDraft
import com.lasteat.app.onboarding.OwnerStoreScreen
import com.lasteat.app.onboarding.RoleSelectScreen
import com.lasteat.app.onboarding.SplashScreen
import com.lasteat.app.onboarding.TermsKind
import com.lasteat.app.onboarding.TermsScreen
import com.lasteat.app.ui.customer.CustomerPreviewApp
import com.lasteat.app.ui.customer.LocalMapConfig
import com.lasteat.app.ui.customer.MapConfig
import kotlinx.coroutines.launch
import com.lasteat.app.ui.owner.OwnerScreen

/** 앱 전체 화면 */
internal enum class AppScreen {
    Splash, RoleSelect,
    CustomerStart, CustomerKakao, CustomerTerms, LocationGuide, Neighborhood,
    OwnerKakao, OwnerTerms, OwnerStore, OwnerBiz, OwnerDone,
    CustomerHome, OwnerHome,
}

/** 카카오 로그인 버튼을 누른 뒤, 로그인 결과를 어느 흐름으로 이어갈지 */
private enum class LoginPurpose { None, Customer, Owner }

/**
 * 앱 시작 흐름 (온보딩 → 손님 앱 / 사장님 앱)
 *
 *  스플래시 → 역할 선택
 *   ├ 동네 주민: 로그인 선택 ─┬ 카카오 로그인 → (첫 로그인) 약관 ┐
 *   │                      └ 둘러보기(비로그인) ──────────────┤
 *   │       위치 권한 안내 ─ 허용 → 손님 앱(CustomerPreviewApp)  ◀┘
 *   │                    └ 거부/직접 선택 → 동네 선택 → 손님 앱
 *   └ 사장님: 카카오 로그인 ─ 이미 사장님 → 사장님 앱(OwnerPreviewApp)
 *                         └ 손님 계정 → 약관 → 가게 정보 → 사업자 인증
 *                           → POST /owner/registration → 등록 완료 → 사장님 앱
 *
 * - 카카오 로그인과 토큰은 기존 OwnerSessionViewModel 을 그대로 씁니다.
 * - 카카오 앱 키가 없는 빌드는 '시연 모드'로, 서버 없이 같은 흐름을 확인할 수 있습니다.
 */
@Composable
internal fun AppRoot(
    ownerSession: OwnerSessionViewModel,
    kakaoConfigured: Boolean,
    onSignIn: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { AppPrefs(context.applicationContext) }
    val demo = !kakaoConfigured
    val customerState = rememberSaveableStateHolder()

    var neighborhood by remember { mutableStateOf(prefs.neighborhood) }
    var mapCenter by remember { mutableStateOf(prefs.mapCenter ?: OnboardingSamples.centerOf(prefs.neighborhood)) }
    var locating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var demoSignedIn by remember { mutableStateOf(prefs.demoSignedIn) }
    var demoStore by remember { mutableStateOf(prefs.demoStoreName) }
    var draft by remember { mutableStateOf(OwnerRegistrationDraft()) }
    var demoHost by remember { mutableStateOf<DemoOwnerHost?>(null) }
    var loginPurpose by remember { mutableStateOf(LoginPurpose.None) }

    val access = ownerSession.access
    val signedIn = if (demo) demoSignedIn else ownerSession.signedIn
    val ownerGranted = if (demo) demoStore != null else access is OwnerAccess.Granted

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
    BackHandler(enabled = stack.size > 1 && top != AppScreen.OwnerBiz) { pop() }

    /** 동네 바꾸기. 좌표를 모르면 동네 대표 좌표 */
    fun setNeighborhood(name: String, center: Pair<Double, Double>? = null) {
        neighborhood = name; prefs.neighborhood = name
        mapCenter = center ?: OnboardingSamples.centerOf(name); prefs.mapCenter = mapCenter
    }

    fun goCustomerHome(selected: String? = null) {
        selected?.let { setNeighborhood(it) }
        prefs.role = AppRole.Customer
        resetTo(AppScreen.CustomerHome)
    }

    fun goOwnerHome() {
        prefs.role = AppRole.Owner
        resetTo(AppScreen.OwnerHome)
    }

    /** 로그인 직후 다음 단계 */
    fun afterCustomerLogin() {
        when {
            !prefs.customerTermsAgreed -> push(AppScreen.CustomerTerms)
            AppScreen.CustomerHome in stack -> resetTo(AppScreen.CustomerHome)
            else -> push(AppScreen.LocationGuide)
        }
    }

    fun afterOwnerLogin() {
        when {
            ownerGranted -> goOwnerHome()
            !prefs.ownerTermsAgreed -> push(AppScreen.OwnerTerms)
            else -> push(AppScreen.OwnerStore)
        }
    }

    /** 사장님 흐름 시작 (역할 선택 · 마이 탭에서) */
    fun startOwner() {
        when {
            ownerGranted -> goOwnerHome()
            signedIn -> afterOwnerLogin()
            else -> push(AppScreen.OwnerKakao)
        }
    }

    fun kakaoLogin(purpose: LoginPurpose) {
        if (demo) {
            demoSignedIn = true; prefs.demoSignedIn = true
            if (purpose == LoginPurpose.Customer) afterCustomerLogin() else afterOwnerLogin()
        } else {
            loginPurpose = purpose
            onSignIn() // 카카오 SDK → POST /auth/kakao (OwnerSessionViewModel)
        }
    }

    // 실제 카카오 로그인 결과를 기다렸다가 다음 화면으로
    LaunchedEffect(access, loginPurpose) {
        if (loginPurpose == LoginPurpose.None || access == OwnerAccess.Checking) return@LaunchedEffect
        val purpose = loginPurpose
        when {
            access is OwnerAccess.Granted || (access == OwnerAccess.Denied && ownerSession.signedIn) -> {
                loginPurpose = LoginPurpose.None
                if (purpose == LoginPurpose.Customer) afterCustomerLogin() else afterOwnerLogin()
            }
            access is OwnerAccess.SignIn || access == OwnerAccess.TryAgain -> loginPurpose = LoginPurpose.None // 취소·실패: 화면에 남음
            else -> Unit
        }
    }

    // 사장님 등록 성공(새 토큰으로 Granted) → 등록 완료 화면
    LaunchedEffect(access, top) {
        if (top == AppScreen.OwnerBiz && access is OwnerAccess.Granted) {
            prefs.role = AppRole.Owner
            resetTo(AppScreen.OwnerDone)
        }
    }

    val openTerm: (String) -> Unit = { Toast.makeText(context, "$it 전문은 준비 중이에요", Toast.LENGTH_SHORT).show() }
    val loginMessage = (access as? OwnerAccess.SignIn)?.message
        ?: if (access == OwnerAccess.TryAgain) "서버에 연결하지 못했어요. 다시 시도해 주세요." else null

    when (top) {
        AppScreen.Splash -> OnbTheme {
            SplashScreen {
                resetTo(
                    when (prefs.role) {
                        AppRole.Customer -> AppScreen.CustomerHome
                        // 실제 로그인 토큰은 앱을 껐다 켜면 사라지므로 사장님은 다시 로그인
                        AppRole.Owner -> if (ownerGranted) AppScreen.OwnerHome else AppScreen.OwnerKakao
                        null -> AppScreen.RoleSelect
                    },
                )
            }
        }

        AppScreen.RoleSelect -> OnbTheme {
            RoleSelectScreen { role ->
                if (role == AppRole.Customer) push(AppScreen.CustomerStart) else startOwner()
            }
        }

        // ── 동네 주민 ─────────────────────────────
        AppScreen.CustomerStart -> OnbTheme {
            CustomerStartScreen(onKakao = { push(AppScreen.CustomerKakao) }, onGuest = { push(AppScreen.LocationGuide) }, onBack = ::pop)
        }

        AppScreen.CustomerKakao -> OnbTheme {
            CustomerKakaoScreen(
                onLogin = { kakaoLogin(LoginPurpose.Customer) },
                onGuest = { if (AppScreen.CustomerHome in stack) pop() else push(AppScreen.LocationGuide) },
                onBack = ::pop,
            )
        }

        AppScreen.CustomerTerms -> OnbTheme {
            TermsScreen(
                kind = TermsKind.Customer,
                onAgree = { marketing ->
                    prefs.customerTermsAgreed = true; prefs.marketingAgreed = marketing
                    if (AppScreen.CustomerHome in stack) resetTo(AppScreen.CustomerHome) else push(AppScreen.LocationGuide)
                },
                onBack = ::pop,
                onOpenTerm = openTerm,
            )
        }

        AppScreen.LocationGuide -> OnbTheme {
            // TODO(지도 SDK): 실제 좌표 → 동네 이름 변환은 카카오 지도 SDK 연결 후. 지금은 저장된 동네 사용.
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
                    if (fromHome) { setNeighborhood(n.name, n.lat to n.lng); pop() }
                    else { setNeighborhood(n.name, n.lat to n.lng); goCustomerHome() }
                },
                onBack = ::pop,
            )
        }

        // ── 사장님 ─────────────────────────────
        AppScreen.OwnerKakao -> OnbTheme {
            OwnerKakaoScreen(
                kakaoConfigured = kakaoConfigured,
                checking = access == OwnerAccess.Checking,
                message = loginMessage,
                onLogin = { kakaoLogin(LoginPurpose.Owner) },
                onDemo = { kakaoLogin(LoginPurpose.Owner) },
                onBack = { if (stack.size > 1) pop() else resetTo(AppScreen.RoleSelect) },
            )
        }

        AppScreen.OwnerTerms -> OnbTheme {
            TermsScreen(
                kind = TermsKind.Owner,
                onAgree = { marketing ->
                    prefs.ownerTermsAgreed = true; prefs.marketingAgreed = marketing
                    push(AppScreen.OwnerStore)
                },
                onBack = ::pop,
                onOpenTerm = openTerm,
            )
        }

        AppScreen.OwnerStore -> OnbTheme {
            OwnerStoreScreen(initial = draft, onNext = { draft = it; push(AppScreen.OwnerBiz) }, onBack = ::pop)
        }

        AppScreen.OwnerBiz -> OnbTheme {
            val registration = ownerSession.registration
            BackHandler(enabled = registration != OwnerRegistration.Submitting) { ownerSession.clearRegistrationError(); pop() }
            OwnerBizScreen(
                draft = draft,
                submitting = registration == OwnerRegistration.Submitting,
                error = (registration as? OwnerRegistration.Failed)?.message,
                onEdited = ownerSession::clearRegistrationError,
                onSubmit = { filled ->
                    draft = filled
                    if (demo) {
                        val label = OnboardingSamples.categories[filled.categoryCode] ?: ""
                        demoHost = DemoOwnerHost(filled.storeName, label, filled.fullAddress, filled.phone)
                        demoStore = filled.storeName; prefs.demoStoreName = filled.storeName
                        prefs.role = AppRole.Owner
                        resetTo(AppScreen.OwnerDone)
                    } else {
                        // 가게 주소 → 좌표 (Geocoder). 못 찾으면 동네 대표 좌표
                        scope.launch {
                            val point = LocationHelper.geocode(context, filled.address)
                                ?: OnboardingSamples.approximateLocation(filled.address, neighborhood).let { it.lat to it.lng }
                            ownerSession.registerOwner(
                                OwnerRegistrationRequest(
                                    businessNumber = filled.businessNumber,
                                    openDate = filled.openDate,
                                    representativeName = filled.representativeName,
                                    storeName = filled.storeName,
                                    category = filled.categoryCode,
                                    address = filled.fullAddress,
                                    lat = point.first,
                                    lng = point.second,
                                    phone = filled.phone.ifBlank { null },
                                ),
                            )
                        }
                    }
                },
                onBack = { ownerSession.clearRegistrationError(); pop() },
            )
        }

        AppScreen.OwnerDone -> OnbTheme {
            OwnerDoneScreen(draft = draft, demo = demo, onGoHome = { goOwnerHome() })
        }

        // ── 홈 ─────────────────────────────
        AppScreen.OwnerHome -> {
            val leave = { goCustomerHome() }
            if (demo) {
                val host = demoHost ?: DemoOwnerHost(demoStore ?: draft.storeName, "", "", "").also { demoHost = it }
                BackHandler(onBack = leave)
                OwnerDemoTheme { OwnerScreen(state = host.state, onAction = host::handle, onClose = leave) }
            } else when (access) {
                is OwnerAccess.Granted -> {
                    BackHandler(onBack = leave)
                    OwnerPreviewApp(accessToken = access.accessToken, onAccessError = ownerSession::onOwnerAccessError, onClose = leave)
                }
                else -> LaunchedEffect(Unit) { resetTo(AppScreen.OwnerKakao) } // 토큰 만료 등: 다시 로그인
            }
        }

        AppScreen.CustomerHome -> customerState.SaveableStateProvider("customer") {
          CompositionLocalProvider(LocalMapConfig provides MapConfig(kakaoConfigured, mapCenter.first, mapCenter.second)) {
            CustomerPreviewApp(
                neighborhood = neighborhood,
                signedIn = signedIn,
                onNeighborhoodClick = { push(AppScreen.Neighborhood) },
                onLogin = { push(AppScreen.CustomerKakao) },
                ownerMenuTitle = if (ownerGranted) "우리 가게 관리하기" else "우리 식당 등록하기",
                onOwnerClick = { startOwner() },
                onResetOnboarding = {
                    prefs.clear()
                    ownerSession.signOut()
                    demoSignedIn = false; demoStore = null; demoHost = null
                    draft = OwnerRegistrationDraft()
                    neighborhood = prefs.neighborhood
                    mapCenter = OnboardingSamples.centerOf(neighborhood)
                    resetTo(AppScreen.RoleSelect)
                },
            )
          }
        }
    }
}

/** 시연 모드 사장님 화면 색 (OwnerPreviewApp 과 같은 값) */
@Composable
private fun OwnerDemoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Color(0xFF246448), onPrimary = Color.White,
            primaryContainer = Color(0xFFE6F1E9), onPrimaryContainer = Color(0xFF173E2C),
            surface = Color.White, surfaceVariant = Color(0xFFF5F7F4),
            onSurface = Color(0xFF1D2923), onSurfaceVariant = Color(0xFF65716A),
            outlineVariant = Color(0xFFE1E7E2),
        ),
        content = content,
    )
}
