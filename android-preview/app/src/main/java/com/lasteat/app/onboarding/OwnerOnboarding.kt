package com.lasteat.app.onboarding

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.LocalDate

// ─────────────────────────────────────────────────────────────
// 사장님 · 카카오 로그인 (필수)
// 실제 로그인은 기존 OwnerSessionViewModel.signIn 을 그대로 씁니다.
// ─────────────────────────────────────────────────────────────
@Composable
fun OwnerKakaoScreen(
    kakaoConfigured: Boolean,
    checking: Boolean,
    message: String?,
    onLogin: () -> Unit,
    onDemo: () -> Unit,
    onBack: () -> Unit,
) {
    OnboardingFrame(
        barLabel = "사장님 · 시작하기",
        eyebrow = "LastEat 사장님",
        title = "우리 가게의 좋은 맛을\n가까운 이웃에게",
        subtitle = "가게 등록부터 할인 공지 관리까지, 한곳에서 시작해요.",
        onBack = onBack,
        bottom = {
            if (checking) {
                Box(Modifier.fillMaxWidth().height(52.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp)) }
            } else if (kakaoConfigured) {
                KakaoButton("카카오로 사장님 시작하기", onLogin)
            } else {
                // 카카오 앱 키(KAKAO_NATIVE_APP_KEY)가 없는 빌드: 서버 없이 화면 흐름만 확인
                PrimaryButton("(시연용) 로그인 없이 계속하기", onDemo)
            }
            BottomCaption(
                message ?: if (kakaoConfigured) {
                    "로그인 후 약관 동의와 사장님 인증을 진행해요. 이미 등록한 사장님은 관리 홈으로 이동해요."
                } else {
                    "카카오 로그인 키가 설정되지 않은 빌드예요. 시연용으로 서버 없이 진행해요."
                },
            )
        },
    ) {
        StoreIllustration()
        Spacer(Modifier.height(Spacing.xl))
        InfoNote(
            icon = LastEatIcons.Shield,
            title = "사장님은 로그인이 꼭 필요해요",
            text = "가게 소유 확인과 안전한 관리를 위해 카카오 계정으로 로그인해 주세요. 공식 카카오 로그인 화면으로 연결돼요.",
        )
    }
}

// ─────────────────────────────────────────────────────────────
// 사장님 · 가게 정보 (1/2)
// 등록 API 가 가게를 새로 만들어 연결하므로, 이 화면에서 가게 정보를 받습니다.
// ─────────────────────────────────────────────────────────────
@Composable
fun OwnerStoreScreen(initial: OwnerRegistrationDraft, onNext: (OwnerRegistrationDraft) -> Unit, onBack: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial.storeName) }
    var category by rememberSaveable { mutableStateOf(initial.categoryCode) }
    var address by rememberSaveable { mutableStateOf(initial.address) }
    var detail by rememberSaveable { mutableStateOf(initial.detailAddress) }
    var phone by rememberSaveable { mutableStateOf(initial.phone) }
    val phoneError = phone.isNotBlank() && !phone.all { it.isDigit() || it == '-' }
    val valid = name.trim().length in 1..30 && category.isNotBlank() && address.isNotBlank() && !phoneError

    OnboardingFrame(
        barLabel = "가게 등록 · 1 / 2",
        title = "우리 가게를\n알려주세요",
        subtitle = "손님에게 보여줄 가게 정보예요. * 표시는 필수 항목이에요.",
        onBack = onBack,
        bottom = {
            PrimaryButton(
                "다음: 사업자 인증",
                onClick = {
                    onNext(initial.copy(storeName = name.trim(), categoryCode = category, address = address.trim(), detailAddress = detail.trim(), phone = phone.trim()))
                },
                enabled = valid,
            )
            BottomCaption("사진·소개·영업시간은 등록 후 사장님 홈에서 채울 수 있어요.")
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            LabeledField("가게 이름", help = "상호와 달라도 괜찮아요. (최대 30자)") {
                InputField(name, { name = it.take(30) }, "예) 연남 다정식탁")
            }
            LabeledField("업종") {
                SelectField(
                    value = OnboardingSamples.categories[category] ?: "",
                    options = OnboardingSamples.categories.values.toList(),
                    onSelect = { label -> category = OnboardingSamples.categories.entries.first { it.value == label }.key },
                    placeholder = "업종을 선택해 주세요",
                )
            }
            // TODO(주소 검색): 지도 SDK 가 정해지면 주소 검색 + 좌표(lat/lng) 자동 입력으로 교체
            LabeledField("가게 주소") { InputField(address, { address = it }, "도로명 주소", trailingIcon = LastEatIcons.Search) }
            LabeledField("상세 주소", required = false) { InputField(detail, { detail = it }, "예) 1층") }
            LabeledField("가게 전화번호", required = false, help = if (phoneError) "숫자와 - 만 입력해 주세요." else null, isError = phoneError) {
                InputField(phone, { phone = it }, "예) 02-332-1024", keyboard = KeyboardType.Phone, isError = phoneError)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// 사장님 · 사업자 인증 (2/2) — 국세청 사업자 진위확인
// ─────────────────────────────────────────────────────────────
internal fun formatBizNumber(input: String): String {
    val d = input.filter(Char::isDigit).take(10)
    return when {
        d.length <= 3 -> d
        d.length <= 5 -> "${d.take(3)}-${d.drop(3)}"
        else -> "${d.take(3)}-${d.substring(3, 5)}-${d.drop(5)}"
    }
}

@Composable
fun OwnerBizScreen(
    draft: OwnerRegistrationDraft,
    submitting: Boolean,
    error: String?,
    onSubmit: (OwnerRegistrationDraft) -> Unit,
    onEdited: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var number by rememberSaveable { mutableStateOf(formatBizNumber(draft.businessNumber)) }
    var openDate by rememberSaveable { mutableStateOf(draft.openDate) }
    var representative by rememberSaveable { mutableStateOf(draft.representativeName) }
    var agreed by rememberSaveable { mutableStateOf(false) }

    val digits = number.filter(Char::isDigit)
    val numberError = number.isNotEmpty() && digits.length != 10
    val valid = digits.length == 10 && openDate.isNotBlank() && representative.isNotBlank() && agreed && !submitting

    OnboardingFrame(
        barLabel = "가게 등록 · 2 / 2",
        title = "진짜 사장님인지\n확인할게요",
        subtitle = "사업자등록증의 정보 3가지를 국세청 정보와 바로 대조해요.",
        onBack = if (submitting) null else onBack,
        bottom = {
            if (submitting) {
                Box(Modifier.fillMaxWidth().height(52.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp)) }
                BottomCaption("국세청에서 확인하고 있어요…")
            } else {
                PrimaryButton(
                    "사장님 인증하고 가게 등록",
                    onClick = { onSubmit(draft.copy(businessNumber = digits, openDate = openDate, representativeName = representative.trim())) },
                    enabled = valid,
                )
                BottomCaption("인증이 끝나면 바로 사장님 홈으로 이동해요.")
            }
        },
    ) {
        Row(
            Modifier.fillMaxWidth().background(OnbColors.Tint, MaterialTheme.shapes.small).padding(Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(LastEatIcons.Store, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(Spacing.sm))
            Text(draft.storeName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            TagChip(OnboardingSamples.categories[draft.categoryCode] ?: "")
        }
        Spacer(Modifier.height(Spacing.xl))
        if (error != null) {
            InfoNote(LastEatIcons.Info, error, title = "인증하지 못했어요")
            Spacer(Modifier.height(Spacing.lg))
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            LabeledField(
                "사업자등록번호",
                help = if (numberError) "사업자등록번호 10자리를 확인해 주세요." else "사업자등록증에 적힌 10자리 번호예요.",
                isError = numberError,
            ) {
                InputField(number, { number = formatBizNumber(it); onEdited() }, "123-45-67890", keyboard = KeyboardType.Number, isError = numberError)
            }
            LabeledField("개업연월일", help = "사업자등록증의 개업연월일을 날짜까지 정확히 골라 주세요.") {
                Box {
                    InputField(openDate.replace('-', '.'), {}, "날짜 선택", trailingIcon = LastEatIcons.Calendar)
                    Surface(
                        onClick = {
                            val d = runCatching { LocalDate.parse(openDate) }.getOrElse { LocalDate.now().minusYears(1) }
                            DatePickerDialog(context, { _, y, m, day -> openDate = LocalDate.of(y, m + 1, day).toString(); onEdited() }, d.year, d.monthValue - 1, d.dayOfMonth)
                                .apply { datePicker.maxDate = System.currentTimeMillis() }
                                .show()
                        },
                        color = Color.Transparent,
                        modifier = Modifier.matchParentSize(),
                    ) {}
                }
            }
            LabeledField("대표자 이름") { InputField(representative, { representative = it; onEdited() }, "사업자등록증의 대표자 성명") }
        }
        Spacer(Modifier.height(Spacing.lg))
        InfoNote(LastEatIcons.Lock, "입력한 정보는 국세청 사업자 진위확인에만 쓰고, 손님에게 공개되지 않아요.")
        Spacer(Modifier.height(Spacing.md))
        CheckRow(agreed, "[필수] 사업자 인증 정보 수집·이용 동의", onToggle = { agreed = !agreed })
    }
}

// ─────────────────────────────────────────────────────────────
// 사장님 · 등록 완료
// ─────────────────────────────────────────────────────────────
@Composable
fun OwnerDoneScreen(draft: OwnerRegistrationDraft, demo: Boolean, onGoHome: () -> Unit) {
    OnboardingFrame(
        barLabel = "사장님 · 등록 완료",
        title = "사장님 인증이\n완료됐어요!",
        subtitle = "${draft.storeName}이(가) LastEat에 등록됐어요. 이제 가게를 꾸며 볼까요?",
        bottom = {
            PrimaryButton("사장님 홈으로 가기", onGoHome)
            BottomCaption(if (demo) "시연 모드라 실제 서버에는 등록되지 않았어요." else "영업시간을 등록하기 전까지 손님에게는 '영업 종료'로 보여요.")
        },
    ) {
        IconTile(LastEatIcons.Check, size = 56)
        Spacer(Modifier.height(Spacing.xl))
        WhiteCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("등록한 가게", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TagChip(if (demo) "시연" else "인증 완료")
            }
            HorizontalDivider(Modifier.padding(vertical = Spacing.md), color = OnbColors.Line)
            SummaryLine("가게 이름", draft.storeName)
            SummaryLine("업종", OnboardingSamples.categories[draft.categoryCode] ?: "")
            SummaryLine("주소", draft.fullAddress)
            SummaryLine("사업자번호", formatBizNumber(draft.businessNumber))
        }
        Spacer(Modifier.height(Spacing.lg))
        InfoNote(
            icon = LastEatIcons.Clipboard,
            title = "다음에 할 일",
            text = "① 영업시간 등록  ② 대표 사진·소개 채우기  ③ 메뉴 추가  ④ 첫 할인 공지 올리기",
        )
    }
}
