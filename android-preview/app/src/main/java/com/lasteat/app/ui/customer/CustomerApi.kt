package com.lasteat.app.ui.customer

import com.lasteat.app.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.time.OffsetDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * 손님 화면이 로그인 토큰을 얻는 방법. AppRoot 가 OwnerSessionViewModel 로 채워 줍니다.
 * token(): 지금 토큰 (로그인 안 했으면 null) / refresh(): 만료됐을 때 새 토큰 (실패하면 null)
 */
interface CustomerAuth {
    suspend fun token(): String?
    suspend fun refresh(): String?
}

/** 서버가 준 에러 (API 명세 'B. 에러 코드') */
internal class CustomerApiException(val status: Int, val code: String?, message: String) : IOException(message)

/**
 * 손님 화면 서버 연결 (API 명세 v0.3)
 *  마감할인   GET /closing-deals, GET /closing-deals/{id}
 *  예약       POST /closing-deals/{id}/reservations, GET /members/me/reservations,
 *             GET /reservations/{id}, POST /reservations/{id}/cancel
 *  저장       POST·DELETE /stores/{id}/bookmark, GET /members/me/bookmarks
 *  내 정보    GET /members/me
 * 가게·할인 공지 목록은 NearbyStoreApi(김우중) 가 맡습니다.
 */
internal class CustomerApi(
    private val auth: CustomerAuth? = null,
    private val apiRoot: String = BuildConfig.CUSTOMER_API_ROOT,
) {
    // ── 마감할인 ─────────────────────────────
    suspend fun closingDeals(lat: Double, lng: Double): List<ClosingDeal> {
        val data = call("GET", "/closing-deals?lat=$lat&lng=$lng&radius=3000&size=50", needsLogin = false) as JSONObject
        return data.getJSONArray("content").objects { it.toDeal() }
    }

    suspend fun closingDeal(id: Long): ClosingDeal =
        (call("GET", "/closing-deals/$id", needsLogin = false, optionalLogin = true) as JSONObject).toDeal()

    // ── 예약 ─────────────────────────────
    suspend fun reserve(dealId: Long, quantity: Int): Reservation =
        (call("POST", "/closing-deals/$dealId/reservations", JSONObject().put("quantity", quantity)) as JSONObject).toReservation(dealId)

    suspend fun myReservations(): List<Reservation> {
        val data = call("GET", "/members/me/reservations?size=50") as JSONObject
        return data.getJSONArray("content").objects { it.toReservation(null) }
    }

    suspend fun cancelReservation(id: Long): Reservation =
        (call("POST", "/reservations/$id/cancel", JSONObject()) as JSONObject).toReservation(null)

    // ── 저장 ─────────────────────────────
    suspend fun bookmarkIds(): List<String> {
        val data = call("GET", "/members/me/bookmarks?size=100") as JSONObject
        return data.getJSONArray("content").objects { it.getLong("id").toString() }
    }

    suspend fun setBookmark(storeId: String, saved: Boolean) {
        call(if (saved) "POST" else "DELETE", "/stores/${enc(storeId)}/bookmark")
    }

    // ── 내 정보 ─────────────────────────────
    suspend fun nickname(): String? =
        (call("GET", "/members/me") as? JSONObject)?.optString("nickname")?.takeIf { it.isNotBlank() }

    /** 회원 탈퇴 DELETE /members/me */
    suspend fun withdraw() {
        call("DELETE", "/members/me")
    }

    // ─────────────────────────────────────────────────────────────
    /**
     * needsLogin: 토큰이 없으면 실패 / optionalLogin: 토큰이 있으면 붙여 보냄 (상세의 myReservationId)
     * 401 이면 토큰을 한 번 새로 받아 다시 시도합니다.
     */
    private suspend fun call(
        method: String,
        path: String,
        body: JSONObject? = null,
        needsLogin: Boolean = true,
        optionalLogin: Boolean = false,
    ): Any? {
        val token = if (needsLogin || optionalLogin) auth?.token() else null
        if (needsLogin && token == null) throw CustomerApiException(401, "UNAUTHORIZED", "로그인이 필요해요.")
        return try {
            send(method, path, body, token)
        } catch (error: CustomerApiException) {
            if (error.status != 401 || token == null) throw error
            val renewed = auth?.refresh() ?: throw CustomerApiException(401, "UNAUTHORIZED", "로그인이 만료됐어요. 다시 로그인해 주세요.")
            send(method, path, body, renewed)
        }
    }

    private suspend fun send(method: String, path: String, body: JSONObject?, token: String?): Any? = withContext(Dispatchers.IO) {
        val connection = URI(apiRoot.trimEnd('/') + path).toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("ngrok-skip-browser-warning", "true")
            if (token != null) connection.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                val bytes = body.toString().toByteArray(Charsets.UTF_8)
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            val status = connection.responseCode
            if (status !in 200..299) {
                val text = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                val error = text?.let { runCatching { JSONObject(it).optJSONObject("error") }.getOrNull() }
                throw CustomerApiException(status, error?.optString("code")?.ifBlank { null },
                    error?.optString("message")?.ifBlank { null } ?: "요청을 처리하지 못했어요 (HTTP $status).")
            }
            val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (text.isBlank()) return@withContext null
            val envelope = JSONObject(text)
            if (envelope.isNull("data")) null else envelope.get("data")
        } catch (error: JSONException) {
            throw IOException("Invalid server response", error)
        } finally {
            connection.disconnect()
        }
    }

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")
}

// ─────────────────────────────────────────────────────────────
// 응답 → 화면 모델
// ─────────────────────────────────────────────────────────────
private val categoryNames = mapOf("KOREAN" to "한식", "WESTERN" to "양식", "JAPANESE" to "일식",
    "CHINESE" to "중식", "CAFE" to "카페", "BAKERY" to "베이커리", "ETC" to "기타")

/** 메뉴 사진이 없을 때 쓰는 업종별 기본 사진 */
private fun photoFor(category: String) = when (category) {
    "CAFE", "BAKERY" -> "3d73b.png"
    "WESTERN" -> "b9da0.png"
    "CHINESE", "JAPANESE" -> "a3f8d.png"
    else -> "291ae.png"
}

private fun String.epochMillis(): Long = OffsetDateTime.parse(this).toInstant().toEpochMilli()

private fun JSONObject.text(key: String): String = if (isNull(key)) "" else optString(key)

private fun JSONObject.toDeal(): ClosingDeal {
    val menu = getJSONObject("menu")
    val store = getJSONObject("store")
    val category = store.text("category")
    return ClosingDeal(
        id = getLong("id"),
        storeId = store.getLong("id").toString(),
        storeName = store.getString("name"),
        storeAddress = store.text("address"),
        storePhone = store.text("phone"),
        category = categoryNames[category] ?: "기타",
        distance = if (store.isNull("distance")) 0 else store.getInt("distance"),
        menuName = menu.getString("name"),
        menuDescription = menu.text("description"),
        photo = menu.text("imageUrl").takeIf { it.startsWith("http") } ?: photoFor(category),
        originalPrice = getInt("originalPrice"),
        salePrice = getInt("salePrice"),
        stock = getInt("stock"),
        pickupEndAt = getString("pickupEndAt").epochMillis(),
        myReservationId = if (isNull("myReservationId")) null else optLong("myReservationId"),
    )
}

private fun JSONObject.toReservation(fallbackDealId: Long?): Reservation {
    val deal = getJSONObject("closingDeal")
    val store = getJSONObject("store")
    return Reservation(
        id = getLong("id"),
        dealId = deal.optLong("id", fallbackDealId ?: 0L),
        menuName = deal.getString("menuName"),
        salePrice = deal.getInt("salePrice"),
        quantity = getInt("quantity"),
        reservedAt = getString("reservedAt").epochMillis(),
        pickupEndAt = getString("pickupEndAt").epochMillis(),
        status = runCatching { ReservationStatus.valueOf(getString("status")) }.getOrDefault(ReservationStatus.RESERVED),
        storeName = store.getString("name"),
        storeAddress = store.text("address"),
        storePhone = store.text("phone"),
        pickedUpAt = if (isNull("pickedUpAt")) null else getString("pickedUpAt").epochMillis(),
    )
}

private inline fun <T> JSONArray.objects(transform: (JSONObject) -> T): List<T> =
    List(length()) { index -> transform(getJSONObject(index)) }
