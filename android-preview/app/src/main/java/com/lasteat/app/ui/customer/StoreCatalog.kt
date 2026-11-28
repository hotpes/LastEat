package com.lasteat.app.ui.customer

// GET /api/v1/stores returns these pages inside the response's data field.
internal data class StorePage(val content: List<StoreSummary>, val page: Int, val size: Int,
    val totalElements: Long, val hasNext: Boolean)
internal data class MainBenefit(val id: Long, val title: String, val kind: BenefitKind? = null)
internal data class StoreSummary(
    val id: Long, val name: String, val category: String, val signatureMenuName: String?,
    val thumbnailUrl: String?, val lat: Double, val lng: Double, val distance: Int?,
    val businessStatus: String, val recommended: Boolean, val mainBenefit: MainBenefit?, val bookmarked: Boolean,
)

internal const val CampusLat = 37.4959
internal const val CampusLng = 126.9530

// Fictional stores around the Soongsil University entrance, never backend seed records.
internal val campusStorePage = listOf(
    StoreSummary(101, "숭실 온기밥상", "KOREAN", "제육 덮밥", null, 37.4956, 126.9533, 43, "OPEN", true, MainBenefit(1, "점심특가 10% 할인", BenefitKind.GENERAL), true),
    StoreSummary(102, "상도 카페 결", "CAFE", "커피와 디저트", null, 37.4950, 126.9527, 104, "OPEN", false, MainBenefit(3, "숭실대 학생증 제시 시 음료 10% 할인", BenefitKind.PARTNER), true),
    StoreSummary(103, "정문 소담국수", "KOREAN", "잔치국수와 비빔국수", null, 37.4953, 126.9541, 118, "BREAK", false, MainBenefit(2, "마감 한 시간 전 국수 2,000원 할인", BenefitKind.CLOSING), true),
    StoreSummary(104, "캠퍼스 초록식탁", "WESTERN", "샐러드와 파스타", null, 37.4966, 126.9524, 94, "OPEN", false, null, true),
).let { StorePage(it, 0, 20, it.size.toLong(), false) }