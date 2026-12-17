package com.lasteat.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kakao.vectormap.KakaoMap
import com.kakao.vectormap.KakaoMapReadyCallback
import com.kakao.vectormap.LatLng
import com.kakao.vectormap.MapLifeCycleCallback
import com.kakao.vectormap.MapAuthException
import com.kakao.vectormap.MapView
import com.kakao.vectormap.camera.CameraUpdateFactory
import com.kakao.vectormap.label.LabelOptions
import com.kakao.vectormap.label.LabelStyle
import com.kakao.vectormap.label.LabelTextBuilder

@Composable
internal fun KakaoStoreMap(
    places: List<KakaoPlace>,
    selected: KakaoPlace?,
    isSubmitting: Boolean,
    onSelect: (KakaoPlace) -> Unit,
    onPoiSearch: (String, Double, Double) -> Unit,
    onPositionSelect: (Double, Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    // x86 에뮬레이터처럼 카카오 네이티브 지도를 못 쓰는 기기는 웹 지도로 (손님 지도와 같은 기준)
    if (!NativeKakaoMap.supported && BuildConfig.KAKAO_MAP_JS_KEY.isNotBlank()) {
        KakaoStoreWebMap(places, selected, isSubmitting, onSelect, onPositionSelect, modifier)
        return
    }
    if (BuildConfig.KAKAO_NATIVE_APP_KEY.isBlank() || !NativeKakaoMap.supported) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text("카카오 지도 설정이 필요해요.")
        }
        return
    }
    var attempt by remember { mutableIntStateOf(0) }
    key(attempt) {
        val context = LocalContext.current
        val owner = LocalLifecycleOwner.current
        val view = remember(context) { MapView(context) }
        var map by remember { mutableStateOf<KakaoMap?>(null) }
        var error by remember { mutableStateOf<String?>(null) }
        val currentPlaces by rememberUpdatedState(places)
        val select by rememberUpdatedState(onSelect)
        val searchPoi by rememberUpdatedState(onPoiSearch)
        val selectPosition by rememberUpdatedState(onPositionSelect)
        val marker = remember { createStoreMarker() }

        DisposableEffect(view, owner) {
            val listener = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> view.resume()
                    Lifecycle.Event.ON_PAUSE -> view.pause()
                    else -> Unit
                }
            }
            view.start(
                object : MapLifeCycleCallback() {
                    override fun onMapDestroy() = Unit
                    override fun onMapError(exception: Exception) {
                        error = if (exception is MapAuthException) {
                            "카카오 지도 인증에 실패했어요. 앱의 Android 패키지명과 키 해시 등록을 확인해 주세요."
                        } else {
                            "지도를 불러오지 못했어요. 인터넷 연결을 확인하고 다시 시도해 주세요."
                        }
                    }
                },
                object : KakaoMapReadyCallback() {
                    override fun getPosition(): LatLng = LatLng.from(37.4963, 126.9575)
                    override fun getZoomLevel(): Int = 16
                    override fun onMapReady(ready: KakaoMap) {
                        view.setFinishManually(true)
                        map = ready
                        ready.setOnLabelClickListener { _, _, label ->
                            currentPlaces.firstOrNull { it.id == label.tag }?.let(select)
                            true
                        }
                        ready.setOnMapClickListener { _, position, _, poi ->
                            if (poi.isPoi && !poi.name.isNullOrBlank()) {
                                searchPoi(poi.name, position.latitude, position.longitude)
                            } else {
                                selectPosition(position.latitude, position.longitude)
                            }
                        }
                    }
                },
            )
            owner.lifecycle.addObserver(listener)
            onDispose {
                owner.lifecycle.removeObserver(listener)
                view.pause()
                view.finish()
                marker.recycle()
            }
        }

        LaunchedEffect(map, places, selected) {
            val ready = map ?: return@LaunchedEffect
            val layer = ready.labelManager?.layer ?: return@LaunchedEffect
            layer.removeAll()
            for (place in places) {
                val option = LabelOptions.from(place.id, LatLng.from(place.lat, place.lng))
                    .setStyles(LabelStyle.from(marker).setTextStyles(18, Color.rgb(24, 58, 43)))
                    .setTexts(LabelTextBuilder().setTexts(place.name.ifBlank { "선택한 위치" }))
                    .setClickable(true)
                    .setTag(place.id)
                layer.addLabel(option)
            }
            val center = selected ?: places.firstOrNull()
            if (center != null) {
                ready.moveCamera(CameraUpdateFactory.newCenterPosition(LatLng.from(center.lat, center.lng), 17))
            }
        }

        Box(modifier) {
            AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
            if (map == null && error == null) CircularProgressIndicator(Modifier.align(Alignment.Center))
            val mapError = error
            if (selected == null && mapError == null) {
                if (map != null) {
                    Box(
                        Modifier.align(Alignment.Center).size(16.dp)
                            .border(2.dp, ComposeColor.White, CircleShape).padding(2.dp)
                            .border(3.dp, MaterialTheme.colorScheme.primary, CircleShape),
                    )
                }
                Button(
                    onClick = {
                        map?.cameraPosition?.position?.let { center ->
                            selectPosition(center.latitude, center.longitude)
                        }
                    },
                    enabled = map != null && !isSubmitting,
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 16.dp),
                ) { Text("수동 추가") }
            }
            if (mapError != null) {
                Surface(Modifier.align(Alignment.Center).padding(20.dp)) {
                    androidx.compose.foundation.layout.Column(Modifier.padding(16.dp)) {
                        Text(mapError)
                        Button(onClick = { attempt++ }) { Text("지도 다시 열기") }
                    }
                }
            }
        }
    }
}

private fun createStoreMarker(): Bitmap {
    val bitmap = Bitmap.createBitmap(48, 64, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(38, 115, 77) }
    val pointer = Path().apply {
        moveTo(24f, 62f)
        lineTo(7f, 35f)
        lineTo(41f, 35f)
        close()
    }
    canvas.drawPath(pointer, paint)
    canvas.drawCircle(24f, 24f, 22f, paint)
    paint.color = Color.WHITE
    canvas.drawCircle(24f, 24f, 8f, paint)
    return bitmap
}
