package com.lasteat.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lasteat.app.ui.owner.Badge
import com.lasteat.app.ui.owner.MenuItem
import com.lasteat.app.ui.owner.OwnerIcons
import com.lasteat.app.ui.owner.OwnerReadException
import com.lasteat.app.ui.owner.WhiteCard
import com.lasteat.app.ui.owner.won
import java.io.IOException
import java.time.Duration
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

// ─────────────────────────────────────────────────────────────
// 사장님 마감할인·예약 (API 명세 v0.3 '사장님 > 마감할인')
//  - 오늘 마감할인 등록 · 재고 조절 · 조기 마감
//  - 오늘 예약 확인 · 수령 완료 · 노쇼 처리
// 손님 앱의 픽업 화면에 보이는 '#예약 번호'가 여기 예약 카드의 번호와 같습니다.
// ─────────────────────────────────────────────────────────────

internal val SeoulZone: ZoneId = ZoneId.of("Asia/Seoul")

internal enum class OwnerDealStatus(val label: String) {
    SCHEDULED("노출 예정"), OPEN("예약 가능"), SOLD_OUT("품절"), CLOSED("마감");
    companion object { fun of(code: String) = entries.firstOrNull { it.name == code } ?: CLOSED }
}

internal enum class OwnerReservationStatus(val label: String) {
    RESERVED("수령 대기"), PICKED_UP("수령 완료"), CANCELED("손님 취소"), NO_SHOW("노쇼");
    companion object { fun of(code: String) = entries.firstOrNull { it.name == code } ?: CANCELED }
}

internal data class OwnerDeal(
    val id: Long,
    val status: OwnerDealStatus,
    val menuName: String,
    val originalPrice: Int,
    val salePrice: Int,
    val discountRate: Int,
    val stock: Int,
    val reservedQuantity: Int,
    val pickedUpQuantity: Int,
    val openAt: OffsetDateTime?,
    val pickupEndAt: OffsetDateTime?,
)

internal data class OwnerReservation(
    val id: Long,
    val status: OwnerReservationStatus,
    val quantity: Int,
    val totalPrice: Int,
    val reservedAt: OffsetDateTime?,
    val pickedUpAt: OffsetDateTime?,
    val nickname: String,
    val dealId: Long,
    val menuName: String,
    val pickupEndAt: OffsetDateTime?,
)

internal data class OwnerDealDraft(
    val menuId: Long,
    val salePrice: Int,
    val stock: Int,
    val openAt: OffsetDateTime,
    val pickupEndAt: OffsetDateTime,
)

private fun JSONObject.time(key: String): OffsetDateTime? =
    optString(key).takeIf { it.isNotBlank() && it != "null" }?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() }

internal fun JSONObject.toOwnerDeal(): OwnerDeal {
    val menu = optJSONObject("menu")
    val original = optInt("originalPrice")
    val sale = optInt("salePrice")
    return OwnerDeal(
        id = getLong("id"),
        status = OwnerDealStatus.of(optString("status")),
        menuName = menu?.optString("name").orEmpty().ifBlank { "메뉴" },
        originalPrice = original,
        salePrice = sale,
        discountRate = if (has("discountRate")) optInt("discountRate") else if (original > 0) (original - sale) * 100 / original else 0,
        stock = optInt("stock"),
        reservedQuantity = optInt("reservedQuantity"),
        pickedUpQuantity = optInt("pickedUpQuantity"),
        openAt = time("openAt"),
        pickupEndAt = time("pickupEndAt"),
    )
}

internal fun JSONObject.toOwnerReservation(): OwnerReservation {
    val deal = optJSONObject("closingDeal")
    return OwnerReservation(
        id = getLong("id"),
        status = OwnerReservationStatus.of(optString("status")),
        quantity = getInt("quantity"),
        totalPrice = optInt("totalPrice"),
        reservedAt = time("reservedAt"),
        pickedUpAt = time("pickedUpAt"),
        nickname = optString("memberNickname").takeUnless { it.isBlank() || it == "null" } ?: "손님",
        dealId = deal?.optLong("id") ?: 0L,
        menuName = deal?.optString("menuName").orEmpty().ifBlank { "메뉴" },
        pickupEndAt = deal?.time("pickupEndAt"),
    )
}

private val hhmm = DateTimeFormatter.ofPattern("HH:mm")
private fun OffsetDateTime?.clock() = this?.atZoneSameInstant(SeoulZone)?.format(hhmm) ?: "--:--"

/** "21:30" → 다음에 오는 그 시각 (지금보다 이르면 내일) */
internal fun nextClock(text: String, after: OffsetDateTime): OffsetDateTime? {
    val time = runCatching { LocalTime.parse(text.trim(), hhmm) }.getOrNull() ?: return null
    var at = after.atZoneSameInstant(SeoulZone).toLocalDate().atTime(time).atZone(SeoulZone).toOffsetDateTime()
    if (!at.isAfter(after)) at = at.plusDays(1)
    return at
}

/** 서버 요청 + 화면. 사장님 홈(OwnerServerHost)에서 '마감할인·예약'을 누르면 열립니다. */
@Composable
internal fun OwnerClosingDealHost(
    accessToken: String,
    menus: List<MenuItem>,
    resolveStoreId: suspend () -> Long,
    onAccessError: (OwnerReadException) -> Boolean,
    onBack: () -> Unit,
) {
    val api = remember { OwnerWriteApi() }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var deals by remember { mutableStateOf<List<OwnerDeal>>(emptyList()) }
    var reservations by remember { mutableStateOf<List<OwnerReservation>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }

    BackHandler { if (creating) creating = false else onBack() }

    fun messageOf(error: Throwable): String? = when (error) {
        is OwnerReadException -> if (onAccessError(error)) null else when (error.errorCode) {
            "CLOSING_DEAL_NOT_OPEN" -> "이미 끝난 마감할인이라 바꿀 수 없어요."
            "INVALID_RESERVATION_STATUS" -> "이미 처리된 예약이에요. 목록을 새로 불러왔어요."
            "MENU_NOT_FOUND" -> "메뉴를 찾지 못했어요. 메뉴 관리에서 확인해 주세요."
            else -> error.message ?: "처리하지 못했어요."
        }
        is IOException -> "서버에 연결하지 못했어요. 잠시 후 다시 시도해 주세요."
        else -> "처리하지 못했어요."
    }

    suspend fun reload() {
        val id = resolveStoreId()
        deals = api.closingDeals(accessToken, id)
        reservations = api.reservations(accessToken, id)
    }

    /** 요청 하나 보내고 목록 새로 불러오기. 안내 문구는 버튼 잠금을 푼 뒤에 띄움 */
    fun send(success: String?, onError: ((String) -> Unit)? = null, request: suspend (Long) -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            var notice: String? = null
            try {
                request(resolveStoreId())
                reload()
                notice = success
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                runCatching { reload() }
                val message = messageOf(error)
                if (message != null && onError != null) onError(message) else notice = message
            } finally {
                busy = false
            }
            notice?.let { snackbar.showSnackbar(it) }
        }
    }

    fun refresh() {
        scope.launch {
            loading = true
            val message = try {
                reload(); null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                messageOf(error)
            }
            loading = false
            message?.let { snackbar.showSnackbar(it) }
        }
    }

    LaunchedEffect(Unit) { refresh() }

    OwnerClosingDealScreen(
        deals = deals,
        reservations = reservations,
        loading = loading,
        busy = busy,
        snackbar = snackbar,
        onBack = onBack,
        onRefresh = ::refresh,
        onNew = { formError = null; creating = true },
        onStock = { deal, stock -> send(null) { api.setDealStock(accessToken, it, deal.id, stock) } },
        onCloseDeal = { deal -> send("'${deal.menuName}' 마감할인을 마감했어요.") { api.closeDeal(accessToken, it, deal.id) } },
        onPickUp = { r -> send("#${r.id} 수령 완료로 바꿨어요.") { api.pickUp(accessToken, it, r.id) } },
        onNoShow = { r -> send("#${r.id} 노쇼로 처리했어요. 재고가 다시 늘었어요.") { api.noShow(accessToken, it, r.id) } },
    )

    if (creating) {
        DealCreateSheet(
            menus = menus,
            busy = busy,
            serverError = formError,
            onDismiss = { creating = false },
            onSubmit = { draft ->
                formError = null
                send("마감할인을 올렸어요. 손님 앱에 바로 보여요.", onError = { formError = it }) {
                    api.createClosingDeal(accessToken, it, draft)
                    creating = false
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OwnerClosingDealScreen(
    deals: List<OwnerDeal>,
    reservations: List<OwnerReservation>,
    loading: Boolean,
    busy: Boolean,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onNew: () -> Unit,
    onStock: (OwnerDeal, Int) -> Unit,
    onCloseDeal: (OwnerDeal) -> Unit,
    onPickUp: (OwnerReservation) -> Unit,
    onNoShow: (OwnerReservation) -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }
    val waiting = reservations.count { it.status == OwnerReservationStatus.RESERVED }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Surface(color = Color.White) {
                Column(Modifier.statusBarsPadding()) {
                    Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) { Icon(OwnerIcons.ArrowBack, "사장님 홈으로") }
                        Text("마감할인 · 예약", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        TextButton(onClick = onRefresh, enabled = !loading && !busy) { Text("새로고침") }
                    }
                    TabRow(selectedTabIndex = tab, containerColor = Color.White) {
                        Tab(tab == 0, { tab = 0 }, text = { Text("오늘 마감할인 ${deals.count { it.status != OwnerDealStatus.CLOSED }}") })
                        Tab(tab == 1, { tab = 1 }, text = { Text(if (waiting > 0) "예약 · 수령 대기 $waiting" else "예약") })
                    }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        },
        floatingActionButton = {
            if (tab == 0) ExtendedFloatingActionButton(onClick = onNew, containerColor = MaterialTheme.colorScheme.primary, contentColor = Color.White) {
                Text("+ 마감할인 올리기", fontWeight = FontWeight.Bold)
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            if (loading) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
                return@Box
            }
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp).padding(top = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (tab == 0) {
                    Text("마감 시간에 남은 메뉴를 할인가로 올리면 근처 손님이 예약하고 가게에서 결제·수령해요.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    if (deals.isEmpty()) EmptyCard("오늘 올린 마감할인이 없어요.", "아래 '+ 마감할인 올리기'로 남은 메뉴를 알려 보세요.")
                    deals.forEach { deal -> DealCard(deal, busy, onStock, onCloseDeal) }
                } else {
                    Text("손님이 보여 주는 예약 번호(#)를 확인하고 수령 완료를 눌러 주세요. 수령 마감 30분이 지나면 자동으로 노쇼 처리돼요.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    if (reservations.isEmpty()) EmptyCard("오늘 들어온 예약이 없어요.", "손님이 예약하면 여기에 바로 보여요. 새로고침을 눌러 확인해 주세요.")
                    reservations.forEach { r -> ReservationCard(r, busy, onPickUp, onNoShow) }
                }
            }
        }
    }
}

@Composable
private fun EmptyCard(title: String, body: String) {
    WhiteCard {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun DealCard(deal: OwnerDeal, busy: Boolean, onStock: (OwnerDeal, Int) -> Unit, onClose: (OwnerDeal) -> Unit) {
    var confirmClose by remember { mutableStateOf(false) }
    val active = deal.status != OwnerDealStatus.CLOSED
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    WhiteCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(deal.menuName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            when (deal.status) {
                OwnerDealStatus.OPEN -> Badge(deal.status.label)
                OwnerDealStatus.SOLD_OUT -> Badge(deal.status.label, Color(0xFFB3261E), Color(0xFFFCEAEA))
                else -> Badge(deal.status.label, muted, MaterialTheme.colorScheme.surfaceVariant)
            }
        }
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
            if (deal.discountRate > 0) Text("${deal.discountRate}% ", color = Color(0xFFE5532D), fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(deal.salePrice.won(), fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("  ${deal.originalPrice.won()}", color = muted, textDecoration = TextDecoration.LineThrough, style = MaterialTheme.typography.bodySmall)
        }
        Text(
            (if (deal.status == OwnerDealStatus.SCHEDULED) "${deal.openAt.clock()}부터 노출 · " else "") + "수령 마감 ${deal.pickupEndAt.clock()}",
            color = muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp),
        )
        HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth()) {
            Stat("남은 수량", "${deal.stock}개", Modifier.weight(1f))
            Stat("수령 대기", "${deal.reservedQuantity}개", Modifier.weight(1f))
            Stat("수령 완료", "${deal.pickedUpQuantity}개", Modifier.weight(1f))
        }
        if (active) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("남은 수량", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { onStock(deal, deal.stock - 1) }, enabled = !busy && deal.stock > 0, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(40.dp)) { Text("−", fontSize = 18.sp) }
                Text("${deal.stock}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 14.dp))
                OutlinedButton(onClick = { onStock(deal, deal.stock + 1) }, enabled = !busy && deal.stock < 99, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(40.dp)) { Text("+", fontSize = 18.sp) }
            }
            TextButton(onClick = { confirmClose = true }, enabled = !busy, modifier = Modifier.align(Alignment.End)) {
                Text("조기 마감", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (confirmClose) AlertDialog(
        onDismissRequest = { confirmClose = false },
        title = { Text("마감할인을 마감할까요?") },
        text = { Text("손님 앱에서 더 이상 보이지 않아요. 이미 받은 예약은 그대로 수령할 수 있어요.") },
        confirmButton = { TextButton(onClick = { confirmClose = false; onClose(deal) }) { Text("마감하기") } },
        dismissButton = { TextButton(onClick = { confirmClose = false }) { Text("취소") } },
    )
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Text(value, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun ReservationCard(r: OwnerReservation, busy: Boolean, onPickUp: (OwnerReservation) -> Unit, onNoShow: (OwnerReservation) -> Unit) {
    var confirmNoShow by remember { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val waiting = r.status == OwnerReservationStatus.RESERVED
    WhiteCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("#${r.id}", style = MaterialTheme.typography.titleLarge, color = if (waiting) MaterialTheme.colorScheme.onPrimaryContainer else muted)
            Text("  ${r.nickname}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (waiting) Badge(r.status.label) else Badge(r.status.label, muted, MaterialTheme.colorScheme.surfaceVariant)
        }
        Text("${r.menuName} × ${r.quantity}", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 6.dp))
        Text("가게에서 받을 금액 ${r.totalPrice.won()}", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp))
        Text(
            "예약 ${r.reservedAt.clock()} · 수령 마감 ${r.pickupEndAt.clock()}" +
                (if (r.status == OwnerReservationStatus.PICKED_UP) " · 수령 ${r.pickedUpAt.clock()}" else ""),
            color = muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp),
        )
        if (waiting) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { confirmNoShow = true }, enabled = !busy, modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) { Text("노쇼", color = MaterialTheme.colorScheme.error) }
                Button(onClick = { onPickUp(r) }, enabled = !busy, modifier = Modifier.weight(2f)) { Text("수령 완료") }
            }
        }
    }
    if (confirmNoShow) AlertDialog(
        onDismissRequest = { confirmNoShow = false },
        title = { Text("#${r.id} 노쇼로 처리할까요?") },
        text = { Text("${r.nickname}님 예약이 노쇼로 바뀌고, ${r.quantity}개가 다시 재고로 돌아가요.") },
        confirmButton = { TextButton(onClick = { confirmNoShow = false; onNoShow(r) }) { Text("노쇼 처리") } },
        dismissButton = { TextButton(onClick = { confirmNoShow = false }) { Text("취소") } },
    )
}

/** 마감할인 올리기: 메뉴 · 할인가 · 수량 · 노출 시작 · 수령 마감 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DealCreateSheet(
    menus: List<MenuItem>,
    busy: Boolean,
    serverError: String?,
    onDismiss: () -> Unit,
    onSubmit: (OwnerDealDraft) -> Unit,
) {
    val choices = menus.filter { it.id.toLongOrNull() != null }
    var menuId by remember { mutableStateOf<String?>(null) }
    val menu = choices.firstOrNull { it.id == menuId }
    var sale by remember(menuId) { mutableStateOf("") }
    var stockText by remember { mutableStateOf("") }
    val stock = stockText.toIntOrNull()
    var openNow by remember { mutableStateOf(true) }
    var openText by remember { mutableStateOf("") }
    var endText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color.White) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 28.dp)) {
            Text("마감할인 올리기", style = MaterialTheme.typography.titleLarge)
            Text("결제는 앱에서 하지 않고, 손님이 가게에서 받을 때 해요.", color = muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))

            Label("메뉴")
            if (choices.isEmpty()) {
                Text("먼저 사장님 홈 > 메뉴 관리에서 메뉴를 등록해 주세요.", color = MaterialTheme.colorScheme.error)
            } else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                choices.forEach { item ->
                    FilterChip(selected = item.id == menuId, onClick = { menuId = item.id }, label = { Text("${item.name} · ${item.price.won()}") })
                }
            }

            Label("할인가")
            val salePrice = sale.toIntOrNull()
            OutlinedTextField(
                value = sale, onValueChange = { sale = it.filter(Char::isDigit).take(7) },
                enabled = menu != null,
                modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(12.dp),
                suffix = { Text("원") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                supportingText = {
                    if (menu != null && salePrice != null && salePrice < menu.price && menu.price > 0)
                        Text("정가 ${menu.price.won()} → ${(menu.price - salePrice) * 100 / menu.price}% 할인")
                    else if (menu != null) Text("정가 ${menu.price.won()}보다 낮게 정해 주세요.")
                },
            )

            Label("수량")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = { if (stock != null && stock > 1) stockText = (stock - 1).toString() },
                    enabled = stock != null && stock > 1,
                    contentPadding = PaddingValues(0.dp), modifier = Modifier.size(44.dp),
                ) { Text("−", fontSize = 18.sp) }
                OutlinedTextField(
                    value = stockText, onValueChange = { stockText = it.filter(Char::isDigit).take(2) },
                    modifier = Modifier.width(110.dp), singleLine = true, shape = RoundedCornerShape(12.dp),
                    placeholder = { Text("1~99") }, suffix = { Text("개") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                OutlinedButton(
                    onClick = { stockText = ((stock ?: 0) + 1).toString() },
                    enabled = stock == null || stock < 99,
                    contentPadding = PaddingValues(0.dp), modifier = Modifier.size(44.dp),
                ) { Text("+", fontSize = 18.sp) }
            }

            Label("노출 시작")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = openNow, onClick = { openNow = true }, label = { Text("지금 바로") })
                FilterChip(selected = !openNow, onClick = { openNow = false }, label = { Text("시간 정하기") })
                if (!openNow) OutlinedTextField(openText, { openText = it.take(5) }, Modifier.width(110.dp), singleLine = true,
                    placeholder = { Text("HH:MM") }, shape = RoundedCornerShape(12.dp))
            }

            Label("수령 마감")
            OutlinedTextField(
                endText, { endText = it.take(5) }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(12.dp),
                placeholder = { Text("HH:MM") },
                supportingText = { Text("HH:MM. 지금보다 이른 시각이면 내일로 잡혀요. 노출 시작부터 24시간 이내.") },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1L, 2L, 3L).forEach { h ->
                    AssistChip(enabled = openNow || nextClock(openText, OffsetDateTime.now(SeoulZone)) != null, onClick = {
                        val now = OffsetDateTime.now(SeoulZone)
                        val base = if (openNow) now else nextClock(openText, now) ?: return@AssistChip
                        endText = base.plusHours(h).format(hhmm)
                    }, label = { Text("+${h}시간") })
                }
            }

            (error ?: serverError)?.let {
                Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 12.dp))
            }
            Button(
                onClick = {
                    val current = OffsetDateTime.now(SeoulZone).truncatedTo(ChronoUnit.MINUTES)
                    val openAt = if (openNow) current else nextClock(openText, current)
                    val endAt = openAt?.let { nextClock(endText, it) }
                    val id = menu?.id?.toLongOrNull()
                    error = when {
                        id == null || menu == null -> "메뉴를 골라 주세요."
                        salePrice == null -> "할인가를 숫자로 입력해 주세요."
                        salePrice >= menu.price -> "할인가는 정가(${menu.price.won()})보다 낮아야 해요."
                        stock == null || stock !in 1..99 -> "수량을 1~99개로 입력해 주세요."
                        openAt == null -> "노출 시작 시각을 HH:MM 형식으로 입력해 주세요."
                        endAt == null -> "수령 마감 시각을 HH:MM 형식으로 입력해 주세요."
                        Duration.between(openAt, endAt) > Duration.ofHours(24) -> "수령 마감은 노출 시작부터 24시간 이내로 정해 주세요."
                        else -> null
                    }
                    if (error == null) onSubmit(OwnerDealDraft(id!!, salePrice!!, stock!!, openAt!!, endAt!!))
                },
                enabled = !busy && choices.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp).heightIn(min = 52.dp),
                shape = RoundedCornerShape(13.dp),
            ) { Text(if (busy) "올리는 중…" else "마감할인 올리기") }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
}
