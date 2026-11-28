package com.lasteat.app.ui.customer

// GET /api/v1/stores returns these pages inside the response's data field.
internal data class StorePage(val content: List<StoreSummary>, val page: Int, val size: Int,
    val totalElements: Long, val hasNext: Boolean)
internal data class MainBenefit(val id: Long, val title: String)
internal data class StoreSummary(
    val id: Long, val name: String, val category: String, val signatureMenuName: String?,
    val thumbnailUrl: String?, val lat: Double, val lng: Double, val distance: Int?,
    val businessStatus: String, val recommended: Boolean, val mainBenefit: MainBenefit?, val bookmarked: Boolean,
)

internal const val CampusLat = 37.4959
internal const val CampusLng = 126.9530

// Fictional stores around the Soongsil University entrance, never backend seed records.
internal val campusStorePage = listOf(
    StoreSummary(101, "숭실 온기밥상", "KOREAN", "제육 덮밥", null, 37.4956, 126.9533, 43, "OPEN", true, MainBenefit(1, "점심특가 10% 할인"), true),
    StoreSummary(102, "상도 카페 결", "CAFE", "커피와 디저트", null, 37.4950, 126.9527, 104, "OPEN", false, MainBenefit(3, "숭실대 학생증 제시 시 음료 10% 할인"), true),
    StoreSummary(103, "정문 소담국수", "KOREAN", "잔치국수와 비빔국수", null, 37.4953, 126.9541, 118, "BREAK", false, null, true),
    StoreSummary(104, "캠퍼스 초록식탁", "WESTERN", "샐러드와 파스타", null, 37.4966, 126.9524, 94, "OPEN", false, null, true),
).let { StorePage(it, 0, 20, it.size.toLong(), false) }// Projections of the fields used from /benefits and /closing-deals.
// Both response types nest the store identifier under store.id.
internal data class StoreRef(val id: Long)
internal data class MenuRef(val name: String)
internal data class BenefitNotice(val id: Long, val store: StoreRef, val title: String, val partner: Boolean)
internal data class ClosingOffer(val id: Long, val store: StoreRef, val menu: MenuRef, val status: String,
    val stock: Int, val salePrice: Int)
internal data class MarkerOffer(val kind: BenefitKind, val title: String)

internal fun storeCards(stores: List<StoreSummary>, notices: List<BenefitNotice>, deals: List<ClosingOffer>): List<PreviewRestaurant> {
    val byStore = notices.groupBy { it.store.id }
    val openDeals = deals.filter { it.status == "OPEN" && it.stock > 0 }.groupBy { it.store.id }
    return stores.distinctBy { it.id }.map { store ->
        val offers = buildList {
            openDeals[store.id].orEmpty().forEach {
                add(MarkerOffer(BenefitKind.CLOSING, "${it.menu.name} 마감 할인 · ${it.salePrice}원"))
            }
            byStore[store.id].orEmpty().sortedByDescending { it.partner }.forEach {
                add(MarkerOffer(if (it.partner) BenefitKind.PARTNER else BenefitKind.GENERAL, it.title))
            }
        }
        store.toCard(offers)
    }
}

internal val campusNotices = listOf(
    BenefitNotice(1, StoreRef(101), "점심특가 10% 할인", false),
    BenefitNotice(3, StoreRef(102), "숭실대 학생증 제시 시 음료 10% 할인", true),
)
internal val campusDeals = listOf(ClosingOffer(2, StoreRef(103), MenuRef("잔치국수"), "OPEN", 3, 5000))