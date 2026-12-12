package com.lasteat.app

import com.lasteat.app.ui.owner.LAST_EAT_API_ROOT
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URISyntaxException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

internal class LastEatTokens(val accessToken: String, val refreshToken: String)

internal class LastEatLogin(val tokens: LastEatTokens, val role: String)

internal class AuthRequestException(val statusCode: Int, val errorCode: String? = null) : IOException()

internal class OwnerRegistrationResult(val storeId: Long, val tokens: LastEatTokens)

internal class OwnerAuthApi(private val apiRoot: String = LAST_EAT_API_ROOT) {
    suspend fun signIn(kakaoToken: String): LastEatLogin =
        request("/auth/kakao", body = JSONObject().put("kakaoAccessToken", kakaoToken)) { data ->
            LastEatLogin(data.toTokens(), data.getJSONObject("member").getString("role"))
        }

    suspend fun refresh(refreshToken: String): LastEatTokens =
        request("/auth/refresh", body = JSONObject().put("refreshToken", refreshToken)) { data ->
            data.toTokens()
        }

    suspend fun role(accessToken: String): String =
        request("/members/me", accessToken = accessToken) { it.getString("role") }

    suspend fun register(accessToken: String, draft: OwnerRegistrationDraft): OwnerRegistrationResult {
        val store = draft.store
        val certificate = draft.certificate
        val body = JSONObject()
            .put("businessNumber", certificate.businessNumber)
            .put("openDate", certificate.openDate)
            .put("representativeName", certificate.representativeName)
            .put("storeName", store.storeName.trim())
            .put("category", requireNotNull(store.category).name)
            .put("address", store.place.address)
            .put("lat", store.place.lat)
            .put("lng", store.place.lng)
            .put("phone", store.place.phone.filter { it in '0'..'9' || it == '-' })
        return request("/owner/registration", body = body, accessToken = accessToken) { data ->
            OwnerRegistrationResult(data.getLong("storeId"), data.toTokens())
        }
    }

    private suspend fun <T> request(
        path: String,
        body: JSONObject? = null,
        accessToken: String? = null,
        parse: (JSONObject) -> T,
    ): T = withContext(Dispatchers.IO) {
        val connection = endpoint(path).toURL().openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("Accept", "application/json")
            if (accessToken != null) {
                connection.setRequestProperty("Authorization", "Bearer $accessToken")
            }
            if (body != null) {
                val bytes = body.toString().toByteArray(Charsets.UTF_8)
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }

            val status = connection.responseCode
            if (status !in 200..299) {
                val response = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                val code = response?.let {
                    runCatching { JSONObject(it).optJSONObject("error")?.optString("code") }.getOrNull()
                }
                throw AuthRequestException(status, code)
            }
            val response = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val envelope = JSONObject(response)
            if (!envelope.getBoolean("success")) throw AuthRequestException(status)
            parse(envelope.getJSONObject("data"))
        } catch (error: JSONException) {
            throw IOException("Invalid LastEat auth response", error)
        } finally {
            connection.disconnect()
        }
    }

    private fun endpoint(path: String): URI = try {
        val base = URI(apiRoot.trim().trimEnd('/'))
        if (base.scheme !in setOf("http", "https") || base.host == null ||
            base.rawUserInfo != null || base.rawQuery != null || base.rawFragment != null
        ) {
            throw IOException("Invalid LastEat API URL")
        }
        URI(base.toString() + path)
    } catch (error: URISyntaxException) {
        throw IOException("Invalid LastEat API URL", error)
    }

    private fun JSONObject.toTokens(): LastEatTokens {
        val access = getString("accessToken")
        val refresh = getString("refreshToken")
        if (access.isBlank() || refresh.isBlank()) throw JSONException("Missing LastEat token")
        return LastEatTokens(access, refresh)
    }
}
