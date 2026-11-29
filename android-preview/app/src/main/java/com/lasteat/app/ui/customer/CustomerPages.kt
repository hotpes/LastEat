package com.lasteat.app.ui.customer

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.lasteat.app.onboarding.LastEatIcons
import com.lasteat.app.ui.customer.CustomerColors as C

/**
 * 할인 공지 샘플 (API: GET /benefits 의 headline · condition · periodText 와 같은 모양).
 * 사장님 화면의 Notice 카드와 같은 세 줄 형식이라 서버 연동 시 그대로 바꿔 끼울 수 있습니다.
 */
internal data class PreviewNotice(
    val restaurantId: String, val headline: String, val condition: String, val periodText: String,
    val endingSoon: Boolean = false,
)

internal val PreviewNotices = listOf(
    PreviewNotice("ongi", "점심특가 10% 할인", "평일 11:30–14:00 · 2만원 이상 · 최대 5천원", "11.01–12.31"),
    PreviewNotice("sodam", "점심 세트 2,000원 할인", "세트 메뉴 주문 시 · 1인 1회", "11.15–12.07", endingSoon = true),
    PreviewNotice("green", "아메리카노 1잔 무료", "메인 메뉴 2개 이상 주문 · 테이블당 1잔", "11.20–12.20"),
    PreviewNotice("gyeol", "디저트 세트 15% 할인", "평일 15:00–17:00 · 매장 이용 시", "11.25–12.05", endingSoon = true),
)

// ─────────────────────────────────────────────────────────────
// 혜택·이벤트 탭
// ─────────────────────────────────────────────────────────────
@Composable
internal fun BenefitsPage(
    neighborhood: String,
    onNeighborhood: () -> Unit,
    open: (String) -> Unit,
    tab: String = "마감할인",
    onTab: (String) -> Unit = {},
    openDeal: (Long) -> Unit = {},
) {
    var filter by rememberSaveable { mutableStateOf("전체") }
    val items = PreviewNotices.filter {
        when (filter) {
            "할인" -> it.headline.contains("할인")
            "곧 마감" -> it.endingSoon
            else -> true
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) { Label("혜택 · 이벤트", 24, bold = true) }
        // 상단 배너
        Row(Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(150.dp).clip(RoundedCornerShape(24.dp))
            .background(C.LightGreen).padding(start = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label("이번 달, 동네의 맛을 나눠요", 11, C.Green, true)
                Spacer(Modifier.height(6.dp))
                Label("마감 할인에\n혜택 한 스푼", 22, C.DeepGreen, true)
                Spacer(Modifier.height(8.dp))
                Label("우리 동네 제휴 식당 만나기 →", 11, C.Green, true)
            }
            FigmaImage(NearbyAssets.DishPhoto, "이달의 혜택 식당", Modifier.size(130.dp).clip(RoundedCornerShape(65.dp)), crop = true)
        }
        // 마감할인 | 할인 공지 전환
        Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp).fillMaxWidth().background(C.Section, RoundedCornerShape(12.dp)).padding(4.dp)) {
            listOf("마감할인", "할인 공지").forEach { label ->
                val on = tab == label
                Box(Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(9.dp)).background(if (on) Color.White else C.Section)
                    .clickable(role = Role.Tab) { onTab(label) }, Alignment.Center) {
                    Label(label, 13, if (on) C.Green else C.Muted, on)
                }
            }
        }
        if (tab == "마감할인") {
            ClosingDealList(neighborhood, openDeal)
            Spacer(Modifier.height(24.dp))
            return@Column
        }
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label("지금, 내 주변 혜택", 18, bold = true)
                Label("${neighborhood}에서 챙길 수 있는 혜택 ${PreviewNotices.size}개", 11, C.Muted)
            }
            Row(Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onNeighborhood).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                AssetIcon(NearbyAssets.MapPin, 13.dp); Label(" $neighborhood", 12, bold = true); AssetIcon(NearbyAssets.ChevronDown, 14.dp)
            }
        }
        Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            listOf("전체", "할인", "곧 마감").forEach { FilterChipUi(it, filter == it, { filter = it }) }
        }
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (items.isEmpty()) Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Label("조건에 맞는 혜택이 없어요", 16, bold = true); Label("다른 필터를 골라 보세요", 12, C.Muted)
            }
            items.forEach { notice ->
                val r = PreviewRestaurants.firstOrNull { it.id == notice.restaurantId } ?: return@forEach
                NoticeCard(notice, r) { open(r.id) }
            }
            Row(Modifier.padding(vertical = 16.dp)) {
                Icon(LastEatIcons.Info, null, Modifier.size(14.dp), tint = C.Muted)
                Spacer(Modifier.width(4.dp))
                Label("혜택마다 이용 조건이 달라요. 결제 전 직원에게 혜택 적용을 요청해 주세요.", 11, C.Muted)
            }
        }
    }
}

@Composable
private fun NoticeCard(notice: PreviewNotice, r: PreviewRestaurant, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().border(1.dp, C.Line, RoundedCornerShape(16.dp)).padding(16.dp)) {
        Row {
            FigmaImage(r.photo, "${r.name} 음식 사진", Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)), crop = true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row { Label(r.name, 13, bold = true, modifier = Modifier.weight(1f)); Label("${r.distance}m", 11, C.Muted) }
                Label(notice.headline, 20, C.Green, true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AssetIcon(NearbyAssets.Star, 12.dp); Label(" ${r.rating}", 11, bold = true); Label(" (${r.reviews}) · ${r.category}", 11, C.Muted)
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 12.dp), color = C.Line)
        Row { Label("이용 조건", 11, C.Muted, modifier = Modifier.width(64.dp)); Label(notice.condition, 11, C.Body) }
        Spacer(Modifier.height(4.dp))
        Row { Label("유효 기간", 11, C.Muted, modifier = Modifier.width(64.dp)); Label(notice.periodText, 11, C.Green, true) }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(10.dp)).background(C.LightGreen)
            .clickable(role = Role.Button, onClick = onOpen), horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically) {
            AssetIcon(NearbyAssets.TicketPercent, 16.dp); Label("  ${r.name} 혜택 자세히 보기", 12, C.Green, true)
        }
    }
}

// ─────────────────────────────────────────────────────────────
// 저장 탭 (비로그인)
// ─────────────────────────────────────────────────────────────
@Composable
internal fun GuestSavedPage(neighborhood: String, onNeighborhood: () -> Unit, onLogin: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        BrandHeader(true, neighborhood, onNeighborhood)
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            Label("저장", 24, bold = true); Spacer(Modifier.height(3.dp)); Label("다음에 갈 맛집, 한곳에 모아두세요", 12, C.Muted)
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(64.dp).background(C.LightGreen, RoundedCornerShape(32.dp)), Alignment.Center) {
                Icon(LastEatIcons.Bookmark, null, Modifier.size(28.dp), tint = C.Green)
            }
            Spacer(Modifier.height(16.dp))
            Label("로그인하고 맛집을 모아보세요", 18, bold = true)
            Spacer(Modifier.height(4.dp))
            Label("저장한 식당과 컬렉션은 로그인 후 이용할 수 있어요.", 12, C.Muted)
            Spacer(Modifier.height(24.dp))
            KakaoStartButton("카카오로 로그인", onLogin)
        }
    }
}

@Composable
private fun KakaoStartButton(text: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFFEE500))
        .clickable(role = Role.Button, onClick = onClick), horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically) {
        Icon(LastEatIcons.Chat, null, Modifier.size(18.dp), tint = Color(0xFF191919))
        Label("  $text", 14, Color(0xFF191919), true)
    }
}

// ─────────────────────────────────────────────────────────────
// My 탭
// ─────────────────────────────────────────────────────────────
@Composable
internal fun MyPage(
    neighborhood: String,
    onNeighborhood: () -> Unit,
    signedIn: Boolean,
    nickname: String,
    savedCount: Int,
    onLogin: () -> Unit,
    onSaved: () -> Unit,
    ownerMenuTitle: String,
    onOwner: () -> Unit,
    onReset: (() -> Unit)?,
    onReservations: () -> Unit = {},
) {
    val context = LocalContext.current
    val soon: (String) -> Unit = { Toast.makeText(context, "$it 화면은 준비 중이에요", Toast.LENGTH_SHORT).show() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        BrandHeader(location = neighborhood, onLocation = onNeighborhood)
        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Label("마이", 24, bold = true); Spacer(Modifier.height(3.dp)); Label("나의 맛있는 일상을 시작해 보세요", 12, C.Muted)
        }
        Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).background(C.LightGreen, RoundedCornerShape(24.dp)), Alignment.Center) {
                Icon(LastEatIcons.Person, null, Modifier.size(24.dp), tint = C.Green)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                if (signedIn) {
                    Label(if (nickname.isBlank()) "반가워요!" else "${nickname}님, 반가워요", 16, bold = true)
                    Label("저장한 식당 ${savedCount}곳", 12, C.Muted)
                } else {
                    Label("반가워요, 맛있는 발견의 시작", 16, bold = true)
                    Label("로그인하고 나만의 맛집과 혜택을 모아보세요.", 12, C.Muted)
                }
            }
        }
        if (!signedIn) Column(Modifier.padding(horizontal = 20.dp)) {
            KakaoStartButton("카카오로 시작하기", onLogin)
            Label("카카오 계정으로 간편하게 로그인 · 회원가입해요", 11, C.Muted, modifier = Modifier.padding(vertical = 10.dp).align(Alignment.CenterHorizontally))
        }
        SectionBreak()
        Label("나의 활동", 12, C.Muted, modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp))
        MenuRow(LastEatIcons.Ticket, "내 예약 (마감할인)", if (signedIn) {
            ClosingDealRepository.reservations.count { it.status == ReservationStatus.RESERVED }.let { if (it > 0) "수령 대기 ${it}건" else "" }
        } else "로그인 후 이용", onReservations)
        MenuRow(LastEatIcons.Bookmark, "저장한 식당 · 컬렉션", if (signedIn) "${savedCount}곳" else "로그인 후 이용", onSaved)
        Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(C.LightGreen).clickable(onClick = onOwner).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(LastEatIcons.Store, null, Modifier.size(26.dp), tint = C.Green)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Label("사장님이신가요?", 11, C.Green)
                Label(ownerMenuTitle, 14, C.DeepGreen, true)
                Label("$neighborhood 이웃에게 가게의 혜택을 알려보세요", 11, C.Green)
            }
            AssetIcon(NearbyAssets.ChevronRight, 17.dp)
        }
        Spacer(Modifier.height(12.dp))
        SectionBreak()
        Label("서비스 안내", 12, C.Muted, modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp))
        MenuRow(LastEatIcons.Megaphone, "공지사항", null) { soon("공지사항") }
        MenuRow(LastEatIcons.Help, "자주 묻는 질문 · 문의하기", null) { soon("자주 묻는 질문") }
        MenuRow(LastEatIcons.Settings, "앱 설정", null) { soon("앱 설정") }
        // 시연·테스트용: 처음 화면(역할 선택)을 다시 봅니다. 출시 전 삭제하세요.
        if (onReset != null) MenuRow(LastEatIcons.Refresh, "처음 화면 다시 보기", null, onReset)
        Column(Modifier.padding(20.dp)) {
            Row { Label("이용약관", 11, C.Muted); Spacer(Modifier.width(12.dp)); Label("개인정보 처리방침", 11, bold = true) }
            Spacer(Modifier.height(4.dp)); Label("LastEat · 버전 1.0-preview", 11, C.Muted)
        }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, title: String, trailing: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = C.Ink)
        Spacer(Modifier.width(12.dp))
        Label(title, 14, modifier = Modifier.weight(1f))
        if (trailing != null) { Label(trailing, 11, C.Muted); Spacer(Modifier.width(4.dp)) }
        AssetIcon(NearbyAssets.ChevronRight, 16.dp)
    }
}
