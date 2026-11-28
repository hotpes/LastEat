package com.lasteat.app.ui.customer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kakao.vectormap.*
import com.kakao.vectormap.label.LabelOptions
import com.lasteat.app.BuildConfig

@Composable
internal fun PreviewMap(visibleIds: Set<String>, selectedId: String, target: MapTarget?,
    onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val select by rememberUpdatedState(onSelect)
    var error by remember { mutableStateOf<String?>(null) }
    val supported = Build.SUPPORTED_ABIS.firstOrNull() in setOf("arm64-v8a", "armeabi-v7a")
    val streetMap = !supported || BuildConfig.KAKAO_MAP_NATIVE_KEY.isBlank() || error != null

    if (streetMap) {
        KakaoWebMap(visibleIds, selectedId, target, onSelect, modifier)
        return
    }
    val view = remember(context) {
        if (!KakaoMapSdk.isInitialized()) KakaoMapSdk.init(context.applicationContext, BuildConfig.KAKAO_MAP_NATIVE_KEY)
        MapView(context).apply { setFinishManually(true) }
    }
    var map by remember(view) { mutableStateOf<KakaoMap?>(null) }
    AndroidView(factory = { view }, modifier = modifier)
    DisposableEffect(view, lifecycle) {
        var active = true
        view.start(object : MapLifeCycleCallback() {
            override fun onMapDestroy() {}
            override fun onMapError(exception: Exception) {
                if (active) error = "미리보기 지도 · 지도 연결에 실패했습니다. 네트워크와 카카오 앱 등록 정보를 확인하세요."
            }
        }, object : KakaoMapReadyCallback() {
            override fun getPosition() = LatLng.from(CampusLat, CampusLng)
            override fun getZoomLevel() = 16
            override fun onMapReady(ready: KakaoMap) {
                if (!active) return
                ready.setOnLabelClickListener { _, _, label ->
                    (label.tag as? String)?.let { select(it) }
                    true
                }
                map = ready
            }
        })
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> view.resume()
                Lifecycle.Event.ON_PAUSE -> view.pause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { active = false; lifecycle.removeObserver(observer); view.finish() }
    }
    LaunchedEffect(map, target) {
        target?.let { map?.moveCamera(com.kakao.vectormap.camera.CameraUpdateFactory.newCenterPosition(LatLng.from(it.lat, it.lng), 16)) }
    }
    LaunchedEffect(map, visibleIds, selectedId) {
        val layer = map?.labelManager?.layer ?: return@LaunchedEffect
        layer.removeAll()
        for (item in PreviewRestaurants.filter { it.id in visibleIds }) {

            val bitmap = Bitmap.createBitmap(64, 84, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            if (item.id != selectedId) canvas.scale(.88f, .88f, 32f, 82f)
            val path = android.graphics.Path().apply {
                moveTo(32f, 80f); cubicTo(26f, 70f, 5f, 48f, 5f, 32f)
                cubicTo(5f, -4f, 59f, -4f, 59f, 32f)
                cubicTo(59f, 48f, 38f, 70f, 32f, 80f); close()
            }
            paint.color = Color.parseColor(item.pinColor)
            canvas.drawPath(path, paint)
            paint.color = Color.WHITE; paint.style = Paint.Style.STROKE; paint.strokeWidth = 3f
            canvas.drawPath(path, paint)
            paint.style = Paint.Style.FILL
            canvas.drawCircle(32f, 32f, 8f, paint)
            layer.addLabel(LabelOptions.from(item.id, LatLng.from(item.lat, item.lng)).setStyles(bitmap).setClickable(true))?.tag = item.id
        }
    }
}