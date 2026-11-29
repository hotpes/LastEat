package com.lasteat.app.ui.customer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kakao.vectormap.KakaoMap
import com.kakao.vectormap.KakaoMapReadyCallback
import com.kakao.vectormap.LatLng
import com.kakao.vectormap.MapLifeCycleCallback
import com.kakao.vectormap.MapView
import com.kakao.vectormap.camera.CameraUpdateFactory
import com.kakao.vectormap.label.LabelOptions
import com.kakao.vectormap.label.LabelStyle
import com.kakao.vectormap.label.LabelStyles
import com.kakao.vectormap.label.LabelTextBuilder
import com.kakao.vectormap.label.LabelTextStyle

/**
 * 지도 설정. AppRoot 가 내려줍니다.
 * enabled = 카카오 네이티브 앱 키가 있어 KakaoMapSdk.init 이 된 빌드
 * center = 선택한 동네(또는 현재 위치)의 좌표
 */
internal data class MapConfig(val enabled: Boolean = false, val centerLat: Double = 37.5626, val centerLng: Double = 126.9254)

internal val LocalMapConfig = compositionLocalOf { MapConfig() }

/**
 * 샘플 식당 좌표 (연남동 일대). API 연동 시 GET /stores 응답의 lat·lng 로 교체합니다.
 */
internal val PreviewRestaurantPositions = mapOf(
    "ongi" to (37.5621 to 126.9246),
    "gyeol" to (37.5640 to 126.9230),
    "sodam" to (37.5605 to 126.9262),
    "green" to (37.5632 to 126.9268),
)

/**
 * 주변 탐색 · 검색 결과 지도.
 * 카카오맵이 켜진 빌드면 실제 지도를, 아니면 기존 Figma 정적 지도(PreviewMap)를 보여줍니다.
 * 매개변수는 PreviewMap 과 같아서 화면 코드는 바꿀 필요가 없습니다.
 */
@Composable
internal fun NeighborhoodMap(
    results: Boolean,
    visibleIds: Set<String>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val config = LocalMapConfig.current
    if (!config.enabled) {
        PreviewMap(results, visibleIds, selectedId, onSelect, modifier)
        return
    }
    Box(modifier.fillMaxWidth().aspectRatio(412f / if (results) 286f else 430f).background(Color(0xFFEEEFE9))) {
        KakaoNeighborhoodMap(config, visibleIds, selectedId, onSelect, Modifier.fillMaxSize())
    }
}

@Composable
private fun KakaoNeighborhoodMap(
    config: MapConfig,
    visibleIds: Set<String>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOnSelect by rememberUpdatedState(onSelect)
    var kakaoMap by remember { mutableStateOf<KakaoMap?>(null) }
    var failed by remember { mutableStateOf(false) }

    val mapView = rememberMapView(
        center = LatLng.from(config.centerLat, config.centerLng),
        onReady = { map ->
            map.setOnLabelClickListener { _, _, label ->
                currentOnSelect(label.labelId)
                true
            }
            kakaoMap = map
        },
        onError = { failed = true },
    )

    // 화면 생명주기에 맞춰 지도 일시정지·재개, 화면에서 빠지면 정리
    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.resume()
                Lifecycle.Event.ON_PAUSE -> mapView.pause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.finish()
        }
    }

    // 동네가 바뀌면 지도 중심 이동
    LaunchedEffect(kakaoMap, config.centerLat, config.centerLng) {
        kakaoMap?.moveCamera(CameraUpdateFactory.newCenterPosition(LatLng.from(config.centerLat, config.centerLng), 16))
    }

    // 보이는 식당·선택 식당이 바뀌면 마커 다시 그림
    LaunchedEffect(kakaoMap, visibleIds, selectedId) {
        val map = kakaoMap ?: return@LaunchedEffect
        val manager = map.labelManager ?: return@LaunchedEffect
        val layer = manager.layer ?: return@LaunchedEffect
        layer.removeAll()
        val normal = manager.addLabelStyles(markerStyle(selected = false))
        val highlighted = manager.addLabelStyles(markerStyle(selected = true))
        PreviewRestaurants.filter { it.id in visibleIds }.forEach { item ->
            val (lat, lng) = PreviewRestaurantPositions[item.id] ?: return@forEach
            layer.addLabel(
                LabelOptions.from(item.id, LatLng.from(lat, lng))
                    .setStyles(if (item.id == selectedId) highlighted else normal)
                    .setTexts(LabelTextBuilder().setTexts("${item.name} ${item.rating}")),
            )
        }
    }

    if (failed) {
        // 키 해시 미등록·네트워크 문제 등으로 지도를 못 불러오면 정적 지도로 대체
        PreviewMap(false, visibleIds, selectedId, onSelect, modifier)
    } else {
        AndroidView(factory = { mapView }, modifier = modifier)
    }
}

@Composable
private fun rememberMapView(center: LatLng, onReady: (KakaoMap) -> Unit, onError: (Exception) -> Unit): MapView {
    val context = androidx.compose.ui.platform.LocalContext.current
    val readyCallback by rememberUpdatedState(onReady)
    val errorCallback by rememberUpdatedState(onError)
    return remember {
        MapView(context).apply {
            start(
                object : MapLifeCycleCallback() {
                    override fun onMapDestroy() = Unit
                    override fun onMapError(exception: Exception) = errorCallback(exception)
                },
                object : KakaoMapReadyCallback() {
                    override fun onMapReady(map: KakaoMap) = readyCallback(map)
                    override fun getPosition(): LatLng = center
                    override fun getZoomLevel(): Int = 16
                },
            )
        }
    }
}

/** 이미지 파일 없이 그리는 원형 마커 + 이름 글자 */
private fun markerStyle(selected: Boolean): LabelStyles {
    val size = if (selected) 44 else 34
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    Canvas(bitmap).apply {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = android.graphics.Color.WHITE
        drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.color = if (selected) 0xFF26734D.toInt() else 0xFF5E8F72.toInt()
        drawCircle(size / 2f, size / 2f, size / 2f - 4f, paint)
    }
    val text = LabelTextStyle.from(if (selected) 30 else 26, 0xFF202A25.toInt(), 3, android.graphics.Color.WHITE)
    return LabelStyles.from(LabelStyle.from(bitmap).setTextStyles(text))
}
