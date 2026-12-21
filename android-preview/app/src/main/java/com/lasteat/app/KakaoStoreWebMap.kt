package com.lasteat.app

import android.annotation.SuppressLint
import android.os.Build
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import org.json.JSONObject

/**
 * 카카오 네이티브 지도(MapView)는 ARM 라이브러리만 들어 있어서(app/build.gradle.kts abiFilters)
 * x86 에뮬레이터에서는 열면 앱이 꺼집니다. 그런 기기에서는 카카오 JavaScript 지도를 씁니다.
 * 판단 기준은 손님 지도(PreviewMap)와 같습니다.
 */
internal object NativeKakaoMap {
    val supported: Boolean = Build.SUPPORTED_ABIS.firstOrNull() in setOf("arm64-v8a", "armeabi-v7a")
}

/** 사장님 가게 선택 웹 지도: 검색 결과 표시 · 결과 누르면 선택 · 빈 곳 누르면 그 위치로 가게 찾기 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun KakaoStoreWebMap(
    places: List<KakaoPlace>,
    selected: KakaoPlace?,
    isSubmitting: Boolean,
    onSelect: (KakaoPlace) -> Unit,
    onPositionSelect: (Double, Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val select by rememberUpdatedState(onSelect)
    val selectPosition by rememberUpdatedState(onPositionSelect)
    val currentPlaces by rememberUpdatedState(places)
    var view by remember { mutableStateOf<WebView?>(null) }
    var ready by remember { mutableStateOf(false) }

    Box(modifier) {
    AndroidView(modifier = Modifier.fillMaxSize(), factory = { context ->
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webChromeClient = object : WebChromeClient() {
                override fun onReceivedTitle(web: WebView, title: String?) {
                    ready = title == "lasteat-ready"
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(web: WebView, request: WebResourceRequest): Boolean {
                    val uri = request.url
                    if (request.isForMainFrame && uri.scheme == "lasteat") {
                        val parts = uri.pathSegments
                        when (uri.host) {
                            "place" -> currentPlaces.firstOrNull { it.id == uri.lastPathSegment }?.let(select)
                            "position" -> {
                                val lat = parts.getOrNull(0)?.toDoubleOrNull()
                                val lng = parts.getOrNull(1)?.toDoubleOrNull()
                                if (lat != null && lng != null) selectPosition(lat, lng)
                            }
                        }
                    }
                    return true
                }
            }
            val page = context.assets.open("kakao-store-map.html").bufferedReader().use { it.readText() }
                .replace("__KEY__", BuildConfig.KAKAO_MAP_JS_KEY)
                .replace("__LAT__", "37.4963").replace("__LNG__", "126.9575")
            loadDataWithBaseURL("http://localhost/", page, "text/html", "UTF-8", null)
            view = this
        }
    }, onRelease = { it.stopLoading(); it.destroy() })
    // 네이티브 지도와 같은 '수동 추가': 지도 가운데 위치로 가게 찾기 (선권님 기능을 웹 지도에도)
    if (selected == null && ready) {
        Box(
            Modifier.align(Alignment.Center).size(16.dp)
                .border(2.dp, ComposeColor.White, CircleShape).padding(2.dp)
                .border(3.dp, MaterialTheme.colorScheme.primary, CircleShape),
        )
        Button(
            onClick = {
                view?.evaluateJavascript("(function(){var c=map.getCenter();return c.getLat()+','+c.getLng();})()") { result ->
                    val parts = result.trim('"').split(',')
                    val lat = parts.getOrNull(0)?.toDoubleOrNull()
                    val lng = parts.getOrNull(1)?.toDoubleOrNull()
                    if (lat != null && lng != null) selectPosition(lat, lng)
                }
            },
            enabled = !isSubmitting,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 16.dp),
        ) { Text("수동 추가") }
    }
    }

    LaunchedEffect(ready, places, selected) {
        if (!ready) return@LaunchedEffect
        val list = JSONArray()
        places.forEach { list.put(JSONObject().put("id", it.id).put("name", it.name).put("lat", it.lat).put("lng", it.lng)) }
        val center = (selected ?: places.firstOrNull())?.let { JSONObject().put("lat", it.lat).put("lng", it.lng) }
        view?.evaluateJavascript("renderPlaces($list,${JSONObject.quote(selected?.id.orEmpty())},${center ?: "null"})", null)
    }
}
