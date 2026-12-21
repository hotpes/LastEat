package com.lasteat.app.ui.customer

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lasteat.app.BuildConfig
import com.lasteat.app.ui.customer.CustomerColors as C

// ─────────────────────────────────────────────────────────────
// My 탭 > 공지사항 · 자주 묻는 질문 · 앱 설정
// API 명세상 공지·FAQ는 서버 API 없이 운영(외부 링크 예정)이라, 우선 앱 안 문서로 둡니다.
// 문구는 InfoContent 만 고치면 됩니다. [ ] 표시는 팀이 채울 부분.
// ─────────────────────────────────────────────────────────────

internal object InfoContent {
    const val CONTACT = "[문의 이메일]"

    data class Notice(val date: String, val title: String, val body: String)

    val notices = listOf(
        Notice(
            "2026.12.17", "마감할인 예약이 열렸어요",
            "동네 가게가 마감 시간에 남은 메뉴를 할인가로 올리면, 앱에서 예약하고 가게에서 결제·수령할 수 있어요. " +
                "혜택·이벤트 > 마감할인에서 확인해 보세요.",
        ),
        Notice(
            "2026.12.12", "LastEat 시범 운영을 시작해요",
            "숭실대·상도동 주변 가게와 함께 시범 운영 중이에요. 불편한 점은 자주 묻는 질문 아래 문의처로 알려 주세요.",
        ),
    )

    val faqs = listOf(
        "마감할인은 어떻게 결제하나요?" to "앱에서는 예약만 하고, 결제는 가게에서 메뉴를 받을 때 직접 해요.",
        "예약을 취소할 수 있나요?" to "수령 마감 전까지 My > 내 예약에서 취소할 수 있어요. 취소하면 수량이 다시 가게 재고로 돌아가요.",
        "수령 마감까지 못 가면 어떻게 되나요?" to "수령 마감 30분이 지나도록 받지 않은 예약은 노쇼로 처리돼요. 못 갈 것 같으면 미리 취소해 주세요.",
        "한 번에 몇 개까지 예약할 수 있나요?" to "마감할인 하나당 1~5개, 남은 수량 안에서 예약할 수 있어요. 같은 마감할인은 한 번만 예약돼요.",
        "저장한 식당은 어디서 보나요?" to "아래 저장 탭에서 목록별로 볼 수 있어요. 로그인하면 다른 기기에서 저장한 가게도 함께 보여요.",
        "위치 권한을 꼭 허용해야 하나요?" to "아니요. 동네를 직접 골라도 주변 식당과 혜택을 볼 수 있어요. 상단의 동네 이름을 눌러 바꿀 수 있어요.",
        "우리 가게를 등록하고 싶어요" to "My > 우리 식당 등록하기에서 가게를 고르고 사업자 정보를 확인하면 사장님 화면을 쓸 수 있어요.",
    )
}

@Composable
internal fun NoticeScreen(onBack: () -> Unit) {
    var opened by rememberSaveable { mutableStateOf<Int?>(0) }
    Column(Modifier.fillMaxSize()) {
        TopBar("공지사항", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            InfoContent.notices.forEachIndexed { index, notice ->
                Column(Modifier.fillMaxWidth().clickable { opened = if (opened == index) null else index }
                    .padding(horizontal = 20.dp, vertical = 16.dp)) {
                    Label(notice.date, 11, C.Muted)
                    Spacer(Modifier.height(4.dp))
                    Label(notice.title, 15, bold = true)
                    if (opened == index) {
                        Spacer(Modifier.height(10.dp))
                        Label(notice.body, 13, C.Ink)
                    }
                }
                Spacer(Modifier.fillMaxWidth().height(1.dp).background(C.Line))
            }
        }
    }
}

@Composable
internal fun FaqScreen(onBack: () -> Unit) {
    var opened by rememberSaveable { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopBar("자주 묻는 질문 · 문의하기", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            InfoContent.faqs.forEachIndexed { index, (question, answer) ->
                Column(Modifier.fillMaxWidth().clickable { opened = if (opened == index) null else index }
                    .padding(horizontal = 20.dp, vertical = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Label("Q", 15, C.Green, true)
                        Spacer(Modifier.width(10.dp))
                        Label(question, 14, bold = true, modifier = Modifier.weight(1f))
                        Label(if (opened == index) "−" else "+", 16, C.Muted)
                    }
                    if (opened == index) {
                        Spacer(Modifier.height(10.dp))
                        Label(answer, 13, C.Muted, modifier = Modifier.padding(start = 22.dp))
                    }
                }
                Spacer(Modifier.fillMaxWidth().height(1.dp).background(C.Line))
            }
            Column(Modifier.fillMaxWidth().padding(20.dp).clip(RoundedCornerShape(14.dp)).background(C.Section).padding(18.dp)) {
                Label("더 궁금한 점이 있나요?", 14, bold = true)
                Spacer(Modifier.height(6.dp))
                Label("문의: ${InfoContent.CONTACT}", 13, C.Muted)
            }
        }
    }
}

/**
 * 앱 설정: 위치 권한(휴대폰 설정으로 이동), 마케팅 알림 동의, 로그아웃, 회원 탈퇴.
 * onLogout / onWithdraw 는 로그인했을 때만 넘깁니다.
 */
@Composable
internal fun SettingsScreen(
    marketing: Boolean,
    onMarketing: (Boolean) -> Unit,
    onLogout: (() -> Unit)?,
    onWithdraw: (() -> Unit)?,
    withdrawing: Boolean,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var confirmLogout by remember { mutableStateOf(false) }
    var confirmWithdraw by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopBar("앱 설정", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            SettingLabel("알림·권한")
            SettingRow("위치 권한", "휴대폰 설정에서 바꿀 수 있어요") {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Label("마케팅 정보 수신", 14)
                    Label("동네 할인·새 마감할인 소식", 11, C.Muted)
                }
                Switch(marketing, onMarketing, colors = SwitchDefaults.colors(checkedTrackColor = C.Green))
            }
            SectionBreak()
            SettingLabel("앱 정보")
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
                Label("버전", 14, modifier = Modifier.weight(1f))
                Label(BuildConfig.VERSION_NAME, 14, C.Muted)
            }
            if (onLogout != null || onWithdraw != null) {
                SectionBreak()
                SettingLabel("계정")
                if (onLogout != null) SettingRow("로그아웃", null) { confirmLogout = true }
                if (onWithdraw != null) SettingRow(if (withdrawing) "탈퇴하는 중…" else "회원 탈퇴", null, Color(0xFFB3261E)) {
                    if (!withdrawing) confirmWithdraw = true
                }
            }
        }
    }
    if (confirmLogout) AlertDialog(
        onDismissRequest = { confirmLogout = false },
        title = { Text("로그아웃할까요?") },
        text = { Text("이 기기에 저장한 식당 목록은 그대로 남아요.") },
        confirmButton = { TextButton(onClick = { confirmLogout = false; onLogout?.invoke() }) { Text("로그아웃") } },
        dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("취소") } },
    )
    if (confirmWithdraw) AlertDialog(
        onDismissRequest = { confirmWithdraw = false },
        title = { Text("정말 탈퇴할까요?") },
        text = {
            Text("저장한 식당과 내 정보가 지워지고 되돌릴 수 없어요. 아직 받지 않은 예약은 수령 마감 30분 뒤 노쇼로 처리돼요. " +
                "사장님 계정이면 가게 관리도 더 이상 할 수 없어요.")
        },
        confirmButton = { TextButton(onClick = { confirmWithdraw = false; onWithdraw?.invoke() }) { Text("탈퇴하기", color = Color(0xFFB3261E)) } },
        dismissButton = { TextButton(onClick = { confirmWithdraw = false }) { Text("취소") } },
    )
}

@Composable
private fun SettingLabel(text: String) {
    Label(text, 12, C.Muted, modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp))
}

@Composable
private fun SettingRow(title: String, subtitle: String?, color: Color = C.Ink, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Label(title, 14, color)
            if (subtitle != null) Label(subtitle, 11, C.Muted)
        }
        Label("›", 18, C.Muted)
    }
}
