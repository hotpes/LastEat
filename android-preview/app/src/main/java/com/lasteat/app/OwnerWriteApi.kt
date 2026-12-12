package com.lasteat.app

import com.lasteat.app.ui.owner.BusinessStatus
import com.lasteat.app.ui.owner.HoursDraft
import com.lasteat.app.ui.owner.LAST_EAT_API_ROOT
import com.lasteat.app.ui.owner.MenuDraft
import com.lasteat.app.ui.owner.NoticeDraft
import com.lasteat.app.ui.owner.OwnerReadException
import com.lasteat.app.ui.owner.ShopDraft
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * 사장님 화면 저장 요청 (API 명세 v0.3 '사장님').
 * 사장님 UI(OwnerScreen)가 내보내는 OwnerAction 을 서버 쓰기 API 로 보냅니다. 읽기는 OwnerReadApi 그대로.
 *
 *  가게 정보   PUT    /owner/stores/{id}
 *  영업시간    PUT    /owner/stores/{id}/hours
 *  영업 상태   PATCH  /owner/stores/{id}/business-status
 *  메뉴       POST/PUT/DELETE /owner/stores/{id}/menus[/{menuId}], PATCH .../sold-out
 *  할인 공지   POST/PUT/DELETE /owner/stores/{id}/benefits[/{benefitId}], PATCH .../published
 *  마감할인    GET/POST /owner/stores/{id}/closing-deals, PATCH .../stock, POST .../close
 *  예약       GET /owner/stores/{id}/reservations, POST .../pickup, POST .../no-show
 *  사진       POST /uploads/images (multipart)
 */
internal class OwnerWriteApi(private val apiRoot: String = LAST_EAT_API_ROOT) {

    /** 선택된 가게가 없으면 내 가게 목록의 첫 번째 */
    suspend fun firstStoreId(token: String): Long? {
        val stores = call("GET", "/owner/stores", token) as? JSONArray ?: return null
        return if (stores.length() == 0) null else stores.getJSONObject(0).getLong("id")
    }

    suspend fun saveShop(token: String, storeId: Long, draft: ShopDraft) {
        val body = JSONObject()
            .put("name", draft.name.trim())
            .put("address", draft.address.trim())
            .put("description", draft.introduction.trim())
            .put("phone", draft.phone.trim())
        // 서버에 올라간 사진 URL 만 대표 사진으로 보냄 (OwnerPhotos 에서 업로드한 URL)
        if (draft.photoUrl.startsWith("http")) body.put("mainImageUrl", draft.photoUrl)
        call("PUT", "/owner/stores/$storeId", token, body)
    }

    suspend fun saveHours(token: String, storeId: Long, draft: HoursDraft) {
        val days = JSONArray()
        draft.closedDays.sorted().forEach { day -> dayCodes.getOrNull(day - 1)?.let(days::put) } // 1=월 … 7=일
        val body = JSONObject().put("openTime", draft.opens).put("closeTime", draft.closes).put("closedDays", days)
        call("PUT", "/owner/stores/$storeId/hours", token, body)
    }

    suspend fun setStatus(token: String, storeId: Long, status: BusinessStatus) {
        call("PATCH", "/owner/stores/$storeId/business-status", token, JSONObject().put("status", status.name))
    }

    suspend fun saveMenu(token: String, storeId: Long, menuId: String?, draft: MenuDraft) {
        val body = JSONObject().put("name", draft.name.trim()).put("price", draft.price).put("description", draft.description.trim())
        if (draft.photoUrl.startsWith("http")) body.put("imageUrl", draft.photoUrl)
        if (menuId == null) call("POST", "/owner/stores/$storeId/menus", token, body)
        else call("PUT", "/owner/stores/$storeId/menus/$menuId", token, body)
    }

    suspend fun setSoldOut(token: String, storeId: Long, menuId: String, soldOut: Boolean) {
        call("PATCH", "/owner/stores/$storeId/menus/$menuId/sold-out", token, JSONObject().put("soldOut", soldOut))
    }

    suspend fun deleteMenu(token: String, storeId: Long, menuId: String) {
        call("DELETE", "/owner/stores/$storeId/menus/$menuId", token)
    }

    suspend fun saveNotice(token: String, storeId: Long, noticeId: String?, draft: NoticeDraft) {
        val body = JSONObject().put("title", draft.headline.trim()).put("content", draft.condition.trim()).put("periodText", draft.periodText.trim())
        if (noticeId == null) call("POST", "/owner/stores/$storeId/benefits", token, body)
        else call("PUT", "/owner/stores/$storeId/benefits/$noticeId", token, body)
    }

    suspend fun setPublished(token: String, storeId: Long, noticeId: String, published: Boolean) {
        call("PATCH", "/owner/stores/$storeId/benefits/$noticeId/published", token, JSONObject().put("published", published))
    }

    suspend fun deleteNotice(token: String, storeId: Long, noticeId: String) {
        call("DELETE", "/owner/stores/$storeId/benefits/$noticeId", token)
    }

    // ── 마감할인·예약 (사장님) ─────────────────────────────

    /** 오늘 마감할인 목록 (노출 시작 순) */
    suspend fun closingDeals(token: String, storeId: Long): List<OwnerDeal> {
        val list = call("GET", "/owner/stores/$storeId/closing-deals", token) as? JSONArray ?: return emptyList()
        return List(list.length()) { list.getJSONObject(it).toOwnerDeal() }
    }

    suspend fun createClosingDeal(token: String, storeId: Long, draft: OwnerDealDraft): OwnerDeal {
        val body = JSONObject()
            .put("menuId", draft.menuId)
            .put("salePrice", draft.salePrice)
            .put("stock", draft.stock)
            .put("openAt", draft.openAt.format(isoMinutes))
            .put("pickupEndAt", draft.pickupEndAt.format(isoMinutes))
        return (call("POST", "/owner/stores/$storeId/closing-deals", token, body) as JSONObject).toOwnerDeal()
    }

    suspend fun setDealStock(token: String, storeId: Long, dealId: Long, stock: Int) {
        call("PATCH", "/owner/stores/$storeId/closing-deals/$dealId/stock", token, JSONObject().put("stock", stock))
    }

    suspend fun closeDeal(token: String, storeId: Long, dealId: Long) {
        call("POST", "/owner/stores/$storeId/closing-deals/$dealId/close", token)
    }

    /** 오늘 예약 목록 (수령 대기 먼저) */
    suspend fun reservations(token: String, storeId: Long): List<OwnerReservation> {
        val page = call("GET", "/owner/stores/$storeId/reservations?size=100", token) as? JSONObject ?: return emptyList()
        val content = page.optJSONArray("content") ?: return emptyList()
        return List(content.length()) { content.getJSONObject(it).toOwnerReservation() }
    }

    suspend fun pickUp(token: String, storeId: Long, reservationId: Long) {
        call("POST", "/owner/stores/$storeId/reservations/$reservationId/pickup", token)
    }

    suspend fun noShow(token: String, storeId: Long, reservationId: Long) {
        call("POST", "/owner/stores/$storeId/reservations/$reservationId/no-show", token)
    }

    // ── 사진 업로드 ─────────────────────────────

    /**
     * POST /uploads/images (multipart). 받은 URL 을 가게 대표 사진·메뉴 사진에 담아 저장합니다.
     * purpose: STORE 또는 MENU
     */
    suspend fun uploadImage(token: String, bytes: ByteArray, purpose: String): String = withContext(Dispatchers.IO) {
        val boundary = "LastEat" + System.currentTimeMillis()
        val head = buildString {
            append("--").append(boundary).append("\r\n")
            append("Content-Disposition: form-data; name=\"purpose\"\r\n\r\n")
            append(purpose).append("\r\n")
            append("--").append(boundary).append("\r\n")
            append("Content-Disposition: form-data; name=\"file\"; filename=\"photo.jpg\"\r\n")
            append("Content-Type: image/jpeg\r\n\r\n")
        }.toByteArray(Charsets.UTF_8)
        val tail = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        val connection = URI(apiRoot.trimEnd('/') + "/uploads/images").toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10_000
            connection.readTimeout = 30_000
            connection.doOutput = true
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("ngrok-skip-browser-warning", "true")
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            connection.setFixedLengthStreamingMode(head.size + bytes.size + tail.size)
            connection.outputStream.use { out -> out.write(head); out.write(bytes); out.write(tail) }
            val status = connection.responseCode
            val text = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val envelope = runCatching { JSONObject(text) }.getOrNull()
            if (status !in 200..299 || envelope?.optBoolean("success", true) == false) {
                val error = envelope?.optJSONObject("error")
                val code = error?.optString("code")?.ifBlank { null }
                throw OwnerReadException(
                    statusCode = status,
                    errorCode = code,
                    message = when (code) {
                        "FILE_TOO_LARGE" -> "사진이 너무 커요. 10MB 이하로 골라 주세요."
                        "INVALID_FILE" -> "jpg·png·webp 사진만 올릴 수 있어요."
                        else -> error?.optString("message")?.ifBlank { null } ?: "사진을 올리지 못했어요 (HTTP $status)."
                    },
                )
            }
            envelope?.optJSONObject("data")?.optString("url")?.ifBlank { null }
                ?: throw IOException("Upload response has no url")
        } finally {
            connection.disconnect()
        }
    }

    /** 공통 요청. 실패하면 서버의 error.message 를 담은 OwnerReadException */
    private suspend fun call(method: String, path: String, token: String, body: JSONObject? = null): Any? =
        withContext(Dispatchers.IO) {
            val connection = URI(apiRoot.trimEnd('/') + path).toURL().openConnection() as HttpURLConnection
            try {
                // 안드로이드의 HttpURLConnection 은 PATCH 를 지원합니다. 혹시 막히는 기기면 우회 헤더로 보냄
                try {
                    connection.requestMethod = method
                } catch (_: java.net.ProtocolException) {
                    connection.requestMethod = "POST"
                    connection.setRequestProperty("X-HTTP-Method-Override", method)
                }
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 10_000
                connection.readTimeout = 15_000
                connection.useCaches = false
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("Authorization", "Bearer $token")
                connection.setRequestProperty("ngrok-skip-browser-warning", "true")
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
                    throw OwnerReadException(
                        statusCode = status,
                        errorCode = error?.optString("code")?.ifBlank { null },
                        message = error?.optString("message")?.ifBlank { null } ?: "저장하지 못했어요 (HTTP $status).",
                    )
                }
                val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                if (text.isBlank()) return@withContext null
                val envelope = JSONObject(text)
                if (!envelope.optBoolean("success", true)) {
                    val error = envelope.optJSONObject("error")
                    throw OwnerReadException(status, error?.optString("code"), error?.optString("message") ?: "저장하지 못했어요.")
                }
                if (envelope.isNull("data")) null else envelope.get("data")
            } catch (error: JSONException) {
                throw IOException("Invalid server response", error)
            } finally {
                connection.disconnect()
            }
        }

    private companion object {
        val dayCodes = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")
        val isoMinutes: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX")
    }
}
