package com.lasteat.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal class OwnerStoreSelectionViewModel(
    private val api: KakaoPlaceApi = KakaoPlaceApi(),
) : ViewModel() {
    var query by mutableStateOf("")
    var places by mutableStateOf<List<KakaoPlace>>(emptyList())
        private set
    var selected by mutableStateOf<SelectedStore?>(null)
        private set
    var isSearching by mutableStateOf(false)
        private set
    var hasSearched by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    private var searchJob: Job? = null
    private var generation = 0

    fun search(name: String = query, lat: Double? = null, lng: Double? = null) {
        if (name.isBlank()) {
            message = "가게 이름이나 주소를 입력해 주세요."
            return
        }
        val version = ++generation
        searchJob?.cancel()
        query = name
        selected = null
        places = emptyList()
        message = null
        isSearching = true
        hasSearched = true
        searchJob = viewModelScope.launch {
            try {
                places = api.search(name, lat, lng)
            } catch (error: CancellationException) {
                throw error
            } catch (error: IOException) {
                message = if (error is KakaoSearchException && error.status in listOf(401, 403)) {
                    "장소 검색 권한을 확인해 주세요."
                } else {
                    "가게를 검색하지 못했어요. 잠시 후 다시 시도해 주세요."
                }
            } finally {
                if (version == generation) isSearching = false
            }
        }
    }

    fun select(place: KakaoPlace) {
        if (selected?.place?.id == place.id) return
        generation++
        searchJob?.cancel()
        isSearching = false
        selected = SelectedStore(place)
        message = null
    }

    fun selectPosition(lat: Double, lng: Double) {
        val version = ++generation
        searchJob?.cancel()
        val place = KakaoPlace("position:$lat,$lng", "", "", "", "", lat, lng)
        places = listOf(place)
        selected = SelectedStore(place)
        message = null
        isSearching = true
        searchJob = viewModelScope.launch {
            try {
                val address = api.addressAt(lat, lng)
                val current = selected
                if (version == generation && current?.place?.id == place.id) {
                    val updated = current.place.copy(address = current.place.address.ifBlank { address })
                    selected = current.copy(place = updated)
                    places = listOf(updated)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: IOException) {
                if (version == generation) {
                    message = "주소를 불러오지 못했어요. 가게 주소를 직접 입력해 주세요."
                }
            } finally {
                if (version == generation) isSearching = false
            }
        }
    }

    fun edit(store: SelectedStore) {
        selected = store
        message = null
    }

    fun clearSelection() {
        generation++
        searchJob?.cancel()
        isSearching = false
        if (selected?.place?.id?.startsWith("position:") == true) {
            places = emptyList()
            hasSearched = false
        }
        selected = null
        message = null
    }

    fun confirmSelection(): Boolean {
        val store = selected
        message = if (store == null) "가게를 선택해 주세요." else store.validationError()
        return message == null
    }
}
