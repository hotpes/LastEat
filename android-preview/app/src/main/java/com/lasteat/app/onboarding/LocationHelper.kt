package com.lasteat.app.onboarding

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** 좌표가 붙은 동네 이름 */
data class Place(val name: String, val lat: Double, val lng: Double)

/**
 * 위치·주소 도우미 (추가 라이브러리 없이 Android 기본 LocationManager · Geocoder 사용)
 * - 현재 위치 → 동네 이름 (온보딩 '현재 위치로 시작하기')
 * - 가게 주소 → 좌표 (사장님 등록 API 의 lat·lng)
 * Geocoder 는 기기에 따라 결과가 없을 수 있어, 실패하면 null 을 돌려주고 호출하는 쪽이 대체값을 씁니다.
 */
object LocationHelper {

    fun hasPermission(context: Context): Boolean =
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            .any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    /** 현재 위치의 동네. 권한이 없거나 10초 안에 못 찾으면 null */
    suspend fun currentPlace(context: Context): Place? {
        if (!hasPermission(context)) return null
        val location = withTimeoutOrNull(10_000) { currentLocation(context) } ?: return null
        val name = reverseGeocode(context, location.latitude, location.longitude) ?: return null
        return Place(name, location.latitude, location.longitude)
    }

    /** 주소 → 좌표. 못 찾으면 null */
    suspend fun geocode(context: Context, address: String): Pair<Double, Double>? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent() || address.isBlank()) return@withContext null
        runCatching {
            @Suppress("DEPRECATION")
            Geocoder(context, Locale.KOREA).getFromLocationName(address, 1)?.firstOrNull()?.let { it.latitude to it.longitude }
        }.getOrNull()
    }

    private suspend fun reverseGeocode(context: Context, lat: Double, lng: Double): String? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        runCatching {
            @Suppress("DEPRECATION")
            val address = Geocoder(context, Locale.KOREA).getFromLocation(lat, lng, 1)?.firstOrNull() ?: return@runCatching null
            // 한국 주소는 기기에 따라 동 이름이 subLocality 또는 thoroughfare 에 들어옵니다.
            listOfNotNull(address.subLocality, address.thoroughfare, address.locality)
                .firstOrNull { it.endsWith("동") || it.endsWith("가") || it.endsWith("로") }
                ?: address.subLocality ?: address.locality
        }.getOrNull()
    }

    @SuppressLint("MissingPermission") // hasPermission 으로 먼저 확인
    private suspend fun currentLocation(context: Context): Location? {
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        // 최근 위치가 있으면 바로 사용
        providers.firstNotNullOfOrNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }?.let { return it }
        val provider = providers.firstOrNull() ?: return null
        // Android 11(R) 미만은 최근 위치만 사용 (없으면 동네 직접 선택으로 안내)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return suspendCancellableCoroutine { cont ->
            manager.getCurrentLocation(provider, null, context.mainExecutor) { location ->
                if (cont.isActive) cont.resume(location)
            }
        }
    }
}
