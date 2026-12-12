package com.lasteat.app.ui.customer

import org.junit.Assert.*
import org.junit.Test

class StoreMarkerTest {
    @Test fun joinsOffersByStoreAndKeepsOnePinAcrossFilters() {
        val store = campusStorePage.content.first()
        val ref = StoreRef(store.id)
        val notices = listOf(BenefitNotice(9, ref, "일반 공지", false), BenefitNotice(10, ref, "학생 제휴", true))
        val deal = ClosingOffer(11, ref, MenuRef("덮밥"), "OPEN", 1, 4500)
        val card = storeCards(listOf(store, store), notices, listOf(deal)).single()
        assertEquals(store.lat, card.lat, 0.0)
        assertEquals(BenefitKind.CLOSING, card.kind)
        BenefitKind.entries.forEach { kind ->
            assertTrue(card.matchesBenefit(kind.label))
            assertEquals(kind.pinColor, card.forFilter(kind.label).pinColor)
        }
        assertEquals("학생 제휴", card.forFilter(BenefitKind.PARTNER.label).benefit)
    }

    @Test fun excludesUnavailableDealsAndDoesNotGuessFromTheTitle() {
        val store = campusStorePage.content.first().copy(mainBenefit = MainBenefit(1, "마감 제휴 할인"))
        val deal = ClosingOffer(11, StoreRef(store.id), MenuRef("덮밥"), "OPEN", 1, 4500)
        val card = storeCards(listOf(store), emptyList(), listOf(deal.copy(stock = 0),
            deal.copy(status = "SOLD_OUT"), deal.copy(status = "SCHEDULED"),
            deal.copy(status = "CLOSED"), deal.copy(store = StoreRef(999)))).single()
        assertNull(card.kind)
        assertEquals(store.mainBenefit?.title, card.benefit)
        assertTrue(card.matchesBenefit("전체"))
        BenefitKind.entries.forEach { assertFalse(card.matchesBenefit(it.label)) }
    }
}