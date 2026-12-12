package com.lasteat.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.LruCache
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.lasteat.app.ui.owner.OwnerImageContent
import com.lasteat.app.ui.owner.OwnerImagePlaceholder
import com.lasteat.app.ui.owner.OwnerPhotoPurpose
import com.lasteat.app.ui.owner.OwnerPickImage
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ─────────────────────────────────────────────────────────────
// 사장님 사진: 갤러리에서 고르기 → 줄여서 JPEG → POST /uploads/images → 받은 URL 을 편집 중인 칸에 넣기.
// 저장 버튼을 눌러야 가게 정보·메뉴에 그 URL 이 저장됩니다 (OwnerWriteApi.saveShop / saveMenu).
// 이미지 라이브러리를 추가하지 않으려고 아주 작은 URL 이미지 로더를 같이 둡니다.
// ─────────────────────────────────────────────────────────────

private const val MAX_SIDE = 1600

/**
 * OwnerScreen 의 onPickImage 로 넘길 함수.
 * 사진을 고르면 업로드하고, 성공하면 onSelectedUrl(서버 URL) 을 부릅니다.
 */
@Composable
internal fun rememberOwnerPhotoPicker(
    upload: suspend (bytes: ByteArray, purpose: String) -> String,
    launch: (suspend () -> Unit) -> Unit,
    onUploading: (Boolean) -> Unit,
    onError: (Throwable) -> Unit,
): OwnerPickImage {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<Pair<OwnerPhotoPurpose, (String) -> Unit>?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val target = pending ?: return@rememberLauncherForActivityResult
        pending = null
        if (uri == null) return@rememberLauncherForActivityResult
        launch {
            onUploading(true)
            try {
                val bytes = withContext(Dispatchers.IO) { shrinkToJpeg(context, uri) }
                val url = upload(bytes, target.first.name)
                target.second(url)
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                onError(error)
            } finally {
                onUploading(false)
            }
        }
    }
    return remember(launcher) {
        val picker: OwnerPickImage = { purpose, _, onSelected ->
            pending = purpose to onSelected
            launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        picker
    }
}

/** 긴 변 1600px 이하 JPEG 로 줄임 (서버 제한 10MB, 데이터도 아낌). 사진 회전 정보도 반영 */
private fun shrinkToJpeg(context: Context, uri: Uri): ByteArray {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw java.io.IOException("사진을 읽지 못했어요.")
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
    var bitmap = resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: throw java.io.IOException("사진을 읽지 못했어요.")
    val rotation = runCatching {
        resolver.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees() } ?: 0
    }.getOrDefault(0)
    val scale = MAX_SIDE.toFloat() / maxOf(bitmap.width, bitmap.height)
    if (rotation != 0 || scale < 1f) {
        val matrix = Matrix().apply {
            if (scale < 1f) postScale(scale, scale)
            if (rotation != 0) postRotate(rotation.toFloat())
        }
        val turned = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (turned != bitmap) bitmap.recycle()
        bitmap = turned
    }
    return ByteArrayOutputStream().use { out ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
        bitmap.recycle()
        out.toByteArray()
    }
}

private fun ExifInterface.rotationDegrees(): Int = when (getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
    ExifInterface.ORIENTATION_ROTATE_90 -> 90
    ExifInterface.ORIENTATION_ROTATE_180 -> 180
    ExifInterface.ORIENTATION_ROTATE_270 -> 270
    else -> 0
}

// ── URL 이미지 표시 ─────────────────────────────

private val imageCache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

/** 서버 이미지 URL 을 받아 비트맵으로 (실패하면 null). 화면에 맞게 최대 1024px 로 줄여 읽음 */
internal suspend fun loadRemoteBitmap(url: String): ImageBitmap? {
    imageCache.get(url)?.let { return it.asImageBitmap() }
    return withContext(Dispatchers.IO) {
        runCatching {
            val bytes = (URI(url).toURL().openConnection() as HttpURLConnection).run {
                try {
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    setRequestProperty("ngrok-skip-browser-warning", "true")
                    if (responseCode !in 200..299) return@runCatching null
                    inputStream.use { it.readBytes() }
                } finally {
                    disconnect()
                }
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1024) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                ?.also { imageCache.put(url, it) }?.asImageBitmap()
        }.getOrNull()
    }
}

/** OwnerScreen 의 imageContent 로 넘김: http 주소면 내려받아 보여 주고, 아니면 기본 자리 표시 */
internal val ownerRemoteImage: OwnerImageContent = { url, description, modifier ->
    RemoteImage(url, description, modifier)
}

@Composable
internal fun RemoteImage(url: String, description: String, modifier: Modifier) {
    val bitmap by produceState<ImageBitmap?>(null, url) {
        value = if (url.startsWith("http")) loadRemoteBitmap(url) else null
    }
    val image = bitmap
    if (image == null) OwnerImagePlaceholder(url, description, modifier)
    else Image(image, description, modifier, contentScale = ContentScale.Crop)
}
