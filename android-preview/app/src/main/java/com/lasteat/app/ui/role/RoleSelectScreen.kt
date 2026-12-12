package com.lasteat.app.ui.role

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.lasteat.app.ui.customer.CustomerTheme
internal object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val Screen = 20.dp
    val xl = 24.dp
    val Section = 32.dp
}

private val OnbShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(999.dp),
)

/** 손님 화면(CustomerTheme)과 같은 색에 온보딩 시안의 모서리 값을 더한 테마 */
@Composable
internal fun OnbTheme(content: @Composable () -> Unit) {
    CustomerTheme {
        MaterialTheme(
            colorScheme = MaterialTheme.colorScheme,
            typography = MaterialTheme.typography,
            shapes = OnbShapes,
            content = content,
        )
    }
}

internal object OnbColors {
    val Canvas = Color(0xFFF6F8F4)       // 화면 배경
    val Tint = Color(0xFFE8F1E6)         // 안내 박스, 일러스트 배경, 칩
    val TintStrong = Color(0xFFC9DFC9)   // 일러스트 포인트
    val Deep = Color(0xFF3A6B49)         // 간판·문
    val Line = Color(0xFFE2E8E0)         // 카드 테두리
}
@Composable
fun IconTile(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Int = 48,
    background: Color = OnbColors.Tint,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    Box(
        modifier.size(size.dp).clip(RoundedCornerShape((size / 4).dp)).background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size((size / 2).dp))
    }
}
@Composable
internal fun RoleSelectScreen(onCustomer: () -> Unit, onOwner: () -> Unit) {
    Column(Modifier.fillMaxSize().background(OnbColors.Canvas).systemBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(52.dp).padding(horizontal = Spacing.Screen),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("함께 시작해요", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text("LastEat", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.Screen)) {
            Spacer(Modifier.height(Spacing.md))
            Text("반가워요!\n어떻게 오셨나요?", style = MaterialTheme.typography.headlineMedium.copy(fontSize = 26.sp, lineHeight = 36.sp))
            Spacer(Modifier.height(Spacing.sm))
            Text("나에게 맞는 LastEat을 시작해 보세요.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Spacing.xl))
            RoleCard(
                icon = LastEatIcons.Utensils,
                title = "동네 주민이에요",
                description = "가까운 맛집을 발견하고\n우리 동네만의 혜택을 즐겨요.",
                highlighted = true,
                onClick = onCustomer,
            )
            Spacer(Modifier.height(Spacing.md))
            RoleCard(
                icon = LastEatIcons.Store,
                title = "사장님이에요",
                description = "우리 가게를 알리고\n이웃에게 특별한 혜택을 전해요.",
                highlighted = false,
                onClick = onOwner,
            )
        }
        Text(
            "역할은 나중에 마이페이지에서 변경할 수 있어요.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.lg),
        )
    }
}

@Composable
private fun RoleCard(icon: ImageVector, title: String, description: String, highlighted: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = if (highlighted) OnbColors.Tint else Color.White,
        border = BorderStroke(1.dp, OnbColors.Line),
    ) {
        Column(Modifier.padding(Spacing.xl)) {
            Row(verticalAlignment = Alignment.Top) {
                IconTile(icon, size = 44, background = if (highlighted) Color.White else OnbColors.Tint)
                Spacer(Modifier.weight(1f))
                Icon(LastEatIcons.ArrowUpRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(Spacing.xl))
            Text(title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(Spacing.sm))
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}


private object LastEatIcons {
    private fun line(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach { d ->
                addPath(
                    pathData = addPathNodes(d),
                    fill = null,
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 1.8f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    val Utensils = line("Utensils", "M7 3v18", "M4 3v5a3 3 0 0 0 6 0V3", "M17 21V3c-2 0-3.5 2.5-3.5 6.5V13H17")
    val Store = line(
        "Store",
        "M4 10v10h16V10",
        "M3 7l2-4h14l2 4a3 3 0 0 1-6 0 3 3 0 0 1-6 0 3 3 0 0 1-6 0z",
        "M10 20v-5h4v5",
    )
    val ArrowUpRight = line("ArrowUpRight", "M7 17L17 7", "M9 7h8v8")
}
