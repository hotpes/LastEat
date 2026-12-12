package com.lasteat.app.ui.customer

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lasteat.app.ui.customer.CustomerColors as C

@Composable
internal fun ColumnScope.RestaurantDetail(item: PreviewRestaurant, saved: Boolean,
    toggle: () -> Unit, back: () -> Unit) {
    if (item.fromServer) {
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            AssetButton(DetailAssets.ArrowLeft, "상세 닫기", 22.dp, back)
            Spacer(Modifier.weight(1f))
            AssetButton(if (saved) SavedAssets.Icon8 else DetailAssets.Bookmark,
                if (saved) "식당 저장 해제" else "식당 저장", 21.dp, toggle)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Label(item.name, 26, bold = true)
            Label("${item.category} · ${item.status} · ${item.distanceText}", 13, C.Body)
            if (item.description.isNotBlank()) Label(item.description, 16, C.Ink)
            item.offers.forEach { offer -> BadgeUi(offer.title) }
        }
        return
    }
    var tab by rememberSaveable(item.id) { mutableStateOf(0) }
    var action by remember { mutableStateOf<String?>(null) }
    Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 12.dp),verticalAlignment = Alignment.CenterVertically) {
        AssetButton(DetailAssets.ArrowLeft,"상세 닫기",22.dp,back)
        Spacer(Modifier.weight(1f)); Label(item.name,15,bold = true); Spacer(Modifier.weight(1f))
        AssetButton(DetailAssets.Share2,"공유",21.dp) {action = "공유"}
        AssetButton(if(saved) SavedAssets.Icon8 else DetailAssets.Bookmark,
            if(saved) "${item.name} 저장 해제" else "${item.name} 저장",21.dp,toggle)
    }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().height(228.dp),horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            FigmaImage(if(item.id == "101" && !item.photo.startsWith("http")) DetailAssets.SignatureDish else item.photo,
                "${item.name} 대표 음식",Modifier.weight(270f).fillMaxHeight(),crop = true)
            Column(Modifier.weight(138f),verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FigmaImage(DetailAssets.DiningRoomPhoto,"식당 내부",Modifier.fillMaxWidth().height(112.dp),crop = true)
                Box {
                    FigmaImage(DetailAssets.SecondaryDishPhoto,"추가 음식 사진",Modifier.fillMaxWidth().height(112.dp),crop = true)
                    Label("예시 사진",10,Color.White,modifier = Modifier.align(Alignment.BottomEnd).padding(9.dp)
                        .background(C.Ink.copy(alpha = .7f),RoundedCornerShape(6.dp)).padding(horizontal = 7.dp,vertical = 3.dp))
                }
            }
        }
        Column(Modifier.padding(20.dp),verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Label("숭실대 · ${item.category} · ${item.description}",12,C.Muted,modifier = Modifier.weight(1f))
                Label(item.status,12,C.Green,true)
            }
            Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Label(item.name,28,bold = true); BadgeUi("동네 추천")
            }
            Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                AssetIcon(DetailAssets.Star,15.dp); Label(item.rating,13,bold = true)
                Label("리뷰 ${item.reviews} · 내 위치에서 ${item.distanceText}",12,C.Body)
            }
            Label("가게명과 주소는 카카오맵 기준입니다. 사진·메뉴·영업 상태·혜택은 테스트 예시입니다.",13,C.Body)
        }
        Row(Modifier.fillMaxWidth().height(48.dp)) {
            listOf("정보","메뉴","혜택 ${item.offers.size}").forEachIndexed { index,label ->
                Column(Modifier.weight(1f).fillMaxHeight().clickable {tab = index},horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f),Alignment.Center) {Label(label,13,if(tab == index) C.Green else C.Muted,tab == index)}
                    Box(Modifier.fillMaxWidth().height(2.dp).background(if(tab == index) C.Green else C.Line))
                }
            }
        }
        if(tab == 0) {
            Column(Modifier.padding(20.dp),verticalArrangement = Arrangement.spacedBy(14.dp)) {
                InfoRow(DetailAssets.MapPin,campusAddresses[item.id] ?: "주소 미등록","카카오맵 등록 주소")
                InfoRow(DetailAssets.Clock3,"11:00–21:00 · 라스트오더 20:30","브레이크타임 15:30–17:00 · 매주 월요일 휴무")
                InfoRow(DetailAssets.Phone,"연락처 미등록")
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {BadgeUi("혼밥 좋아요");BadgeUi("포장 가능");BadgeUi("주차 불가")}
            }
            SectionBreak()
        }
        if(tab != 2) {
            Column(Modifier.padding(20.dp),verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                    Label("대표 메뉴",18,bold = true,modifier = Modifier.weight(1f))
                    Label("전체 메뉴 8 ›",12,C.Muted,modifier = Modifier.clickable {tab = 1})
                }
                Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    FigmaImage(DetailAssets.DishPhoto,"연어 아보카도 덮밥",Modifier.size(74.dp,70.dp)
                        .clip(RoundedCornerShape(12.dp)),crop = true)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Label("연어 아보카도 덮밥",14,bold = true)
                        Label("구운 연어와 고소한 아보카도의 조화",11,C.Muted)
                        Label("15,000원",14,bold = true)
                    }
                }
                Row {Label("소고기 버섯 솥밥",13,modifier = Modifier.weight(1f));Label("16,000원",13,bold = true)}
            }
            SectionBreak()
        }
        if(tab != 1) Column(Modifier.padding(20.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Label("테스트 혜택",18,bold = true)
            if(item.offers.isEmpty()) Label("등록된 혜택이 없습니다.",13,C.Muted)
            item.offers.forEach { offer -> Label(offer.title,15,C.Green,true) }
        }
    }
    HorizontalDivider(color = C.Line)
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp,vertical = 12.dp),horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.width(108.dp).height(48.dp).background(C.LightGreen,RoundedCornerShape(12.dp))
            .clickable {action = "전화"},verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.Center) {
            AssetIcon(DetailAssets.Phone1,18.dp); Spacer(Modifier.width(7.dp)); Label("전화",14,C.Green,true)
        }
        Row(Modifier.weight(1f).height(48.dp).background(C.Green,RoundedCornerShape(12.dp))
            .clickable {action = "길찾기"},verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.Center) {
            AssetIcon(DetailAssets.Navigation,18.dp); Spacer(Modifier.width(7.dp)); Label("길찾기",14,Color.White,true)
        }
    }
    if(action != null) AlertDialog(onDismissRequest = {action = null},
        title = {Label(action!!,20,bold = true)},
        text = {Label(when(action) {"전화" -> "연락처 미등록";"길찾기" -> campusAddresses[item.id] ?: "주소 미등록";else -> "${item.name} · 숭실대 ${item.category}"},14,C.Body)},
        confirmButton = {TextButton(onClick = {action = null}) {Text("닫기")}})
}

@Composable
private fun InfoRow(icon: String, title: String, subtitle: String? = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AssetIcon(icon,18.dp)
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Label(title,13);if(subtitle != null) Label(subtitle,11,C.Muted)
        }
    }
}
