package com.lasteat.app.onboarding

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * 제휴 소개 (사장님용 랜딩)
 * 역할 선택 '사장님' 또는 손님 My 탭의 사장님 카드에서 열리고,
 * '가게 등록 시작하기'를 누르면 owner_sprint3 의 가게 선택(OwnerEntryFlow)으로 이어집니다.
 */
@Composable
fun PartnerIntroScreen(onStart: () -> Unit, onBack: () -> Unit) {
    OnboardingFrame(
        barLabel = "사장님 · 제휴 안내",
        eyebrow = "LastEat 제휴",
        title = "우리 동네 손님을\n가게로 이어드려요",
        subtitle = "가까운 이웃에게 가게를 알리고, 할인 공지로 발걸음을 만들어 보세요.",
        onBack = onBack,
        bottom = {
            PrimaryButton("가게 등록 시작하기", onStart)
            BottomCaption("이미 등록한 사장님은 다음 화면에서 내 가게 관리로 이동할 수 있어요.")
        },
    ) {
        StoreIllustration(height = 180)

        // ── 입점 효과 ─────────────────────────────
        SectionHeader("입점하면 이런 점이 좋아요")
        BenefitRow(LastEatIcons.Pin, "근처 손님에게 먼저 보여요", "주변 탐색 지도와 목록에서 우리 가게가 동네 손님에게 노출돼요.")
        BenefitRow(LastEatIcons.Clock, "한가한 시간에도 손님이 와요", "마감 직전·브레이크 전처럼 비는 시간에 맞춘 할인으로 방문을 늘려요.")
        BenefitRow(LastEatIcons.Ticket, "할인 공지로 단골을 만들어요", "손님은 공지를 저장하고 다시 찾아와요. 공지는 언제든 공개·비공개로 바꿀 수 있어요.")

        // ── 등록 3단계 ─────────────────────────────
        SectionHeader("등록은 3단계면 끝나요")
        WhiteCard {
            StepRow(1, "우리 가게 찾기", "가게 이름으로 검색하고 카카오 지도에서 위치를 확인해요.")
            HorizontalDivider(Modifier.padding(vertical = Spacing.md), color = OnbColors.Line)
            StepRow(2, "사업자등록증 확인", "등록증 사진을 찍으면 정보를 자동으로 읽고, 국세청에서 바로 확인해요.")
            HorizontalDivider(Modifier.padding(vertical = Spacing.md), color = OnbColors.Line)
            StepRow(3, "카카오 로그인하고 등록 완료", "등록이 끝나면 바로 사장님 홈에서 가게를 꾸밀 수 있어요.")
        }

        // ── 할인 공지 예시 ─────────────────────────────
        SectionHeader("손님에게 이렇게 보여요")
        Text("할인 공지 예시", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(Spacing.sm))
        WhiteCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(LastEatIcons.Store, size = 44)
                Spacer(Modifier.width(Spacing.md))
                Column(Modifier.weight(1f)) {
                    Text("우리 가게", style = MaterialTheme.typography.titleSmall)
                    Text("마감 할인 20%", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                }
                TagChip("공개 중")
            }
            HorizontalDivider(Modifier.padding(vertical = Spacing.md), color = OnbColors.Line)
            NoticeLine("이용 조건", "평일 20:00 이후 · 1만원 이상")
            Spacer(Modifier.height(4.dp))
            NoticeLine("유효 기간", "12.01–12.31", emphasize = true)
        }
        Spacer(Modifier.height(Spacing.lg))
        InfoNote(LastEatIcons.Info, "할인 공지는 사장님 홈에서 언제든 새로 올리거나 수정할 수 있어요.")
    }
}

@Composable
private fun SectionHeader(text: String) {
    Spacer(Modifier.height(Spacing.Section))
    Text(text, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
    Spacer(Modifier.height(Spacing.md))
}

@Composable
private fun BenefitRow(icon: ImageVector, title: String, description: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = Spacing.sm), verticalAlignment = Alignment.Top) {
        IconTile(icon, size = 40)
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(2.dp))
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StepRow(number: Int, title: String, description: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Text("$number", color = Color.White, style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun NoticeLine(label: String, value: String, emphasize: Boolean = false) {
    Row {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(64.dp))
        Text(
            value,
            style = if (emphasize) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall,
            color = if (emphasize) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}
