package com.lasteat.app.onboarding

import android.content.Context
import android.content.SharedPreferences

enum class AppRole { Customer, Owner }

/** 동네 선택 목록. lat/lng 는 사장님 등록 API 의 좌표가 필요할 때 대신 씁니다. */
data class Neighborhood(val name: String, val region: String, val lat: Double = 37.5626, val lng: Double = 126.9254)

/**
 * 사장님 등록(POST /owner/registration) 입력값.
 * 가게 정보 화면과 사업자 인증 화면에서 나눠 채웁니다.
 */
data class OwnerRegistrationDraft(
    val storeName: String = "",
    val categoryCode: String = "",
    val address: String = "",
    val detailAddress: String = "",
    val phone: String = "",
    val businessNumber: String = "",
    val openDate: String = "",            // 2021-03-15
    val representativeName: String = "",
) {
    val fullAddress: String get() = listOf(address, detailAddress).filter { it.isNotBlank() }.joinToString(" ")
}

object OnboardingSamples {
    // TODO(지도 SDK): 동네 검색과 좌표는 주소 검색·지오코딩 API 로 교체
    val neighborhoods = listOf(
        Neighborhood("연남동", "서울특별시 마포구", 37.5626, 126.9254),
        Neighborhood("연희동", "서울특별시 서대문구", 37.5666, 126.9310),
        Neighborhood("연남로", "서울특별시 마포구", 37.5636, 126.9230),
        Neighborhood("망원동", "서울특별시 마포구", 37.5560, 126.9056),
        Neighborhood("서교동", "서울특별시 마포구", 37.5552, 126.9190),
        Neighborhood("합정동", "서울특별시 마포구", 37.5496, 126.9139),
        Neighborhood("동교동", "서울특별시 마포구", 37.5590, 126.9257),
        Neighborhood("성수동", "서울특별시 성동구", 37.5446, 127.0557),
        Neighborhood("을지로동", "서울특별시 중구", 37.5662, 126.9911),
        Neighborhood("익선동", "서울특별시 종로구", 37.5742, 126.9897),
    )

    /** API 명세 '가게 카테고리' 코드 → 화면 이름 */
    val categories = linkedMapOf(
        "KOREAN" to "한식", "WESTERN" to "양식", "JAPANESE" to "일식", "CHINESE" to "중식",
        "CAFE" to "카페", "BAKERY" to "베이커리", "ETC" to "기타",
    )

    fun searchNeighborhoods(query: String): List<Neighborhood> {
        val words = query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        return neighborhoods.filter { n -> words.all { "${n.name} ${n.region}".contains(it) } }
    }

    fun centerOf(name: String): Pair<Double, Double> =
        (neighborhoods.firstOrNull { it.name == name } ?: neighborhoods.first()).let { it.lat to it.lng }

    /** 주소 안의 동네 이름으로 대략의 좌표를 고릅니다. 못 찾으면 선택한 동네 좌표. */
    fun approximateLocation(address: String, fallback: String): Neighborhood =
        neighborhoods.firstOrNull { address.contains(it.name.removeSuffix("동")) }
            ?: neighborhoods.firstOrNull { it.name == fallback }
            ?: neighborhoods.first()
}

/**
 * 처음 실행 선택값 (SharedPreferences, 추가 라이브러리 없음).
 * 로그인 토큰은 기존 OwnerSessionViewModel 이 메모리에 들고 있으므로 여기에는 저장하지 않습니다.
 */
class AppPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("lasteat_onboarding", Context.MODE_PRIVATE)

    var role: AppRole?
        get() = prefs.getString("role", null)?.let { runCatching { AppRole.valueOf(it) }.getOrNull() }
        set(value) = edit { putString("role", value?.name) }

    var neighborhood: String
        get() = prefs.getString("neighborhood", null) ?: "연남동"
        set(value) = edit { putString("neighborhood", value) }

    /** 지도 중심 좌표 (현재 위치로 시작했으면 실제 좌표, 아니면 동네 대표 좌표) */
    var mapCenter: Pair<Double, Double>?
        get() {
            val lat = prefs.getString("center_lat", null)?.toDoubleOrNull() ?: return null
            val lng = prefs.getString("center_lng", null)?.toDoubleOrNull() ?: return null
            return lat to lng
        }
        set(value) = edit {
            if (value == null) { remove("center_lat"); remove("center_lng") }
            else { putString("center_lat", value.first.toString()); putString("center_lng", value.second.toString()) }
        }

    var customerTermsAgreed: Boolean
        get() = prefs.getBoolean("terms_customer", false)
        set(value) = edit { putBoolean("terms_customer", value) }

    var ownerTermsAgreed: Boolean
        get() = prefs.getBoolean("terms_owner", false)
        set(value) = edit { putBoolean("terms_owner", value) }

    var marketingAgreed: Boolean
        get() = prefs.getBoolean("marketing", false)
        set(value) = edit { putBoolean("marketing", value) }

    /** 카카오 키가 없을 때 쓰는 시연용 로그인 상태 */
    var demoSignedIn: Boolean
        get() = prefs.getBoolean("demo_signed_in", false)
        set(value) = edit { putBoolean("demo_signed_in", value) }

    /** 시연 모드에서 등록한 가게 (서버 없이 사장님 화면을 보여줄 때 사용) */
    var demoStoreName: String?
        get() = prefs.getString("demo_store_name", null)
        set(value) = edit { if (value == null) remove("demo_store_name") else putString("demo_store_name", value) }

    fun clear() = edit { clear() }

    private inline fun edit(block: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
    }
}
