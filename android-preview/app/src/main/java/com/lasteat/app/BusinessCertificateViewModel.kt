package com.lasteat.app

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

internal class BusinessCertificateViewModel(application: Application) : AndroidViewModel(application) {
    var info by mutableStateOf(BusinessCertificateInfo())
        private set
    var rawText by mutableStateOf("")
        private set
    var isReading by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var confirmedInfo by mutableStateOf<BusinessCertificateInfo?>(null)
        private set

    private var readJob: Job? = null
    private var cameraFile: File? = null
    private var readVersion = 0

    fun prepareCamera(): Uri? {
        releaseCamera()
        return try {
            val app = getApplication<Application>()
            val folder = File(app.cacheDir, "business-certificates").apply {
                if (!mkdirs() && !isDirectory) throw IOException("Could not create camera cache")
            }
            val photo = File.createTempFile("certificate-", ".jpg", folder)
            cameraFile = photo
            FileProvider.getUriForFile(app, app.packageName + ".certificate-files", photo)
        } catch (_: IOException) {
            message = "카메라를 열지 못했어요. 사진을 선택해 주세요."
            null
        }
    }

    fun cameraResult(saved: Boolean) {
        val photo = cameraFile
        if (saved && photo != null) {
            val app = getApplication<Application>()
            read(FileProvider.getUriForFile(app, app.packageName + ".certificate-files", photo))
        } else {
            releaseCamera()
        }
    }

    fun cameraUnavailable() {
        releaseCamera()
        message = "카메라를 열지 못했어요. 사진을 선택해 주세요."
    }

    fun read(uri: Uri) {
        val version = ++readVersion
        val capturedFile = cameraFile
        readJob?.cancel()
        info = BusinessCertificateInfo()
        confirmedInfo = null
        rawText = ""
        message = null
        isReading = true
        readJob = viewModelScope.launch {
            try {
                val result = recognize(uri)
                rawText = result.first
                info = BusinessCertificateParser.parse(result.second)
                message = when {
                    rawText.isBlank() -> "글자를 찾지 못했어요. 밝고 선명한 사진으로 다시 선택해 주세요."
                    info.validationError() != null -> "인식하지 못한 항목을 등록증과 비교해 직접 입력해 주세요."
                    else -> null
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                message = "사진을 읽지 못했어요. 다른 사진을 선택하거나 직접 입력해 주세요."
            } finally {
                if (version == readVersion) isReading = false
                capturedFile?.delete()
                if (cameraFile === capturedFile) cameraFile = null
            }
        }
    }

    fun edit(value: BusinessCertificateInfo) {
        info = value
        confirmedInfo = null
        message = null
    }

    fun confirm(): Boolean {
        val normalized = info.copy(representativeName = info.representativeName.trim())
        message = normalized.validationError()
        if (message != null) return false
        info = normalized
        confirmedInfo = normalized
        rawText = ""
        return true
    }

    fun dismiss() {
        readVersion++
        readJob?.cancel()
        readJob = null
        isReading = false
        rawText = ""
        message = null
        releaseCamera()
    }

    private suspend fun recognize(uri: Uri): Pair<String, List<CertificateTextLine>> =
        withContext(Dispatchers.IO) {
            val image = InputImage.fromFilePath(getApplication<Application>(), uri)
            val recognizer = TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
            suspendCancellableCoroutine { continuation ->
                val task = try {
                    recognizer.process(image)
                } catch (error: Exception) {
                    recognizer.close()
                    continuation.resumeWithException(error)
                    return@suspendCancellableCoroutine
                }
                task.addOnCompleteListener {
                    try {
                        if (continuation.isActive) {
                            if (task.isSuccessful) {
                                val result = task.result
                                val lines = result.textBlocks.flatMap { block ->
                                    block.lines.mapNotNull { line ->
                                        val box = line.boundingBox ?: return@mapNotNull null
                                        CertificateTextLine(line.text, box.left, box.top, box.right, box.bottom)
                                    }
                                }
                                continuation.resume(result.text to lines)
                            } else {
                                continuation.resumeWithException(task.exception ?: IOException("OCR failed"))
                            }
                        }
                    } finally {
                        recognizer.close()
                    }
                }
            }
        }

    private fun releaseCamera() {
        cameraFile?.delete()
        cameraFile = null
    }

    override fun onCleared() {
        releaseCamera()
        super.onCleared()
    }
}
