package com.lasteat.app.ui.customer

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.google.gson.Gson

internal data class SavedEntry(val restaurant: PreviewRestaurant, val listName: String)
internal data class SavedLibrary(
    val names: List<String> = listOf("기본 목록"),
    val entries: List<SavedEntry> = emptyList(),
) {
    fun save(item: PreviewRestaurant, name: String) = copy(
        names = (names + name).distinct(),
        entries = listOf(SavedEntry(item, name)) + entries.filterNot { it.restaurant.id == item.id },
    )
}

internal class SavedLibraryStorage(context: Context) {
    private val prefs = context.getSharedPreferences("customer_saved_lists", Context.MODE_PRIVATE)
    private val gson = Gson()
    fun read(): SavedLibrary = prefs.getString("library_v1", null)?.let {
        gson.fromJson(it, SavedLibrary::class.java)
    } ?: SavedLibrary()

    fun write(library: SavedLibrary) {
        prefs.edit().putString("library_v1", gson.toJson(library)).apply()
    }
}

@Composable
internal fun SavedListDialog(names: List<String>, restaurantName: String?, current: String?,
    dismiss: () -> Unit, confirm: (String) -> Unit, remove: () -> Unit) {
    var creating by rememberSaveable { mutableStateOf(restaurantName == null) }
    var selected by rememberSaveable { mutableStateOf(current ?: names.first()) }
    var input by rememberSaveable { mutableStateOf("") }
    val name = input.trim()
    val duplicate = names.any { it.equals(name, ignoreCase = true) }
    AlertDialog(onDismissRequest = dismiss,
        title = { Text(if (restaurantName == null) "새 목록 만들기" else "저장할 목록 선택") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                restaurantName?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
                if (restaurantName != null) {
                    names.forEach { list ->
                        Row(Modifier.fillMaxWidth().selectable(!creating && selected == list, role = Role.RadioButton) {
                            creating = false
                            selected = list
                        }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = !creating && selected == list, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(list)
                        }
                    }
                    TextButton(onClick = { creating = true }) { Text("+ 새 목록 만들기") }
                }
                if (creating) {
                    OutlinedTextField(input, { input = it }, label = { Text("목록 이름") },
                        singleLine = true, isError = duplicate, modifier = Modifier.fillMaxWidth())
                    if (duplicate) Text("이미 있는 목록 이름이에요.", color = MaterialTheme.colorScheme.error)
                }
                if (current != null) TextButton(onClick = remove) { Text("저장 해제") }
            }
        },
        confirmButton = { TextButton(enabled = !creating || (name.isNotEmpty() && !duplicate),
            onClick = { confirm(if (creating) name else selected) }) {
            Text(if (restaurantName == null) "만들기" else "저장하기")
        } },
        dismissButton = { TextButton(onClick = dismiss) { Text("취소") } })
}
