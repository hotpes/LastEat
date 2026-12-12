package com.lasteat.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.lasteat.app.ui.owner.OwnerAction
import com.lasteat.app.ui.owner.OwnerReadApi
import com.lasteat.app.ui.owner.OwnerReadException
import com.lasteat.app.ui.owner.OwnerResult
import com.lasteat.app.ui.owner.OwnerScreen
import com.lasteat.app.ui.owner.OwnerState
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun OwnerPreviewApp(
    accessToken: String,
    onAccessError: (OwnerReadException) -> Boolean,
    onClose: () -> Unit,
    storeId: Long? = null,
) {
    MaterialTheme(colorScheme = lightColorScheme(
        primary = Color(0xFF246448), onPrimary = Color.White,
        primaryContainer = Color(0xFFE6F1E9), onPrimaryContainer = Color(0xFF173E2C),
        surface = Color.White, surfaceVariant = Color(0xFFF5F7F4),
        onSurface = Color(0xFF1D2923), onSurfaceVariant = Color(0xFF65716A),
        outlineVariant = Color(0xFFE1E7E2),
    )) {
        OwnerServerHost(accessToken, storeId, onAccessError, onClose)
    }
}

/**
 * 사장님 화면 + 서버 읽기·쓰기.
 * 읽기는 OwnerReadApi(유선권), 저장은 OwnerWriteApi 로 보내고, 성공하면 다시 불러와 화면에 반영합니다.
 * 성공 결과(OwnerResult success=true)를 주면 OwnerScreen 이 편집 창을 닫고 안내 문구를 띄웁니다.
 */
@Composable
private fun OwnerServerHost(
    accessToken: String,
    initialStoreId: Long?,
    onAccessError: (OwnerReadException) -> Boolean,
    onClose: () -> Unit,
) {
    val readApi = remember { OwnerReadApi() }
    val writeApi = remember { OwnerWriteApi() }
    val scope = rememberCoroutineScope()
    val snackbar = remember(accessToken) { SnackbarHostState() }
    var state by remember(accessToken) { mutableStateOf(OwnerState(isLoading = true)) }
    var storeId by remember(accessToken) { mutableStateOf(initialStoreId) }

    suspend fun reload(showLoading: Boolean) {
        if (showLoading) state = state.copy(isLoading = true)
        val result = state.result
        state = readApi.load(accessToken, storeId).copy(result = result)
        if (storeId == null) storeId = runCatching { writeApi.firstStoreId(accessToken) }.getOrNull()
    }

    LaunchedEffect(accessToken) {
        try {
            reload(showLoading = true)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: OwnerReadException) {
            state = state.copy(isLoading = false)
            if (!onAccessError(error)) snackbar.showSnackbar(error.message.orEmpty())
        } catch (_: IOException) {
            state = state.copy(isLoading = false)
            snackbar.showSnackbar("서버에 연결하지 못했어요.")
        }
    }

    fun submit(successMessage: String, request: suspend (Long) -> Unit) {
        if (state.isSubmitting) return
        state = state.copy(isSubmitting = true, result = null)
        scope.launch {
            val outcome = try {
                val id = storeId ?: writeApi.firstStoreId(accessToken)?.also { storeId = it }
                    ?: throw OwnerReadException(null, null, "내 가게를 찾지 못했어요. 가게 등록을 먼저 해 주세요.")
                request(id)
                reload(showLoading = false)
                OwnerResult(UUID.randomUUID().toString(), true, successMessage)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: OwnerReadException) {
                if (onAccessError(error)) null
                else OwnerResult(UUID.randomUUID().toString(), false, error.message ?: "저장하지 못했어요.")
            } catch (_: IOException) {
                OwnerResult(UUID.randomUUID().toString(), false, "서버에 연결하지 못했어요. 잠시 후 다시 시도해 주세요.")
            }
            state = state.copy(isSubmitting = false, result = outcome)
        }
    }

    val onAction: (OwnerAction) -> Unit = { action ->
        when (action) {
            is OwnerAction.LoadSection -> Unit // 처음에 모두 불러옴
            is OwnerAction.SaveShop -> submit("가게 정보를 저장했어요.") { writeApi.saveShop(accessToken, it, action.draft) }
            is OwnerAction.SaveHours -> submit("영업시간을 저장했어요.") { writeApi.saveHours(accessToken, it, action.draft) }
            is OwnerAction.SetBusinessStatus -> submit("오늘 영업 상태를 '${action.status.label}'(으)로 바꿨어요.") {
                writeApi.setStatus(accessToken, it, action.status)
            }
            is OwnerAction.SaveMenu -> submit("메뉴를 저장했어요.") { writeApi.saveMenu(accessToken, it, action.id, action.draft) }
            is OwnerAction.SetMenuSoldOut -> submit(if (action.soldOut) "품절로 표시했어요." else "다시 판매 중으로 바꿨어요.") {
                writeApi.setSoldOut(accessToken, it, action.id, action.soldOut)
            }
            is OwnerAction.DeleteMenu -> submit("메뉴를 삭제했어요.") { writeApi.deleteMenu(accessToken, it, action.id) }
            is OwnerAction.SaveNotice -> submit("할인 공지를 게시했어요.") { writeApi.saveNotice(accessToken, it, action.id, action.draft) }
            is OwnerAction.SetNoticePublished -> submit(if (action.isPublished) "공지를 공개했어요." else "공지를 비공개로 바꿨어요.") {
                writeApi.setPublished(accessToken, it, action.id, action.isPublished)
            }
            is OwnerAction.DeleteNotice -> submit("공지를 삭제했어요.") { writeApi.deleteNotice(accessToken, it, action.id) }
            // 리뷰 답글은 API 명세 1차 범위에서 제외
            is OwnerAction.SaveReviewReply -> state = state.copy(
                result = OwnerResult(UUID.randomUUID().toString(), false, "리뷰 답글은 다음 단계에서 열려요."),
            )
        }
    }

    // 사진: 고르면 바로 업로드하고 편집 중인 칸에 URL 을 넣음. 저장 버튼을 눌러야 가게·메뉴에 반영
    val pickImage = rememberOwnerPhotoPicker(
        upload = { bytes, purpose -> writeApi.uploadImage(accessToken, bytes, purpose) },
        launch = { block -> scope.launch { block() } },
        onUploading = { uploading -> state = state.copy(isSubmitting = uploading, result = null) },
        onError = { error ->
            val message = when (error) {
                is OwnerReadException -> if (onAccessError(error)) null else error.message
                is IOException -> error.message?.takeIf { it.any { c -> c in '가'..'힣' } } ?: "사진을 올리지 못했어요. 연결을 확인해 주세요."
                else -> "사진을 올리지 못했어요."
            }
            message?.let { state = state.copy(result = OwnerResult(UUID.randomUUID().toString(), false, it)) }
        },
    )

    var showDeals by remember(accessToken) { mutableStateOf(false) }
    if (showDeals) {
        OwnerClosingDealHost(
            accessToken = accessToken,
            menus = state.menus,
            resolveStoreId = {
                storeId ?: writeApi.firstStoreId(accessToken)?.also { storeId = it }
                    ?: throw OwnerReadException(null, null, "내 가게를 찾지 못했어요. 가게 등록을 먼저 해 주세요.")
            },
            onAccessError = onAccessError,
            onBack = { showDeals = false },
        )
        return
    }

    OwnerScreen(
        state = state,
        onAction = onAction,
        imageContent = ownerRemoteImage,
        onPickImage = pickImage,
        snackbarHostState = snackbar,
        onClose = onClose,
        onClosingDeals = { showDeals = true },
    )
}
