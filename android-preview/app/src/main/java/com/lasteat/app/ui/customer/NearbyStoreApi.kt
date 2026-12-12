package com.lasteat.app.ui.customer

import com.lasteat.app.BuildConfig
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

internal class NearbyStoreApi(private val apiRoot: String = BuildConfig.CUSTOMER_API_ROOT) {
    suspend fun load(lat: Double, lng: Double): List<PreviewRestaurant> = withContext(Dispatchers.IO) {
        val area = "lat=$lat&lng=$lng&radius=500"
        val stores = pages("stores", area, ::readStore)
        if (stores.isEmpty()) return@withContext emptyList()
        val benefits = async { pages("benefits", area, ::readBenefit) }
        val deals = async { pages("closing-deals", area, ::readDeal) }
        storeCards(stores, benefits.await(), deals.await(), fromServer = true)
    }

    private suspend fun <T> pages(path: String, area: String, decode: (JSONObject) -> T): List<T> {
        val entries = mutableListOf<T>()
        var page = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val url = URI("${apiRoot.trimEnd('/')}/$path?$area&size=100&page=$page")
            val data = fetchPage(url)
            val content = data.getJSONArray("content")
            for (index in 0 until content.length()) entries.add(decode(content.getJSONObject(index)))
            if (!data.getBoolean("hasNext")) return entries
            if (content.length() == 0) throw IOException("Empty intermediate page for $path")
            page++
        }
    }

    private fun fetchPage(url: URI): JSONObject {
        val connection = url.toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("ngrok-skip-browser-warning", "true")
            if (connection.responseCode !in 200..299) {
                throw IOException("Store lookup failed (HTTP ${connection.responseCode})")
            }
            val response = connection.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
            if (!response.getBoolean("success")) throw IOException("Nearby lookup was rejected")
            return response.getJSONObject("data")
        } finally {
            connection.disconnect()
        }
    }
}

private fun readStore(entry: JSONObject): StoreSummary {
    val benefit = entry.optJSONObject("mainBenefit")
    return StoreSummary(
        id = entry.getLong("id"), name = entry.getString("name"),
        category = entry.getString("category"),
        signatureMenuName = entry.optionalString("signatureMenuName"),
        thumbnailUrl = entry.optionalString("thumbnailUrl"),
        lat = entry.getDouble("lat"), lng = entry.getDouble("lng"),
        distance = if (entry.isNull("distance")) null else entry.getInt("distance"),
        businessStatus = entry.getString("businessStatus"),
        recommended = entry.optBoolean("recommended"),
        mainBenefit = benefit?.let { MainBenefit(it.getLong("id"), it.getString("title")) },
        bookmarked = entry.optBoolean("bookmarked"),
    )
}

private fun readBenefit(entry: JSONObject) = BenefitNotice(
    id = entry.getLong("id"),
    store = StoreRef(entry.getJSONObject("store").getLong("id")),
    title = entry.getString("title"),
    partner = entry.getBoolean("partner"),
)

private fun readDeal(entry: JSONObject) = ClosingOffer(
    id = entry.getLong("id"),
    store = StoreRef(entry.getJSONObject("store").getLong("id")),
    menu = MenuRef(entry.getJSONObject("menu").getString("name")),
    status = entry.getString("status"),
    stock = entry.getInt("stock"),
    salePrice = entry.getInt("salePrice"),
)
private fun JSONObject.optionalString(key: String): String? =
    if (isNull(key)) null else getString(key)
