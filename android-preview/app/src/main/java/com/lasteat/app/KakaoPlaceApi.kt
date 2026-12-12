package com.lasteat.app

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

internal data class KakaoPlace(
    val id: String,
    val name: String,
    val address: String,
    val phone: String,
    val categoryName: String,
    val lat: Double,
    val lng: Double,
)

/** 동네 검색 결과 한 줄 */
internal data class KakaoArea(val name: String, val region: String, val lat: Double, val lng: Double)

internal enum class StoreCategory(val title: String) {
    KOREAN("한식"), WESTERN("양식"), JAPANESE("일식"), CHINESE("중식"),
    CAFE("카페"), BAKERY("베이커리"), ETC("기타");

    companion object {
        fun fromPlace(category: String): StoreCategory? = when {
            "제과" in category || "베이커리" in category -> BAKERY
            "카페" in category || "커피" in category -> CAFE
            "한식" in category -> KOREAN
            "양식" in category -> WESTERN
            "일식" in category -> JAPANESE
            "중식" in category -> CHINESE
            "음식점" in category -> ETC
            else -> null
        }
    }
}

internal data class SelectedStore(
    val place: KakaoPlace,
    val storeName: String = place.name,
    val category: StoreCategory? = StoreCategory.fromPlace(place.categoryName),
) {
    fun validationError(): String? = when {
        storeName.isBlank() || storeName.trim().length > 30 -> "가게 이름을 1~30자로 입력해 주세요."
        category == null -> "가게 카테고리를 선택해 주세요."
        place.address.isBlank() -> "가게 주소를 입력해 주세요."
        !place.lat.isFinite() || place.lat !in -90.0..90.0 ||
            !place.lng.isFinite() || place.lng !in -180.0..180.0 -> "가게 위치를 다시 선택해 주세요."
        else -> null
    }
}

internal data class OwnerRegistrationDraft(
    val store: SelectedStore,
    val certificate: BusinessCertificateInfo,
)

internal class KakaoSearchException(val status: Int) : IOException()

internal class KakaoPlaceApi(
    private val apiKey: String = BuildConfig.KAKAO_REST_API_KEY,
    private val apiRoot: String = "https://dapi.kakao.com",
) {
    suspend fun search(query: String, lat: Double? = null, lng: Double? = null): List<KakaoPlace> =
        withContext(Dispatchers.IO) {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val near = if (lat != null && lng != null) "&x=$lng&y=$lat&sort=distance" else ""
            try {
                val json = get("/v2/local/search/keyword.json?query=$encoded&size=15$near")
                val documents = json.getJSONArray("documents")
                List(documents.length()) { index ->
                    val item = documents.getJSONObject(index)
                    KakaoPlace(
                        id = item.getString("id"),
                        name = item.getString("place_name"),
                        address = item.optString("road_address_name").ifBlank { item.getString("address_name") },
                        phone = item.optString("phone"),
                        categoryName = item.getString("category_name"),
                        lat = item.getString("y").toDouble(),
                        lng = item.getString("x").toDouble(),
                    )
                }
            } catch (error: JSONException) {
                throw IOException("Invalid Kakao place response", error)
            } catch (error: NumberFormatException) {
                throw IOException("Invalid Kakao coordinates", error)
            }
        }

    /**
     * 동네 검색 (동네 설정 화면). 주소 검색으로 동·도로명을 찾고, 없으면 장소 검색(예: 숭실대)으로 찾습니다.
     * name: 동 이름 또는 장소 이름, region: "서울 동작구" 같은 상위 지역
     */
    suspend fun searchAreas(query: String): List<KakaoArea> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        try {
            val documents = get("/v2/local/search/address.json?query=$encoded&size=15").getJSONArray("documents")
            val areas = List(documents.length()) { index ->
                val item = documents.getJSONObject(index)
                val address = item.optJSONObject("address")
                val road = item.optJSONObject("road_address")
                val dong = address?.optString("region_3depth_h_name").orEmpty()
                    .ifBlank { address?.optString("region_3depth_name").orEmpty() }
                    .ifBlank { road?.optString("region_3depth_name").orEmpty() }
                val region = listOfNotNull(
                    (address ?: road)?.optString("region_1depth_name")?.ifBlank { null },
                    (address ?: road)?.optString("region_2depth_name")?.ifBlank { null },
                ).joinToString(" ")
                val isRegion = item.optString("address_type") == "REGION"
                KakaoArea(
                    name = if (isRegion && dong.isNotBlank()) dong else item.getString("address_name").substringAfter("$region ").ifBlank { dong },
                    region = if (isRegion) region else "$region ${dong}".trim(),
                    lat = item.getString("y").toDouble(),
                    lng = item.getString("x").toDouble(),
                )
            }
            areas.ifEmpty {
                search(query).take(10).map { place ->
                    KakaoArea(place.name, place.address, place.lat, place.lng)
                }
            }.distinctBy { it.name + it.region }
        } catch (error: JSONException) {
            throw IOException("Invalid Kakao address response", error)
        } catch (error: NumberFormatException) {
            throw IOException("Invalid Kakao coordinates", error)
        }
    }

    suspend fun addressAt(lat: Double, lng: Double): String = withContext(Dispatchers.IO) {
        try {
            val document = get("/v2/local/geo/coord2address.json?x=$lng&y=$lat")
                .getJSONArray("documents").optJSONObject(0)
            document?.optJSONObject("road_address")?.optString("address_name").orEmpty()
                .ifBlank { document?.optJSONObject("address")?.optString("address_name").orEmpty() }
        } catch (error: JSONException) {
            throw IOException("Invalid Kakao address response", error)
        }
    }

    private fun get(path: String): JSONObject {
        if (apiKey.isBlank()) throw IOException("Kakao Local API key is missing")
        val connection = URI(apiRoot + path).toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Authorization", "KakaoAK $apiKey")
            connection.setRequestProperty("Accept", "application/json")
            val status = connection.responseCode
            if (status !in 200..299) throw KakaoSearchException(status)
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
        } finally {
            connection.disconnect()
        }
    }
}
