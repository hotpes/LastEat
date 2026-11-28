package com.lasteat.app.ui.customer

import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.lasteat.app.BuildConfig
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun KakaoWebMap(items: List<PreviewRestaurant>, selected: String, target: MapTarget?,
    select: (String) -> Unit, modifier: Modifier) {
    val onSelect by rememberUpdatedState(select)
    val visible by rememberUpdatedState(items.map { it.id }.toSet())
    var view by remember { mutableStateOf<WebView?>(null) }
    var ready by remember { mutableStateOf(false) }
    if (BuildConfig.KAKAO_MAP_JS_KEY.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) { Text("카카오 지도 JavaScript 키를 설정해 주세요") }
        return
    }
    AndroidView(modifier = modifier, factory = { context ->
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
                    if (request.isForMainFrame && uri.scheme == "lasteat" && uri.host == "store")
                        uri.lastPathSegment?.takeIf { it in visible }?.let(onSelect)
                    if (request.isForMainFrame && request.hasGesture() && uri.scheme == "https" &&
                        uri.host in setOf("map.kakao.com", "kko.to"))
                        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri))
                    return true
                }
            }
            val page = context.assets.open("kakao-map.html").bufferedReader().use { it.readText() }
                .replace("__KEY__", BuildConfig.KAKAO_MAP_JS_KEY)
                .replace("__LAT__", CampusLat.toString()).replace("__LNG__", CampusLng.toString())
            loadDataWithBaseURL("http://localhost/", page, "text/html", "UTF-8", null)
            view = this
        }
    }, onRelease = { it.stopLoading(); it.destroy() })
    LaunchedEffect(ready, items, selected) {
        if (ready) {
            val stores = JSONArray()
            items.forEach {
                stores.put(JSONObject().put("id", it.id).put("name", it.name).put("lat", it.lat).put("lng", it.lng).put("color", it.pinColor).put("type", it.kind?.label ?: "혜택 없음"))
            }
            view?.evaluateJavascript("renderStores($stores,${JSONObject.quote(selected)})", null)
        }
    }
    LaunchedEffect(ready, target) {
        if (ready && target != null) view?.evaluateJavascript("locate(${target.lat},${target.lng})", null)
    }
}