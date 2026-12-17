package com.lasteat.app.ui.customer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lasteat.app.onboarding.LastEatIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.lasteat.app.ui.customer.CustomerColors as C

/** 남은 시간 표시가 흐르도록 30초마다 현재 시각을 갱신 */
@Composable
private fun rememberNow(): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) { delay(30_000); value = System.currentTimeMillis() }
    }
    return now
}

@Composable
internal fun TopBar(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        AssetButton(ResultsAssets.ArrowLeft, "뒤로", 22.dp, onBack)
        Label(title, 17, bold = true)
    }
}

@Composable
private fun StatusChip(text: String, strong: Boolean) {
    Label(text, 11, if (strong) Color.White else C.Body, true,
        Modifier.background(if (strong) C.Green else C.Section, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 4.dp))
}

// ─────────────────────────────────────────────────────────────
// 혜택·이벤트 탭 안의 마감할인 목록 (GET /closing-deals)
// ─────────────────────────────────────────────────────────────
@Composable
internal fun ClosingDealList(neighborhood: String, open: (Long) -> Unit) {
    val now = rememberNow()
    var sort by rememberSaveable { mutableStateOf("가까운 순") }
    var availableOnly by rememberSaveable { mutableStateOf(false) }
    val deals = ClosingDealRepository.deals
        .filter { it.status(now) != DealStatus.CLOSED }                  // 손님에게는 OPEN, SOLD_OUT 만
        .filter { !availableOnly || it.status(now) == DealStatus.OPEN }
        .let { list -> if (sort == "마감 임박") list.sortedBy { it.pickupEndAt } else list.sortedBy { it.distance } }

    Column {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label("지금, 남은 메뉴 할인", 18, bold = true)
                Label("$neighborhood · 예약하고 수령할 때 가게에서 결제해요", 11, C.Muted)
                if (ClosingDealRepository.usingSamples) Label("서버에 연결하지 못해 예시 데이터를 보여주고 있어요", 11, C.Muted)
            }
        }
        Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            FilterChipUi("가까운 순", sort == "가까운 순", { sort = "가까운 순" })
            FilterChipUi("마감 임박", sort == "마감 임박", { sort = "마감 임박" })
            FilterChipUi("예약 가능만", availableOnly, { availableOnly = !availableOnly })
        }
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (deals.isEmpty()) Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Label("지금 예약할 수 있는 마감할인이 없어요", 16, bold = true)
                Label("저녁 마감 시간대에 다시 확인해 보세요", 12, C.Muted)
            }
            deals.forEach { deal -> DealCard(deal, now) { open(deal.id) } }
        }
    }
}

@Composable
private fun DealCard(deal: ClosingDeal, now: Long, onOpen: () -> Unit) {
    val soldOut = deal.status(now) == DealStatus.SOLD_OUT
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, C.Line, RoundedCornerShape(16.dp))
        .clickable(role = Role.Button, onClickLabel = "${deal.menuName} 상세 보기", onClick = onOpen).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box {
            FigmaImage(deal.photo, "${deal.menuName} 사진", Modifier.size(92.dp).clip(RoundedCornerShape(12.dp)).alpha(if (soldOut) 0.45f else 1f), crop = true)
            Label("${deal.discountRate}%", 12, Color.White, true,
                Modifier.padding(6.dp).background(if (soldOut) C.Muted else C.Green, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Label("${deal.storeName} · ${deal.distance}m", 11, C.Muted, maxLines = 1)
            Label(deal.menuName, 16, bold = true, maxLines = 1)
            Row(verticalAlignment = Alignment.Bottom) {
                Label(deal.salePrice.wonText(), 16, C.Ink, true)
                Spacer(Modifier.width(6.dp))
                Text(deal.originalPrice.wonText(), fontSize = 11.sp, color = C.Muted, textDecoration = TextDecoration.LineThrough)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (soldOut) StatusChip("품절", false) else StatusChip("${deal.stock}개 남음", true)
                Label("${deal.pickupEndAt.clockText()}까지 수령 · ${remainingText(deal.pickupEndAt, now)}", 11, C.Body, maxLines = 1)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────
// 마감할인 상세 + 예약하기 (GET /closing-deals/{id}, POST .../reservations)
// ─────────────────────────────────────────────────────────────
@Composable
internal fun ClosingDealDetail(
    dealId: Long,
    signedIn: Boolean,
    onNeedLogin: () -> Unit,
    onReserved: (Long) -> Unit,
    onOpenReservation: (Long) -> Unit,
    onBack: () -> Unit,
) {
    val now = rememberNow()
    val scope = rememberCoroutineScope()
    var submitting by remember { mutableStateOf(false) }
    LaunchedEffect(dealId) { ClosingDealRepository.refreshDeal(dealId) } // 최신 재고·내 예약 여부
    val deal = ClosingDealRepository.deal(dealId)
    if (deal == null) {
        Column(Modifier.fillMaxSize()) {
            TopBar("마감할인", onBack)
            Label("이미 끝났거나 없는 마감할인이에요.", 14, C.Muted, modifier = Modifier.padding(20.dp))
        }
        return
    }
    val status = deal.status(now)
    val mine = ClosingDealRepository.myReservationFor(deal.id)
    val maxQty = minOf(ClosingDealRepository.MaxQuantity, deal.stock).coerceAtLeast(1)
    var pickedQuantity by rememberSaveable(dealId) { mutableStateOf(1) }
    val quantity = pickedQuantity.coerceAtMost(maxQty) // 재고가 줄면 고른 수량도 맞춰 줄임
    var error by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        TopBar("마감할인", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Box {
                FigmaImage(deal.photo, "${deal.menuName} 사진", Modifier.fillMaxWidth().height(230.dp), crop = true)
                Label("${deal.discountRate}% 할인", 13, Color.White, true,
                    Modifier.padding(14.dp).background(C.Green, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 5.dp))
            }
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label("${deal.storeName} · ${deal.category} · ${deal.distance}m", 12, C.Muted)
                Label(deal.menuName, 22, bold = true)
                Label(deal.menuDescription, 13, C.Body)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Label("${deal.discountRate}%", 22, C.Green, true)
                    Spacer(Modifier.width(8.dp))
                    Label(deal.salePrice.wonText(), 22, bold = true)
                    Spacer(Modifier.width(8.dp))
                    Text(deal.originalPrice.wonText(), fontSize = 13.sp, color = C.Muted, textDecoration = TextDecoration.LineThrough)
                }
            }
            Column(Modifier.padding(horizontal = 20.dp).fillMaxWidth().background(C.Section, RoundedCornerShape(14.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                InfoRow("남은 수량", if (status == DealStatus.SOLD_OUT) "품절" else "${deal.stock}개", status == DealStatus.OPEN)
                InfoRow("수령 마감", "${deal.pickupEndAt.clockText()}까지 (${remainingText(deal.pickupEndAt, now)})")
                InfoRow("결제", "가게에서 받을 때 결제해요")
            }
            SectionBreak()
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Label("가게 정보", 15, bold = true)
                Label(deal.storeAddress, 13, C.Body)
                if (deal.storePhone.isNotBlank()) Label(deal.storePhone, 13, C.Body)
            }
            SectionBreak()
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label("예약 전에 확인해 주세요", 13, bold = true)
                Label("· 한 번에 1~5개까지 예약할 수 있어요.", 12, C.Body)
                Label("· 같은 마감할인은 한 번만 예약할 수 있어요. 수량을 바꾸려면 취소 후 다시 예약해 주세요.", 12, C.Body)
                Label("· 수령 마감 전까지 취소할 수 있고, 받지 않으면 노쇼로 처리돼요.", 12, C.Body)
            }
        }

        // 하단 예약 영역
        HorizontalDivider(color = C.Line)
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            if (error != null) Label(error!!, 12, Color(0xFFC0392B), modifier = Modifier.padding(bottom = 8.dp))
            when {
                mine != null -> BottomButton("예약한 마감할인이에요 · 예약 보기", true) { onOpenReservation(mine.id) }
                status == DealStatus.OPEN -> {
                    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Label("수량", 14, bold = true, modifier = Modifier.weight(1f))
                        Stepper(quantity, 1, maxQty) { pickedQuantity = it; error = null }
                    }
                    BottomButton(
                        if (submitting) "예약하는 중…" else "${quantity}개 예약하기 · ${(deal.salePrice * quantity).wonText()}",
                        !submitting,
                    ) {
                        if (!signedIn) { onNeedLogin(); return@BottomButton }
                        submitting = true
                        scope.launch {
                            when (val result = ClosingDealRepository.reserveAsync(deal.id, quantity)) {
                                is ReserveResult.Success -> onReserved(result.reservation.id)
                                is ReserveResult.Failure -> {
                                    if (result.error == ReserveError.NEED_LOGIN) onNeedLogin()
                                    error = result.error.message
                                }
                            }
                            submitting = false
                        }
                    }
                }
                status == DealStatus.SOLD_OUT -> BottomButton("품절됐어요", false) {}
                else -> BottomButton("마감된 할인이에요", false) {}
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, emphasize: Boolean = false) {
    Row {
        Label(label, 13, C.Muted, modifier = Modifier.width(72.dp))
        Label(value, 13, if (emphasize) C.Green else C.Ink, emphasize)
    }
}

@Composable
private fun Stepper(value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(Modifier.border(1.dp, C.Line, RoundedCornerShape(10.dp)), verticalAlignment = Alignment.CenterVertically) {
        StepButton("−", value > min) { onChange(value - 1) }
        Label("$value", 15, bold = true, modifier = Modifier.width(36.dp).wrapContentWidth())
        StepButton("+", value < max) { onChange(value + 1) }
    }
}

@Composable
private fun StepButton(symbol: String, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(38.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick), Alignment.Center) {
        Label(symbol, 18, if (enabled) C.Ink else C.Line, true)
    }
}

@Composable
private fun BottomButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp))
        .background(if (enabled) C.Green else C.Line)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick), Alignment.Center) {
        Label(text, 15, if (enabled) Color.White else C.Muted, true)
    }
}

// ─────────────────────────────────────────────────────────────
// 예약 상세 = 수령 화면 (GET /reservations/{id}, POST .../cancel)
// ─────────────────────────────────────────────────────────────
@Composable
internal fun ReservationDetail(reservationId: Long, justReserved: Boolean, onBack: () -> Unit) {
    val now = rememberNow()
    val reservation = ClosingDealRepository.reservation(reservationId)
    var askCancel by remember { mutableStateOf(false) }
    var cancelError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        TopBar(if (justReserved) "예약 완료" else "예약 상세", onBack)
        if (reservation == null) {
            Label("예약을 찾을 수 없어요.", 14, C.Muted, modifier = Modifier.padding(20.dp))
            return@Column
        }
        val active = reservation.status == ReservationStatus.RESERVED
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (justReserved && active) {
                Column {
                    Label("예약이 완료됐어요!", 22, bold = true)
                    Label("수령 마감 전에 가게에서 이 화면을 보여 주세요.", 13, C.Body)
                }
            }
            // 가게에 보여 주는 카드
            Column(Modifier.fillMaxWidth().border(1.5.dp, if (active) C.Green else C.Line, RoundedCornerShape(18.dp))
                .background(if (active) Color(0xFFF8FBF6) else Color.White, RoundedCornerShape(18.dp)).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusChip(reservation.status.label, active)
                Spacer(Modifier.height(4.dp))
                Label("예약 번호", 12, C.Muted)
                Label("#${reservation.id}", 34, if (active) C.DeepGreen else C.Muted, true)
                Label(reservation.storeName, 15, bold = true)
                Label("${reservation.menuName} × ${reservation.quantity}", 14, C.Body)
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = C.Line)
                Row(Modifier.fillMaxWidth()) {
                    Label("가게에서 결제할 금액", 13, C.Muted, modifier = Modifier.weight(1f))
                    Label(reservation.totalPrice.wonText(), 17, bold = true)
                }
                Row(Modifier.fillMaxWidth()) {
                    Label("수령 마감", 13, C.Muted, modifier = Modifier.weight(1f))
                    Label(
                        if (active) "${reservation.pickupEndAt.clockText()} (${remainingText(reservation.pickupEndAt, now)})"
                        else reservation.pickupEndAt.dateTimeText(),
                        13, if (active) C.Green else C.Body, active,
                    )
                }
                Row(Modifier.fillMaxWidth()) {
                    Label("예약 시각", 13, C.Muted, modifier = Modifier.weight(1f))
                    Label(reservation.reservedAt.dateTimeText(), 13, C.Body)
                }
                reservation.pickedUpAt?.let {
                    Row(Modifier.fillMaxWidth()) {
                        Label("수령 시각", 13, C.Muted, modifier = Modifier.weight(1f))
                        Label(it.dateTimeText(), 13, C.Body)
                    }
                }
            }
            if (active) Row(Modifier.fillMaxWidth().background(C.LightGreen, RoundedCornerShape(12.dp)).padding(14.dp)) {
                Icon(LastEatIcons.Info, null, Modifier.size(16.dp), tint = C.Green)
                Spacer(Modifier.width(8.dp))
                Label("가게에 도착하면 이 화면의 예약 번호를 보여 주세요. 사장님이 확인 후 수령 완료로 바꿔 드려요.", 12, C.DeepGreen)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Label("가게 정보", 14, bold = true)
                Label(reservation.storeAddress, 13, C.Body)
                if (reservation.storePhone.isNotBlank()) Label(reservation.storePhone, 13, C.Body)
            }
        }
        if (cancelError != null) Label(cancelError!!, 12, Color(0xFFC0392B), modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        if (reservation.cancelable(now)) {
            HorizontalDivider(color = C.Line)
            Box(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, C.Line, RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button) { askCancel = true }, Alignment.Center) {
                    Label("예약 취소", 14, C.Body, true)
                }
            }
        }
    }
    if (askCancel) AlertDialog(
        onDismissRequest = { askCancel = false },
        title = { Label("예약을 취소할까요?", 18, bold = true) },
        text = { Label("취소하면 수량이 다른 손님에게 돌아가요.", 14, C.Body) },
        confirmButton = {
            TextButton(onClick = {
                askCancel = false
                scope.launch {
                    cancelError = if (ClosingDealRepository.cancelAsync(reservationId)) null
                    else "취소하지 못했어요. 수령 마감이 지났거나 이미 처리된 예약일 수 있어요."
                }
            }) { Text("예약 취소") }
        },
        dismissButton = { TextButton(onClick = { askCancel = false }) { Text("유지하기") } },
    )
}

// ─────────────────────────────────────────────────────────────
// 내 예약 목록 (GET /members/me/reservations)
// ─────────────────────────────────────────────────────────────
@Composable
internal fun MyReservations(open: (Long) -> Unit, onBack: () -> Unit, onBrowseDeals: () -> Unit) {
    val now = rememberNow()
    var tab by rememberSaveable { mutableStateOf("이용 예정") }
    LaunchedEffect(Unit) { ClosingDealRepository.refreshReservations() }
    val all = ClosingDealRepository.reservations
    // 앱 탭 구분은 API 명세와 같게: 이용 예정 = RESERVED, 지난 예약 = PICKED_UP·CANCELED·NO_SHOW
    val items = if (tab == "이용 예정") all.filter { it.status == ReservationStatus.RESERVED } else all.filter { it.status != ReservationStatus.RESERVED }
    Column(Modifier.fillMaxSize()) {
        TopBar("내 예약", onBack)
        Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            FilterChipUi("이용 예정 ${all.count { it.status == ReservationStatus.RESERVED }}", tab == "이용 예정", { tab = "이용 예정" })
            FilterChipUi("지난 예약", tab == "지난 예약", { tab = "지난 예약" })
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (items.isEmpty()) Column(Modifier.fillMaxWidth().padding(vertical = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Label(if (tab == "이용 예정") "예약한 마감할인이 없어요" else "지난 예약이 없어요", 16, bold = true)
                Spacer(Modifier.height(4.dp))
                Label("동네 가게의 남은 메뉴를 할인가로 예약해 보세요", 12, C.Muted)
                if (tab == "이용 예정") {
                    Spacer(Modifier.height(16.dp))
                    Label("마감할인 보러 가기 →", 13, C.Green, true, Modifier.clickable(onClick = onBrowseDeals).padding(8.dp))
                }
            }
            items.forEach { r ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.dp, C.Line, RoundedCornerShape(14.dp))
                    .clickable { open(r.id) }.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusChip(r.status.label, r.status == ReservationStatus.RESERVED)
                        Spacer(Modifier.weight(1f))
                        Label("#${r.id}", 12, C.Muted)
                    }
                    Spacer(Modifier.height(4.dp))
                    Label(r.storeName, 12, C.Muted)
                    Label("${r.menuName} × ${r.quantity}", 15, bold = true)
                    Row {
                        Label(r.totalPrice.wonText(), 13, bold = true, modifier = Modifier.weight(1f))
                        Label(
                            if (r.status == ReservationStatus.RESERVED) "${r.pickupEndAt.clockText()}까지 · ${remainingText(r.pickupEndAt, now)}"
                            else r.reservedAt.dateTimeText(),
                            12, if (r.status == ReservationStatus.RESERVED) C.Green else C.Muted,
                        )
                    }
                }
            }
        }
    }
}
