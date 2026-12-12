package com.lasteat.app.ui.customer

/** Data displayed by the customer map and restaurant cards. */
internal data class PreviewRestaurant(
    val id: String, val name: String, val category: String, val description: String,
    val lat: Double, val lng: Double, val status: String, val distance: Int?, val rating: String, val reviews: Int, val photo: String,
    val benefit: String = "", val offers: List<MarkerOffer> = emptyList(), val kind: BenefitKind? = null, val collection: String = "든든한 한 끼",
    val fromServer: Boolean = false,
)

private val categoryLabels = mapOf("KOREAN" to "한식", "WESTERN" to "양식", "JAPANESE" to "일식",
    "CHINESE" to "중식", "CAFE" to "카페", "BAKERY" to "베이커리", "ETC" to "기타")

internal fun StoreSummary.toCard(offers: List<MarkerOffer>, fromServer: Boolean = false): PreviewRestaurant {
    // 사장님이 대표 사진을 올렸으면 그 사진, 없으면 업종별 기본 사진
    val photo = thumbnailUrl?.takeIf { it.startsWith("http") } ?: when (category) {
        "CAFE" -> "3d73b.png"
        "WESTERN" -> "b9da0.png"
        else -> if (id == 103L) "a3f8d.png" else "a333f.png"
    }
    return PreviewRestaurant(id.toString(), name, categoryLabels[category] ?: "기타",
        signatureMenuName.orEmpty(), lat, lng, when (businessStatus) {
            "OPEN" -> "영업 중"
            "BREAK" -> "휴식 중"
            else -> "영업 종료"
        }, distance, "–", 0, photo, offers.firstOrNull()?.title ?: mainBenefit?.title.orEmpty(), offers, offers.firstOrNull()?.kind,
        if (category == "CAFE") "분위기 좋은 카페" else "든든한 한 끼", fromServer)
}

internal val PreviewRestaurants = storeCards(campusStorePage.content, campusNotices, campusDeals)
internal val PreviewRestaurant.distanceText get() = distance?.let { "${it}m" } ?: "거리 미제공"
internal enum class BenefitKind(val label: String, val pinColor: String) {
    CLOSING("마감 할인 혜택", "#D6512F"),
    PARTNER("제휴 혜택", "#6254B1"),
    GENERAL("일반 할인", "#24734D")
}
internal val benefitFilters = listOf("전체") + BenefitKind.entries.map { it.label }
internal fun PreviewRestaurant.matchesBenefit(filter: String) = filter == "전체" || offers.any { it.kind.label == filter }
internal val PreviewRestaurant.pinColor get() = kind?.pinColor ?: "#747D79"
internal fun PreviewRestaurant.forFilter(filter: String): PreviewRestaurant {
    val offer = offers.firstOrNull { it.kind.label == filter } ?: return this
    return copy(benefit = offer.title, kind = offer.kind)
}
