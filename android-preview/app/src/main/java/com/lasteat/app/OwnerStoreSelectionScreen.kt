package com.lasteat.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.lasteat.app.ui.customer.CustomerTheme

@Composable
internal fun OwnerStoreSelectionScreen(
    selection: OwnerStoreSelectionViewModel,
    isSubmitting: Boolean,
    submitError: String?,
    onContinue: () -> Unit,
    onOwnerHome: () -> Unit,
    onClose: () -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    var mapCenter by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    val search = {
        keyboard?.hide()
        selection.search()
    }
    CustomerTheme {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().fillMaxSize().imePadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onClose, enabled = !isSubmitting) { Text("뒤로") }
                    Text("가게 선택", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onOwnerHome, enabled = !isSubmitting) { Text("내 가게 관리") }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = {
                            keyboard?.hide()
                            mapCenter?.let { (lat, lng) -> selection.selectPosition(lat, lng) }
                        },
                        enabled = !isSubmitting && mapCenter != null,
                    ) { Text("수동 추가") }
                }
                OutlinedTextField(
                    value = selection.query,
                    onValueChange = { selection.query = it },
                    label = { Text("가게 이름이나 주소 검색") },
                    singleLine = true,
                    enabled = !isSubmitting,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                    trailingIcon = {
                        TextButton(onClick = { search() }, enabled = !isSubmitting) { Text("검색") }
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp),
                )
                KakaoStoreMap(
                    places = selection.places,
                    selected = selection.selected?.place,
                    onSelect = { if (!isSubmitting) selection.select(it) },
                    onPoiSearch = { name, lat, lng ->
                        if (!isSubmitting) selection.search(name, lat, lng)
                    },
                    onPositionSelect = { lat, lng ->
                        if (!isSubmitting) selection.selectPosition(lat, lng)
                    },
                    onCenterChanged = { mapCenter = it },
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
                if (selection.isSearching || isSubmitting) LinearProgressIndicator(Modifier.fillMaxWidth())
                val error = submitError ?: selection.message
                if (error != null) {
                    Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
                }
                val store = selection.selected
                if (store == null) {
                    if (!selection.hasSearched) {
                        Text(
                            "가게 위치를 지도 중앙에 맞춘 뒤 수동 추가를 누르거나, 이름으로 검색해 주세요.",
                            modifier = Modifier.padding(16.dp),
                        )
                    } else if (!selection.isSearching && selection.places.isEmpty() && selection.message == null) {
                        Text("검색 결과가 없어요. 가게 이름이나 주소를 바꿔 주세요.", Modifier.padding(16.dp))
                    }
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 200.dp)) {
                        items(selection.places, key = { it.id }) { place ->
                            Column(
                                Modifier.fillMaxWidth().clickable(enabled = !isSubmitting) { selection.select(place) }
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                            ) {
                                Text(place.name, style = MaterialTheme.typography.titleMedium)
                                Text(place.address, style = MaterialTheme.typography.bodySmall)
                            }
                            HorizontalDivider()
                        }
                    }
                } else {
                    Column(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = store.place.address,
                            onValueChange = { selection.edit(store.copy(place = store.place.copy(address = it))) },
                            enabled = !isSubmitting,
                            label = { Text("가게 주소") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = store.storeName,
                            onValueChange = { selection.edit(store.copy(storeName = it)) },
                            enabled = !isSubmitting,
                            label = { Text("등록할 가게 이름") },
                            supportingText = { Text("1~30자") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            var categoriesOpen by remember { mutableStateOf(false) }
                            Box {
                                OutlinedButton(onClick = { categoriesOpen = true }, enabled = !isSubmitting) {
                                    Text(store.category?.title ?: "카테고리 선택")
                                }
                                DropdownMenu(expanded = categoriesOpen, onDismissRequest = { categoriesOpen = false }) {
                                    StoreCategory.entries.forEach { category ->
                                        DropdownMenuItem(
                                            text = { Text(category.title) },
                                            onClick = {
                                                selection.edit(store.copy(category = category))
                                                categoriesOpen = false
                                            },
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = selection::clearSelection, enabled = !isSubmitting) {
                                Text("다른 가게 선택")
                            }
                        }
                        Button(
                            onClick = { if (selection.confirmSelection()) onContinue() },
                            enabled = !isSubmitting,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(if (isSubmitting) "사업자 정보 확인 중" else "이 가게 등록") }
                    }
                }
            }
        }
    }
}
