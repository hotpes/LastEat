package com.lasteat.app.ui.customer

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import com.lasteat.app.ui.customer.CustomerColors as C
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
internal fun SavedListSheet(library: SavedLibrary, restaurantName: String?, current: String?,
    dismiss: () -> Unit, confirm: (String) -> Unit, remove: () -> Unit) {
    var creating by rememberSaveable { mutableStateOf(restaurantName == null) }
    var selected by rememberSaveable { mutableStateOf(current ?: library.names.first()) }
    var input by rememberSaveable { mutableStateOf("") }
    val name = input.trim()
    val duplicate = library.names.any { it.equals(name, ignoreCase = true) }
    val enabled = !creating || (name.isNotEmpty() && !duplicate)
    val counts = remember(library.entries) { library.entries.groupingBy { it.listName }.eachCount() }
    BackHandler(onBack = dismiss)
    BoxWithConstraints(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.BottomCenter) {
        Spacer(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .38f))
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = dismiss))
        Surface(modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth().heightIn(max = maxHeight * .9f)
            .semantics { paneTitle = "저장 목록" }, color = Color.White,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 22.dp)) {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp)
                    .size(36.dp, 4.dp).background(C.Line, CircleShape))
                Row(Modifier.fillMaxWidth().padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        restaurantName?.let { Label(it, 13, C.Green, true) }
                        Label(if (creating) "새 목록 만들기" else "저장할 목록 선택", 23, C.Ink, true)
                    }
                    IconButton(onClick = dismiss) { AssetIcon(ResultsAssets.X, 20.dp, "닫기") }
                }
                Spacer(Modifier.height(16.dp))
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (creating) {
                        OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth(),
                            label = { Text("목록 이름") }, singleLine = true, isError = duplicate,
                            shape = RoundedCornerShape(14.dp))
                        if (duplicate) Text("이미 있는 목록 이름이에요.", color = MaterialTheme.colorScheme.error)
                        if (restaurantName != null) TextButton(onClick = { creating = false }) { Text("기존 목록 선택") }
                    } else {
                        library.names.forEach { list ->
                            val active = list == selected
                            val shape = RoundedCornerShape(14.dp)
                            Row(Modifier.fillMaxWidth().clip(shape)
                                .background(if (active) C.LightGreen else Color.White)
                                .border(1.dp, if (active) C.Green else C.Line, shape)
                                .selectable(active, role = Role.RadioButton) { selected = list }
                                .padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(38.dp).background(if (active) Color.White else C.Section,
                                    RoundedCornerShape(10.dp)), Alignment.Center) { AssetIcon(NearbyAssets.Bookmark1, 19.dp) }
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    Label(list, 15, C.Ink, true)
                                    Label("식당 ${counts[list] ?: 0}곳", 12, C.Muted)
                                }
                                Box(Modifier.size(22.dp).background(if (active) C.Green else Color.White, CircleShape)
                                    .border(1.dp, if (active) C.Green else C.Line, CircleShape), Alignment.Center) {
                                    if (active) Label("✓", 14, Color.White, true)
                                }
                            }
                        }
                        TextButton(onClick = { creating = true }) { Text("＋ 새 목록 만들기") }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (current != null) TextButton(onClick = remove) { Text("저장 해제", color = C.Body) }
                    Button(onClick = { confirm(if (creating) name else selected) }, enabled = enabled,
                        shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).height(50.dp)) {
                        Text(if (restaurantName == null) "목록 만들기" else "저장하기")
                    }
                }
            }
        }
    }
}
