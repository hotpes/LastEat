package com.lasteat.app.ui.customer

import androidx.compose.runtime.mutableStateListOf
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 마감할인 · 예약 (API 명세 v0.3 '마감할인·예약')
 *
 * 흐름: 사장님이 남은 메뉴를 할인가로 올림 → 손님이 앱에서 예약 → 수령 마감 전까지 가게에서 받고 결제
 * 결제는 앱에서 하지 않습니다. 예약 화면을 가게에 보여 주면 사장님이 수령 완료 처리를 합니다.
 *
 * 모델 필드는 API 응답과 같은 이름으로 맞췄습니다.
 *  - 마감할인: GET /closing-deals, GET /closing-deals/{dealId}
 *  - 예약:     POST /closing-deals/{dealId}/reservations, GET /members/me/reservations,
 *              GET /reservations/{id}, POST /reservations/{id}/cancel
 */

/** 마감할인 상태 — 손님에게는 OPEN, SOLD_OUT 만 보입니다 */
internal enum class DealStatus(val label: String) { OPEN("예약 가능"), SOLD_OUT("품절"), CLOSED("마감") }

/** 예약 상태 */
internal enum class ReservationStatus(val label: String) {
    RESERVED("수령 대기"), PICKED_UP("수령 완료"), CANCELED("취소"), NO_SHOW("노쇼"),
}

internal data class ClosingDeal(
    val id: Long,
    val storeId: String,          // PreviewRestaurant.id (API: store.id)
    val storeName: String,
    val storeAddress: String,
    val storePhone: String,
    val category: String,
    val distance: Int,            // m
    val menuName: String,
    val menuDescription: String,
    val photo: String,            // 샘플 사진 파일 (API: menu.imageUrl)
    val originalPrice: Int,
    val salePrice: Int,
    val stock: Int,               // 지금 예약할 수 있는 남은 수량
    val pickupEndAt: Long,        // 수령 마감 (epoch millis)
) {
    /** API 와 같은 계산: (정가 - 할인가) / 정가 를 % 정수로 내림 */
    val discountRate: Int get() = ((originalPrice - salePrice) * 100) / originalPrice

    fun status(now: Long = System.currentTimeMillis()): DealStatus = when {
        now >= pickupEndAt -> DealStatus.CLOSED
        stock <= 0 -> DealStatus.SOLD_OUT
        else -> DealStatus.OPEN
    }
}

internal data class Reservation(
    val id: Long,
    val dealId: Long,
    val menuName: String,
    val salePrice: Int,
    val quantity: Int,
    val reservedAt: Long,
    val pickupEndAt: Long,
    val status: ReservationStatus,
    val storeName: String,
    val storeAddress: String,
    val storePhone: String,
    val pickedUpAt: Long? = null,
) {
    /** 가게에서 결제할 금액 (예약 당시 할인가 기준) */
    val totalPrice: Int get() = salePrice * quantity

    fun cancelable(now: Long = System.currentTimeMillis()) = status == ReservationStatus.RESERVED && now < pickupEndAt
}

/** 예약 실패 사유 — API 에러 코드와 같은 이름 */
internal enum class ReserveError(val message: String) {
    CLOSING_DEAL_NOT_OPEN("지금은 예약할 수 없는 마감할인이에요."),
    OUT_OF_STOCK("남은 수량이 부족해요. 수량을 다시 골라 주세요."),
    ALREADY_RESERVED("이미 예약한 마감할인이에요. 수량을 바꾸려면 취소 후 다시 예약해 주세요."),
    INVALID_QUANTITY("1~5개까지 예약할 수 있어요."),
}

internal sealed interface ReserveResult {
    data class Success(val reservation: Reservation) : ReserveResult
    data class Failure(val error: ReserveError) : ReserveResult
}

/**
 * 시연용 저장소 (앱 실행 동안 유지).
 * 서버 연동 시 같은 함수 이름으로 API 를 부르는 클래스로 바꾸면 화면 코드는 그대로 둘 수 있습니다.
 */
internal object ClosingDealRepository {
    const val MaxQuantity = 5
    private const val Minute = 60_000L

    private val start = System.currentTimeMillis()
    private var nextReservationId = 106L

    val deals = mutableStateListOf(
        ClosingDeal(41, "ongi", "연남 온기", "서울 마포구 동교로38길 12, 1층", "02-332-0428", "한식", 240,
            "연어 아보카도 덮밥", "오늘 아침 손질한 연어와 아보카도를 올린 덮밥이에요. 밥 양은 보통 기준이에요.",
            "a333f.png", 15000, 9000, 3, start + 90 * Minute),
        ClosingDeal(42, "sodam", "소담국수", "서울 마포구 연희로 21, 1층", "02-324-7711", "한식", 410,
            "비빔국수 + 주먹밥 세트", "매일 뽑는 생면에 새콤달콤 양념을 비벼 드세요. 주먹밥 1개가 함께 나가요.",
            "291ae.png", 11000, 7000, 5, start + 60 * Minute),
        ClosingDeal(43, "green", "초록식탁", "서울 마포구 동교로 251, 2층", "02-338-1520", "양식", 180,
            "시저 샐러드 (L)", "로메인, 베이컨, 수제 크루통과 시저 드레싱. 드레싱은 따로 담아 드려요.",
            "b9da0.png", 12000, 8400, 2, start + 120 * Minute),
        ClosingDeal(44, "gyeol", "카페 결", "서울 마포구 성미산로 190, 1층", "02-325-0186", "카페", 320,
            "오늘의 케이크 2조각", "그날 만든 케이크 중 2조각을 골라 담아 드려요.",
            "3d73b.png", 13000, 6500, 0, start + 40 * Minute),
    )

    val reservations = mutableStateListOf(
        // 지난 예약 예시 (어제 수령 완료)
        Reservation(105, 40, "솥밥 정식", 8000, 1, start - 26 * 60 * Minute, start - 24 * 60 * Minute,
            ReservationStatus.PICKED_UP, "연남 온기", "서울 마포구 동교로38길 12, 1층", "02-332-0428",
            pickedUpAt = start - 25 * 60 * Minute),
    )

    fun deal(id: Long): ClosingDeal? = deals.firstOrNull { it.id == id }
    fun reservation(id: Long): Reservation? = reservations.firstOrNull { it.id == id }

    /** 이 마감할인에 RESERVED 상태 예약이 있으면 그 예약 (API: myReservationId) */
    fun myReservationFor(dealId: Long): Reservation? =
        reservations.firstOrNull { it.dealId == dealId && it.status == ReservationStatus.RESERVED }

    /** POST /closing-deals/{dealId}/reservations */
    fun reserve(dealId: Long, quantity: Int): ReserveResult {
        val deal = deal(dealId) ?: return ReserveResult.Failure(ReserveError.CLOSING_DEAL_NOT_OPEN)
        val now = System.currentTimeMillis()
        return when {
            quantity !in 1..MaxQuantity -> ReserveResult.Failure(ReserveError.INVALID_QUANTITY)
            deal.status(now) == DealStatus.CLOSED -> ReserveResult.Failure(ReserveError.CLOSING_DEAL_NOT_OPEN)
            myReservationFor(dealId) != null -> ReserveResult.Failure(ReserveError.ALREADY_RESERVED)
            quantity > deal.stock -> ReserveResult.Failure(ReserveError.OUT_OF_STOCK)
            else -> {
                replaceDeal(deal.copy(stock = deal.stock - quantity))
                val reservation = Reservation(
                    nextReservationId++, deal.id, deal.menuName, deal.salePrice, quantity, now, deal.pickupEndAt,
                    ReservationStatus.RESERVED, deal.storeName, deal.storeAddress, deal.storePhone,
                )
                reservations.add(0, reservation)
                ReserveResult.Success(reservation)
            }
        }
    }

    /** POST /reservations/{id}/cancel — 취소하면 재고 복구 */
    fun cancel(reservationId: Long): Boolean {
        val reservation = reservation(reservationId) ?: return false
        if (!reservation.cancelable()) return false
        replaceReservation(reservation.copy(status = ReservationStatus.CANCELED))
        deal(reservation.dealId)?.let { replaceDeal(it.copy(stock = it.stock + reservation.quantity)) }
        return true
    }

    private fun replaceDeal(deal: ClosingDeal) {
        val i = deals.indexOfFirst { it.id == deal.id }
        if (i >= 0) deals[i] = deal
    }

    private fun replaceReservation(reservation: Reservation) {
        val i = reservations.indexOfFirst { it.id == reservation.id }
        if (i >= 0) reservations[i] = reservation
    }
}

// ─────────────────────────────────────────────────────────────
// 표시 형식
// ─────────────────────────────────────────────────────────────
internal fun Int.wonText(): String = String.format(Locale.KOREA, "%,d원", this)

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.KOREA)
private val dateTimeFormat = DateTimeFormatter.ofPattern("M월 d일 HH:mm", Locale.KOREA)

internal fun Long.clockText(): String = timeFormat.format(Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()))
internal fun Long.dateTimeText(): String = dateTimeFormat.format(Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()))

/** "1시간 12분 남음" / "곧 마감" / "마감" */
internal fun remainingText(until: Long, now: Long = System.currentTimeMillis()): String {
    val minutes = (until - now) / 60_000
    return when {
        minutes <= 0 -> "마감"
        minutes < 10 -> "곧 마감"
        minutes < 60 -> "${minutes}분 남음"
        else -> "${minutes / 60}시간 ${minutes % 60}분 남음"
    }
}
