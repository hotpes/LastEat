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

// Place names, addresses and coordinates are from Kakao Local. Offers are demo data.
internal val campusAddresses = mapOf(
    "101" to "서울 동작구 상도로58길 2",
    "102" to "서울 동작구 상도로62길 37",
    "103" to "서울 동작구 상도로62길 45",
    "104" to "서울 동작구 상도로62길 33",
)

internal val campusStorePage = listOf(
    StoreSummary(101, "불타는소금구이 상도동점", "KOREAN", "고기구이", null, 37.4960324103746, 126.953233131905, 25, "OPEN", false, MainBenefit(1, "[테스트] 점심 10% 할인"), true),
    StoreSummary(102, "자월당", "WESTERN", "양식", null, 37.49589098411265, 126.953313509321, 28, "OPEN", false, MainBenefit(3, "[테스트] 학생 제휴 할인"), true),
    StoreSummary(103, "바다해물칼국수", "KOREAN", "칼국수", null, 37.4962215391683, 126.953024939566, 36, "OPEN", false, null, true),
    StoreSummary(104, "가야성", "CHINESE", "중식", null, 37.495679310503, 126.953473088254, 48, "OPEN", false, null, true),
).let { StorePage(it, 0, 20, it.size.toLong(), false) }

// Projections of the fields used from /benefits and /closing-deals.
// Both response types nest the store identifier under store.id.
internal data class StoreRef(val id: Long)
internal data class MenuRef(val name: String)
internal data class BenefitNotice(val id: Long, val store: StoreRef, val title: String, val partner: Boolean)
internal data class ClosingOffer(val id: Long, val store: StoreRef, val menu: MenuRef, val status: String,
    val stock: Int, val salePrice: Int)
internal data class MarkerOffer(val kind: BenefitKind, val title: String)

internal fun storeCards(stores: List<StoreSummary>, notices: List<BenefitNotice>, deals: List<ClosingOffer>, fromServer: Boolean = false): List<PreviewRestaurant> {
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
        store.toCard(offers, fromServer)
    }
}

internal val campusNotices = listOf(
    BenefitNotice(1, StoreRef(101), "[테스트] 점심 10% 할인", false),
    BenefitNotice(3, StoreRef(102), "[테스트] 학생 제휴 할인", true),
)
internal val campusDeals = listOf(ClosingOffer(2, StoreRef(103), MenuRef("[테스트] 칼국수"), "OPEN", 3, 5000))