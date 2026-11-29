package com.lasteat.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
internal fun BusinessCertificateDialog(
    certificate: BusinessCertificateViewModel,
    onClose: () -> Unit,
    onConfirmed: (BusinessCertificateInfo) -> Unit = {},
) {
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) certificate.read(uri)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        certificate.cameraResult(saved)
    }
    var showText by remember { mutableStateOf(false) }
    val close = {
        certificate.dismiss()
        onClose()
    }
    AlertDialog(
        modifier = Modifier.testTag("businessCertificateDialog"),
        onDismissRequest = close,
        title = { Text("사업자등록증 확인") },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("등록증 전체가 선명하게 보이는 사진을 선택해 주세요. 글자는 이 기기에서 읽어요.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        enabled = !certificate.isReading,
                        modifier = Modifier.weight(1f),
                    ) { Text("사진 선택") }
                    OutlinedButton(
                        onClick = {
                            certificate.prepareCamera()?.let { uri ->
                                try {
                                    camera.launch(uri)
                                } catch (_: android.content.ActivityNotFoundException) {
                                    certificate.cameraUnavailable()
                                } catch (_: SecurityException) {
                                    certificate.cameraUnavailable()
                                }
                            }
                        },
                        enabled = !certificate.isReading,
                        modifier = Modifier.weight(1f),
                    ) { Text("촬영") }
                }
                if (certificate.isReading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("등록증의 글자를 읽고 있어요.")
                }
                certificate.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                HorizontalDivider()
                Text("인식한 정보를 등록증과 비교해 확인해 주세요.", style = MaterialTheme.typography.bodySmall)
                val info = certificate.info
                OutlinedTextField(
                    value = info.businessNumber,
                    onValueChange = { value ->
                        certificate.edit(info.copy(businessNumber = value.filter { it in '0'..'9' }.take(10)))
                    },
                    label = { Text("사업자등록번호") },
                    supportingText = { Text("숫자 10자리") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    enabled = !certificate.isReading,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = info.openDate,
                    onValueChange = { value -> certificate.edit(info.copy(openDate = value.take(10))) },
                    label = { Text("개업연월일") },
                    supportingText = { Text("YYYY-MM-DD · 발급일과 구분해 주세요") },
                    enabled = !certificate.isReading,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = info.representativeName,
                    onValueChange = { value -> certificate.edit(info.copy(representativeName = value.take(30))) },
                    label = { Text("대표자 성명") },
                    enabled = !certificate.isReading,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (certificate.rawText.isNotBlank()) {
                    TextButton(onClick = { showText = !showText }) {
                        Text(if (showText) "인식한 원문 접기" else "인식한 원문 보기")
                    }
                    if (showText) Text(
                        certificate.rawText,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp)
                            .verticalScroll(rememberScrollState()).padding(4.dp),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (certificate.confirm()) {
                        val info = certificate.info
                        close()
                        onConfirmed(info)
                    }
                },
                enabled = !certificate.isReading,
            ) { Text("인식 내용 확인") }
        },
        dismissButton = { TextButton(onClick = close) { Text("닫기") } },
    )
}
