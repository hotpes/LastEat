package com.lasteat.app.ui.customer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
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
    val myReservationId: Long? = null, // 상세 응답: 내가 이 마감할인을 예약 중이면 예약 ID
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
    CLOSING_DEAL_NOT_FOUND("이미 끝났거나 없는 마감할인이에요."),
    RESERVATION_BUSY("예약이 몰리고 있어요. 잠시 후 다시 시도해 주세요."),
    NEED_LOGIN("로그인이 필요해요."),
    NETWORK("서버에 연결하지 못했어요. 잠시 후 다시 시도해 주세요."),
}

internal sealed interface ReserveResult {
    data class Success(val reservation: Reservation) : ReserveResult
    data class Failure(val error: ReserveError) : ReserveResult
}

/**
 * 마감할인·예약 저장소.
 * api 가 있으면 서버(/closing-deals, /reservations)를 쓰고, 서버에 연결하지 못하면 아래 시연 데이터를 씁니다.
 * 화면은 deals·reservations 목록만 보고 그리므로, 서버 결과로 목록을 바꾸면 화면이 따라 바뀝니다.
 */
internal object ClosingDealRepository {
    /** CustomerPreviewApp 이 넣어 줌. null 이면 시연 데이터만 */
    var api: CustomerApi? = null

    /** 지금 보이는 데이터가 시연 데이터인지 (서버에 연결 못 했을 때 true) */
    var usingSamples by androidx.compose.runtime.mutableStateOf(true)
        private set
    var loading by androidx.compose.runtime.mutableStateOf(false)
        private set
    const val MaxQuantity = 5
    private const val Minute = 60_000L

    private val start = System.currentTimeMillis()
    private var nextReservationId = 106L

    // 숭실대 앞 시연 가게(김우중 님 StoreCatalog 와 같은 id·이름·주소). 2번은 지도 마커의 마감할인과 같은 데이터
    val deals = mutableStateListOf(
        ClosingDeal(2, "103", "바다해물칼국수", "서울 동작구 상도로62길 45", "", "한식", 36,
            "[테스트] 칼국수", "멸치와 해물로 우린 육수에 매일 뽑는 생면. 마감 전 남은 분량이에요.",
            "291ae.png", 9000, 5000, 3, start + 90 * Minute),
        ClosingDeal(5, "101", "불타는소금구이 상도동점", "서울 동작구 상도로58길 2", "", "한식", 25,
            "[테스트] 소금구이 도시락", "남은 고기로 만든 도시락이에요. 밥과 반찬이 함께 나가요.",
            "a333f.png", 12000, 7900, 4, start + 60 * Minute),
        ClosingDeal(6, "102", "자월당", "서울 동작구 상도로62길 37", "", "양식", 28,
            "[테스트] 크림 파스타", "오늘 준비한 소스로 만든 크림 파스타 1인분이에요.",
            "b9da0.png", 13000, 8000, 2, start + 120 * Minute),
        ClosingDeal(7, "104", "가야성", "서울 동작구 상도로62길 33", "", "중식", 48,
            "[테스트] 짜장 세트", "짜장면과 군만두 4개. 오늘 분량이 모두 나갔어요.",
            "a3f8d.png", 10000, 6000, 0, start + 40 * Minute),
    )

    val reservations = mutableStateListOf(
        // 지난 예약 예시 (어제 수령 완료)
        Reservation(105, 40, "[테스트] 소금구이 정식", 8000, 1, start - 26 * 60 * Minute, start - 24 * 60 * Minute,
            ReservationStatus.PICKED_UP, "불타는소금구이 상도동점", "서울 동작구 상도로58길 2", "",
            pickedUpAt = start - 25 * 60 * Minute),
    )

    // ── 서버 ─────────────────────────────
    /** 주변 마감할인 목록. 실패하면 시연 데이터 유지 */
    suspend fun refreshDeals(lat: Double, lng: Double) {
        val server = api ?: return
        loading = true
        try {
            val list = server.closingDeals(lat, lng)
            deals.clear(); deals.addAll(list)
            usingSamples = false
        } catch (_: java.io.IOException) {
            // 서버 연결 실패: 시연 데이터 그대로
        } finally {
            loading = false
        }
    }

    /** 상세를 열 때 최신 재고·내 예약 여부를 다시 받아 목록에 반영 */
    suspend fun refreshDeal(id: Long) {
        val server = api ?: return
        if (usingSamples) return
        try {
            val fresh = server.closingDeal(id)
            val i = deals.indexOfFirst { it.id == id }
            if (i >= 0) deals[i] = fresh else deals.add(fresh)
        } catch (error: CustomerApiException) {
            if (error.code == "CLOSING_DEAL_NOT_FOUND") deals.removeAll { it.id == id }
        } catch (_: java.io.IOException) {
        }
    }

    /** 내 예약 목록 (로그인했을 때) */
    suspend fun refreshReservations() {
        val server = api ?: return
        if (usingSamples) return
        try {
            val list = server.myReservations()
            reservations.clear(); reservations.addAll(list)
        } catch (_: java.io.IOException) {
        }
    }

    /** 예약하기: 서버 모드면 서버로, 아니면 시연 데이터로 */
    suspend fun reserveAsync(dealId: Long, quantity: Int): ReserveResult {
        val server = api
        if (server == null || usingSamples) return reserve(dealId, quantity)
        if (quantity !in 1..MaxQuantity) return ReserveResult.Failure(ReserveError.INVALID_QUANTITY)
        return try {
            val reservation = server.reserve(dealId, quantity)
            reservations.removeAll { it.id == reservation.id }
            reservations.add(0, reservation)
            refreshDeal(dealId) // 줄어든 재고 반영
            ReserveResult.Success(reservation)
        } catch (error: CustomerApiException) {
            if (error.code == "OUT_OF_STOCK") refreshDeal(dealId)
            ReserveResult.Failure(
                when (error.code) {
                    "CLOSING_DEAL_NOT_OPEN" -> ReserveError.CLOSING_DEAL_NOT_OPEN
                    "CLOSING_DEAL_NOT_FOUND" -> ReserveError.CLOSING_DEAL_NOT_FOUND
                    "OUT_OF_STOCK" -> ReserveError.OUT_OF_STOCK
                    "ALREADY_RESERVED" -> ReserveError.ALREADY_RESERVED
                    "RESERVATION_BUSY" -> ReserveError.RESERVATION_BUSY
                    "UNAUTHORIZED", "INVALID_TOKEN", "EXPIRED_TOKEN" -> ReserveError.NEED_LOGIN
                    "INVALID_INPUT" -> ReserveError.INVALID_QUANTITY
                    else -> ReserveError.NETWORK
                },
            )
        } catch (_: java.io.IOException) {
            ReserveResult.Failure(ReserveError.NETWORK)
        }
    }

    /** 예약 취소: 성공하면 true */
    suspend fun cancelAsync(reservationId: Long): Boolean {
        val server = api
        if (server == null || usingSamples) return cancel(reservationId)
        return try {
            val updated = server.cancelReservation(reservationId)
            replaceReservation(updated)
            refreshDeal(updated.dealId) // 돌아온 재고 반영
            true
        } catch (_: java.io.IOException) {
            false
        }
    }

    /** 로그아웃·처음 화면 다시 보기 때 내 예약 비우기 */
    fun clearReservations() {
        if (!usingSamples) reservations.clear()
    }

    // ── 공통 ─────────────────────────────
    fun deal(id: Long): ClosingDeal? = deals.firstOrNull { it.id == id }
    fun reservation(id: Long): Reservation? = reservations.firstOrNull { it.id == id }

    /** 이 마감할인에 RESERVED 상태 예약이 있으면 그 예약 (API: myReservationId) */
    fun myReservationFor(dealId: Long): Reservation? =
        reservations.firstOrNull { it.dealId == dealId && it.status == ReservationStatus.RESERVED }
            ?: deal(dealId)?.myReservationId?.let { id -> reservations.firstOrNull { it.id == id } }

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
