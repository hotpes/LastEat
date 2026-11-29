package com.lasteat.app.onboarding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lasteat.app.ui.owner.MenuItem
import com.lasteat.app.ui.owner.Notice
import com.lasteat.app.ui.owner.OwnerAction
import com.lasteat.app.ui.owner.OwnerResult
import com.lasteat.app.ui.owner.OwnerState
import com.lasteat.app.ui.owner.Shop
import java.util.UUID

/**
 * 시연 모드(카카오 키 없음)에서만 쓰는 사장님 화면 상태.
 * 실제 빌드에서는 OwnerScreenFromServer 가 서버에서 읽어 옵니다.
 * OwnerAction 을 메모리에서 처리해, 저장 버튼을 눌렀을 때 화면이 바뀌는 흐름을 확인할 수 있게 합니다.
 */
internal class DemoOwnerHost(storeName: String, categoryLabel: String, address: String, phone: String) {

    var state by mutableStateOf(OwnerState(shop = Shop(name = storeName, categoryLabel = categoryLabel, address = address, phone = phone)))
        private set

    fun handle(action: OwnerAction) {
        state = when (action) {
            is OwnerAction.LoadSection -> return
            is OwnerAction.SaveShop -> action.draft.let { d ->
                state.copy(shop = state.shop.copy(name = d.name, introduction = d.introduction, address = d.address, phone = d.phone, photoUrl = d.photoUrl))
                    .done("가게 정보를 저장했어요.")
            }
            is OwnerAction.SaveHours -> action.draft.let { d ->
                state.copy(shop = state.shop.copy(opens = d.opens, closes = d.closes, closedDays = d.closedDays)).done("영업시간을 저장했어요.")
            }
            is OwnerAction.SetBusinessStatus ->
                state.copy(shop = state.shop.copy(status = action.status)).done("지금 상태를 '${action.status.label}'(으)로 바꿨어요.")
            is OwnerAction.SaveMenu -> {
                val d = action.draft
                val item = MenuItem(action.id ?: newId(), d.name, d.price, d.description, photoUrl = d.photoUrl)
                val menus = if (action.id == null) state.menus + item else state.menus.map { if (it.id == action.id) item.copy(soldOut = it.soldOut) else it }
                state.copy(menus = menus).done("메뉴를 저장했어요.")
            }
            is OwnerAction.SetMenuSoldOut ->
                state.copy(menus = state.menus.map { if (it.id == action.id) it.copy(soldOut = action.soldOut) else it })
                    .done(if (action.soldOut) "품절로 표시했어요." else "다시 판매 중으로 바꿨어요.")
            is OwnerAction.DeleteMenu -> state.copy(menus = state.menus.filterNot { it.id == action.id }).done("메뉴를 삭제했어요.")
            is OwnerAction.SaveNotice -> {
                val d = action.draft
                val notice = Notice(action.id ?: newId(), d.headline, d.condition, d.periodText, isPublished = true, publishedAt = "방금")
                val notices = if (action.id == null) listOf(notice) + state.notices else state.notices.map { if (it.id == action.id) notice else it }
                state.copy(notices = notices).done("할인 공지를 올렸어요.")
            }
            is OwnerAction.SetNoticePublished ->
                state.copy(notices = state.notices.map { if (it.id == action.id) it.copy(isPublished = action.isPublished) else it })
                    .done(if (action.isPublished) "공지를 공개했어요." else "공지를 비공개로 바꿨어요.")
            is OwnerAction.DeleteNotice -> state.copy(notices = state.notices.filterNot { it.id == action.id }).done("공지를 삭제했어요.")
            is OwnerAction.SaveReviewReply ->
                state.copy(reviews = state.reviews.map { if (it.id == action.reviewId) it.copy(reply = action.text) else it }).done("답글을 저장했어요.")
        }
    }

    private fun OwnerState.done(message: String) = copy(result = OwnerResult(newId(), true, message))

    private fun newId() = UUID.randomUUID().toString()
}
