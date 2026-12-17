package com.lasteat.app.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// ─────────────────────────────────────────────────────────────
// 약관 전문 화면 (약관 동의 화면의 '>' 와 My 탭 하단 링크에서 열림)
// ※ 아래 문구는 팀 프로젝트용 초안입니다. 실제 출시 전에는 법률 검토를 받아 바꿔 주세요.
//   운영 주체·문의처는 [ ] 로 표시한 부분을 팀에서 채워야 합니다.
// ─────────────────────────────────────────────────────────────

data class TermsDocument(val title: String, val effective: String, val sections: List<Pair<String, String>>)

object TermsDocuments {
    private const val EFFECTIVE = "시행일 2026년 12월 12일 (초안)"
    private const val CONTACT = "[문의 이메일]"

    /** 동의 화면 라벨("[필수] 서비스 이용약관" 등)이나 문서 이름으로 찾기 */
    fun find(label: String): TermsDocument = when {
        "위치" in label -> location
        "사장님" in label -> owner
        "마케팅" in label -> marketing
        "처리방침" in label -> privacyPolicy
        "개인정보" in label -> privacyConsent
        else -> service
    }

    val service = TermsDocument("서비스 이용약관", EFFECTIVE, listOf(
        "제1조 (목적)" to "이 약관은 LastEat 팀(이하 \"운영자\")이 제공하는 LastEat 앱과 관련 서비스(이하 \"서비스\")의 이용 조건과 절차, 운영자와 회원의 권리·의무를 정합니다.",
        "제2조 (서비스 내용)" to "서비스는 주변 식당 정보, 가게가 올린 할인 공지·제휴 혜택, 마감할인 예약, 식당 저장 기능을 제공합니다. 마감할인 대금은 앱에서 결제하지 않고, 회원이 가게에서 메뉴를 받을 때 가게에 직접 냅니다.",
        "제3조 (회원 가입과 로그인)" to "회원은 카카오 계정으로 로그인해 가입합니다. 로그인하지 않아도 식당 둘러보기는 할 수 있으나, 저장·예약 등 일부 기능은 로그인이 필요합니다.",
        "제4조 (마감할인 예약)" to "① 회원은 한 번에 1~5개, 남은 수량 안에서 예약할 수 있습니다.\n② 같은 마감할인은 한 번만 예약할 수 있으며, 수량을 바꾸려면 취소 후 다시 예약합니다.\n③ 수령 마감 전까지 앱에서 예약을 취소할 수 있습니다.\n④ 수령 마감 30분이 지나도록 받아 가지 않은 예약은 노쇼로 처리됩니다.",
        "제5조 (정보의 정확성)" to "가게 정보, 메뉴, 가격, 할인 내용은 각 가게가 등록하며, 운영자는 그 정확성을 보증하지 않습니다. 실제 내용이 다르면 가게에 먼저 확인해 주세요.",
        "제6조 (회원의 의무)" to "회원은 다른 사람의 계정을 쓰거나, 허위 예약을 반복하거나, 서비스 운영을 방해해서는 안 됩니다. 이를 어기면 이용이 제한될 수 있습니다.",
        "제7조 (서비스 변경·중단)" to "운영자는 서비스 개선이나 점검을 위해 기능을 바꾸거나 일시 중단할 수 있으며, 가능한 경우 미리 앱에서 알립니다.",
        "제8조 (탈퇴)" to "회원은 언제든 탈퇴할 수 있으며, 탈퇴하면 개인정보 처리방침에 따라 정보를 삭제합니다.",
        "문의" to "서비스 이용 문의: $CONTACT",
    ))

    val privacyConsent = TermsDocument("개인정보 수집 및 이용 동의", EFFECTIVE, listOf(
        "수집 항목" to "· 카카오 로그인: 카카오 회원번호, 닉네임\n· 서비스 이용: 저장한 식당, 마감할인 예약 내역, 알림 토큰\n· 사장님 등록 시: 사업자등록번호, 대표자 이름, 개업일자, 가게 정보",
        "이용 목적" to "회원 식별과 로그인 유지, 저장·예약 기능 제공, 가게에 예약 정보(닉네임·수량) 전달, 사장님 사업자 정보 진위 확인, 알림 발송",
        "보유 기간" to "회원 탈퇴 시까지. 단, 관계 법령에서 보관을 요구하는 정보는 그 기간 동안 보관합니다.",
        "동의 거부" to "동의하지 않을 수 있으나, 이 경우 로그인이 필요한 기능(저장·예약 등)을 이용할 수 없습니다.",
    ))

    val location = TermsDocument("위치기반 서비스 이용약관", EFFECTIVE, listOf(
        "제1조 (목적)" to "이 약관은 운영자가 제공하는 위치기반 서비스의 이용 조건을 정합니다.",
        "제2조 (서비스 내용)" to "회원의 현재 위치 또는 직접 고른 동네를 기준으로 주변 식당, 거리, 할인 공지, 마감할인을 보여 줍니다.",
        "제3조 (위치정보 이용)" to "위치정보는 주변 정보를 찾는 요청을 보낼 때만 사용하며, 회원의 이동 기록을 따로 저장하지 않습니다. 위치 권한을 허용하지 않아도 동네를 직접 골라 이용할 수 있습니다.",
        "제4조 (회원의 권리)" to "회원은 휴대폰 설정에서 언제든 위치 권한을 끌 수 있고, 위치정보 이용에 관한 동의를 철회할 수 있습니다.",
        "문의" to "위치정보 관리 문의: $CONTACT",
    ))

    val owner = TermsDocument("사장님 서비스 이용약관", EFFECTIVE, listOf(
        "제1조 (목적)" to "이 약관은 가게를 등록해 할인 공지와 마감할인을 운영하는 사장님(이하 \"가게 회원\")의 서비스 이용 조건을 정합니다.",
        "제2조 (가게 등록)" to "가게 회원은 사업자등록번호, 대표자 이름, 개업일자를 입력하며, 운영자는 국세청 사업자 진위확인을 거쳐 등록을 승인합니다.",
        "제3조 (정보 등록 책임)" to "가게 회원은 가게 정보, 메뉴, 가격, 할인 공지, 마감할인 내용을 사실대로 등록하고 최신 상태로 관리해야 합니다.",
        "제4조 (마감할인 운영)" to "① 가게 회원은 등록한 마감할인의 예약을 성실히 이행해야 합니다.\n② 손님이 예약 번호를 보여 주면 메뉴를 내주고 수령 완료로 처리합니다.\n③ 대금은 손님이 가게에서 직접 내며, 운영자는 결제·환불에 관여하지 않습니다.",
        "제5조 (이용 제한)" to "허위 정보 등록, 예약 불이행 반복 등으로 손님에게 피해를 주면 가게 노출이 제한될 수 있습니다.",
        "문의" to "사장님 문의: $CONTACT",
    ))

    val marketing = TermsDocument("마케팅 정보 수신 동의 (선택)", EFFECTIVE, listOf(
        "내용" to "동네 할인, 새 마감할인, 이벤트 소식을 앱 알림으로 보내 드립니다.",
        "철회" to "동의하지 않아도 서비스 이용에는 제한이 없으며, 동의한 뒤에도 언제든 철회할 수 있습니다.",
    ))

    val privacyPolicy = TermsDocument("개인정보 처리방침", EFFECTIVE, listOf(
        "1. 처리하는 개인정보" to "카카오 회원번호, 닉네임, 저장한 식당, 마감할인 예약 내역, 알림 토큰. 사장님은 사업자등록번호, 대표자 이름, 개업일자, 가게 정보를 추가로 처리합니다.",
        "2. 처리 목적" to "회원 관리, 저장·예약 기능 제공, 가게에 예약 정보 전달, 사장님 사업자 진위 확인, 서비스 알림",
        "3. 제3자 제공" to "· 예약한 가게: 닉네임, 예약 수량·시각 (예약 처리 목적)\n· 국세청: 사업자등록번호, 대표자 이름, 개업일자 (사장님 등록 시 진위 확인 목적)\n손님의 연락처는 가게에 제공하지 않습니다.",
        "4. 보유 및 파기" to "회원 탈퇴 시 지체 없이 파기합니다. 법령상 보관 의무가 있는 정보는 해당 기간 동안 보관 후 파기합니다.",
        "5. 이용자의 권리" to "회원은 언제든 자신의 정보를 조회·수정하거나 탈퇴로 삭제를 요청할 수 있습니다.",
        "6. 안전성 확보" to "로그인 정보는 기기 안에만 보관하고, 서버와의 통신은 암호화(HTTPS)합니다.",
        "7. 개인정보 보호 책임자" to "[담당자 이름] · $CONTACT",
    ))
}

@Composable
fun TermsDocumentScreen(label: String, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val doc = TermsDocuments.find(label)
    // 동의 화면 위에 겹쳐 뜨므로 아래 화면이 눌리지 않게 터치를 막음
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
    OnboardingFrame(barLabel = "약관 보기", title = doc.title, subtitle = doc.effective, onBack = onBack) {
        doc.sections.forEach { (heading, body) ->
            Spacer(Modifier.height(18.dp))
            Text(heading, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(24.dp))
        Text(
            "이 문서는 출시 전 초안이며, 내용이 바뀌면 앱에서 알려 드려요.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
    }
}
}
