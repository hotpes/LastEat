package com.lasteat.app.ui.customer

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.location.LocationManager
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import kotlinx.coroutines.delay

internal data class MapTarget(val lat: Double, val lng: Double, val request: Long)

@Composable
internal fun CurrentLocationButton(onPosition: (MapTarget) -> Unit) {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<CancellationSignal?>(null) }
    val deliver by rememberUpdatedState(onPosition)
    fun message(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    fun locate() {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val fine = ContextCompat.checkSelfPermission(context, ACCESS_FINE_LOCATION) == PERMISSION_GRANTED
        val provider = listOfNotNull(LocationManager.GPS_PROVIDER.takeIf { fine }, LocationManager.NETWORK_PROVIDER)
            .firstOrNull { manager.isProviderEnabled(it) }
        if (provider == null) { message("기기 설정에서 위치를 켜 주세요"); return }
        val signal = CancellationSignal()
        pending = signal
        try {
            LocationManagerCompat.getCurrentLocation(manager, provider, signal, ContextCompat.getMainExecutor(context)) { fix ->
                if (pending !== signal) return@getCurrentLocation
                pending = null
                if (fix == null) message("위치를 찾지 못했어요. 다시 시도해 주세요")
                else deliver(MapTarget(fix.latitude, fix.longitude, SystemClock.elapsedRealtimeNanos()))
            }
        } catch (_: SecurityException) { pending = null; message("위치 권한을 확인해 주세요") }
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (it.values.any { granted -> granted }) locate() else message("내 위치를 보려면 위치 권한이 필요해요")
    }
    DisposableEffect(Unit) { onDispose { pending?.cancel() } }
    LaunchedEffect(pending) {
        val signal = pending ?: return@LaunchedEffect
        delay(20000)
        signal.cancel(); pending = null; message("위치를 찾지 못했어요. 기기 위치 설정을 확인해 주세요")
    }
    Surface(shape = CircleShape, color = Color.White, shadowElevation = 3.dp) {
      IconButton(modifier = Modifier.size(40.dp), enabled = pending == null, onClick = {
        if (ContextCompat.checkSelfPermission(context, ACCESS_COARSE_LOCATION) == PERMISSION_GRANTED) locate()
        else permissions.launch(arrayOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION))
    }) { if (pending == null) AssetIcon(NearbyAssets.LocateFixed, 21.dp, "내 위치")
             else CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) }
    }
}