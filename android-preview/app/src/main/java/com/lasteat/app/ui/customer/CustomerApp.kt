package com.lasteat.app.ui.customer

import androidx.compose.foundation.gestures.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.platform.LocalDensity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lasteat.app.ui.customer.CustomerColors as C
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 손님 앱. 지도와 목록은 같은 주변 식당 API 결과를 씁니다. (김우중)
 * 동네·로그인·사장님 이동·혜택/My 탭·마감할인 예약은 온보딩(AppRoot)에서 이어집니다. (김보성)
 * 매개변수는 모두 기본값이 있어 단독 실행도 됩니다.
 */
@Composable
fun CustomerPreviewApp(
    neighborhood: String = "숭실대",
    startLat: Double = CampusLat,
    startLng: Double = CampusLng,
    signedIn: Boolean = true,
    nickname: String = "",
    onNeighborhoodClick: () -> Unit = {},
    onLogin: () -> Unit = {},
    ownerMenuTitle: String = "우리 식당 등록하기",
    onOwnerClick: () -> Unit = {},
    onResetOnboarding: (() -> Unit)? = null,
    auth: CustomerAuth? = null,
    onOpenTerm: (String) -> Unit = {},
) {
    var destination by rememberSaveable { mutableStateOf("explore") }
    // 서버: 마감할인·예약·저장·내 정보 (김보성). 가게·할인 공지는 아래 NearbyStoreApi (김우중)
    val customerApi = remember(auth) { CustomerApi(auth).also { ClosingDealRepository.api = it } }
    var serverNickname by remember { mutableStateOf<String?>(null) }
    val appScope = rememberCoroutineScope()
    val appContext = androidx.compose.ui.platform.LocalContext.current
    var askLogin by remember { mutableStateOf(false) }
    // 마감할인·예약 화면
    var dealId by rememberSaveable { mutableStateOf<Long?>(null) }
    var reservationId by rememberSaveable { mutableStateOf<Long?>(null) }
    var justReserved by rememberSaveable { mutableStateOf(false) }
    var showReservations by rememberSaveable { mutableStateOf(false) }
    var benefitTab by rememberSaveable { mutableStateOf("마감할인") }
    var detailId by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("전체") }
    var results by rememberSaveable { mutableStateOf(false) }
    var fraction by rememberSaveable { mutableFloatStateOf(.29f) }
    var target by remember(startLat, startLng) {
        mutableStateOf<MapTarget?>(
            if (startLat == CampusLat && startLng == CampusLng) null else MapTarget(startLat, startLng, 0L),
        )
    }
    var selectedId by rememberSaveable { mutableStateOf("") }
    var savedIds by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val nearbyApi = remember { NearbyStoreApi() }
    var restaurants by remember { mutableStateOf(emptyList<PreviewRestaurant>()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadFailed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    val center = target
    LaunchedEffect(center, retry) {
        launch { ClosingDealRepository.refreshDeals(center?.lat ?: startLat, center?.lng ?: startLng) }
        isLoading = true
        loadFailed = false
        restaurants = emptyList()
        try {
            restaurants = nearbyApi.load(center?.lat ?: CampusLat, center?.lng ?: CampusLng)
            if (restaurants.none { it.id == selectedId }) selectedId = ""
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: java.io.IOException) {
            loadFailed = true
        } catch (_: org.json.JSONException) {
            loadFailed = true
        } finally {
            isLoading = false
        }
    }
    // 로그인했으면 서버의 저장 목록·내 예약·닉네임을 불러옴, 로그아웃하면 비움
    LaunchedEffect(signedIn, auth) {
        if (!signedIn || auth == null) {
            savedIds = emptyList(); serverNickname = null
            ClosingDealRepository.clearReservations()
            return@LaunchedEffect
        }
        runCatching { customerApi.bookmarkIds() }.onSuccess { savedIds = it }
        runCatching { customerApi.nickname() }.onSuccess { serverNickname = it }
        ClosingDealRepository.refreshReservations()
    }
    val toggle: (String) -> Unit = toggle@{ id ->
        if (!signedIn) { askLogin = true; return@toggle } // 비로그인은 저장 대신 로그인 안내
        val save = id !in savedIds
        savedIds = if (save) savedIds + id else savedIds - id // 화면 먼저 바꾸고
        val fromServer = restaurants.firstOrNull { it.id == id }?.fromServer == true
        if (auth != null && fromServer) appScope.launch {
            try {
                customerApi.setBookmark(id, save)                 // 서버에 저장
            } catch (_: java.io.IOException) {
                savedIds = if (save) savedIds - id else savedIds + id // 실패하면 되돌림
                android.widget.Toast.makeText(appContext, "저장하지 못했어요. 잠시 후 다시 시도해 주세요.", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    val filtered = restaurants.filter { item ->
        item.matchesBenefit(category) &&
            (query.isBlank() || query.trim().split(Regex("\\s+")).all { term ->
                "${item.name} ${item.description} ${item.category} ${item.benefit} ${item.offers.joinToString(" ") { it.title }}".contains(term,ignoreCase = true)
            })
    }.map { it.forFilter(category) }
    BackHandler(reservationId != null || dealId != null || showReservations || detailId != null || results) {
        when {
            reservationId != null -> { reservationId = null; justReserved = false }
            dealId != null -> dealId = null
            showReservations -> showReservations = false
            detailId != null -> detailId = null
            else -> { results = false; fraction = .29f; query = "" }
        }
    }
    CustomerTheme {
        Column(Modifier.fillMaxSize().background(Color.White).windowInsetsPadding(WindowInsets.systemBars)
            .imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.fillMaxSize().widthIn(max = 600.dp)) {
                if (reservationId != null) {
                    ReservationDetail(reservationId!!, justReserved) { reservationId = null; justReserved = false }
                } else if (dealId != null) {
                    ClosingDealDetail(
                        dealId = dealId!!,
                        signedIn = signedIn,
                        onNeedLogin = { askLogin = true },
                        onReserved = { id -> reservationId = id; justReserved = true; dealId = null },
                        onOpenReservation = { id -> reservationId = id; justReserved = false },
                        onBack = { dealId = null },
                    )
                } else if (showReservations) {
                    MyReservations(
                        open = { id -> reservationId = id; justReserved = false },
                        onBack = { showReservations = false },
                        onBrowseDeals = { showReservations = false; destination = "benefits"; benefitTab = "마감할인" },
                    )
                } else if (detailId != null) {
                    val item = restaurants.firstOrNull { it.id == detailId }
                    if (item == null) LaunchedEffect(detailId) { detailId = null } else RestaurantDetail(item, item.id in savedIds, { toggle(item.id) }, { detailId = null })
                } else {
                    Box(Modifier.weight(1f)) {
                        if (destination == "saved") {
                            if (signedIn) SavedPage(restaurants, savedIds, toggle, { detailId = it }, neighborhood, onNeighborhoodClick)
                            else GuestSavedPage(neighborhood, onNeighborhoodClick, onLogin)
                        }
                        else if (destination == "benefits") BenefitsPage(neighborhood, onNeighborhoodClick, restaurants,
                            { detailId = it }, benefitTab, { benefitTab = it }, { dealId = it })
                        else if (destination == "my") MyPage(
                            neighborhood, onNeighborhoodClick, signedIn, nickname.ifBlank { serverNickname.orEmpty() }, savedIds.size, onLogin,
                            { destination = "saved" }, ownerMenuTitle, onOwnerClick, onResetOnboarding,
                            onReservations = { if (signedIn) showReservations = true else askLogin = true },
                            onTerms = onOpenTerm,
                        )
                        else BoxWithConstraints(Modifier.fillMaxSize()) {
                            val heightPx = with(LocalDensity.current) { maxHeight.toPx() }.coerceAtLeast(1f)
                            val gripHeight = 36.dp
                            val panelHeight by animateDpAsState(gripHeight + (maxHeight - gripHeight) * fraction,
                                animationSpec = tween(if (fraction == 0f) 180 else 60), label = "식당 목록 높이")
                            val listScroll = rememberScrollState()
                            fun resize(delta: Float): Float {
                                val old = fraction
                                fraction = (old - delta / heightPx).coerceIn(0f, .62f)
                                return (old - fraction) * heightPx
                            }
                            val connection = remember(heightPx, listScroll) {
                                object : NestedScrollConnection {
                                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                                        if (source != NestedScrollSource.UserInput || listScroll.value != 0) return Offset.Zero
                                        return Offset(0f, resize(available.y))
                                    }
                                }
                            }
                            Box(Modifier.fillMaxSize().padding(bottom = panelHeight).pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(false, PointerEventPass.Initial)
                                    do {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        if (event.changes.size > 1 || event.changes.any {
                                            (it.position - down.position).getDistance() > viewConfiguration.touchSlop
                                        }) fraction = 0f
                                    } while (event.changes.any { it.pressed })
                                }
                            }) {
                                PreviewMap(filtered, selectedId, target, {
                                    selectedId = it; results = true; fraction = .29f
                                }, Modifier.fillMaxSize())
                            }
                            Column(Modifier.fillMaxWidth().padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.padding(end = 52.dp)) {
                                    SearchBar(query, { query = it }, { results = true; fraction = .29f })
                                }
                                BenefitFilters(category, { category = it; results = true; fraction = .29f })
                            }
                            Box(Modifier.align(Alignment.TopEnd).padding(14.dp)) { CurrentLocationButton { target = it } }
                            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                .height(panelHeight).background(Color.White)) {
                                Box(Modifier.fillMaxWidth().height(gripHeight)
                                    .semantics { contentDescription = "식당 목록 손잡이" }
                                    .draggable(rememberDraggableState { resize(it) }, Orientation.Vertical,
                                        onDragStopped = { velocity ->
                                            fraction = when {
                                                velocity > 950f -> 0f
                                                fraction > .45f -> .62f
                                                fraction > .055f || velocity < -450f -> .29f
                                                else -> 0f
                                            }
                                        })
                                    .clickable { fraction = if (fraction == 0f) .29f else 0f }, contentAlignment = Alignment.Center) {
                                    Box(Modifier.size(42.dp, 4.dp).background(C.Line, RoundedCornerShape(2.dp)))
                                }
                                if (panelHeight > gripHeight) Column(Modifier.nestedScroll(connection).verticalScroll(listScroll)) {
                                    when {
                                        isLoading -> Text("주변 식당을 불러오는 중이에요.", Modifier.padding(20.dp))
                                        loadFailed -> Column(Modifier.padding(horizontal = 20.dp)) {
                                            Text("주변 식당을 불러오지 못했어요.")
                                            TextButton(onClick = { retry++ }) { Text("다시 시도") }
                                        }
                                        else -> ResultsPage(filtered, selectedId, savedIds, toggle, { detailId = it },
                                            fraction > .5f, { fraction = if (fraction > .5f) .29f else .62f },
                                            noNearbyStores = restaurants.isEmpty())
                                    }
                                }
                            }
                        }
                        CustomerNavigation(destination == "saved",
                            { destination = "explore" }, { destination = "saved" })
                    }
                    CustomerNavigation(listOf("explore", "benefits", "saved", "my").indexOf(destination).coerceAtLeast(0)) { index ->
                        destination = listOf("explore", "benefits", "saved", "my")[index]
                        results = false
                    }
                }
            }
            val editing = restaurant(editingId)
            if (editing != null || creatingList) {
                val current = library.entries.find { it.restaurant.id == editing?.id }?.listName
                SavedListSheet(library, editing?.name, current,
                    dismiss = { editingId = null; creatingList = false },
                    confirm = { name ->
                        if (editing == null) {
                            updateLibrary(library.copy(names = library.names + name))
                            selectedList = name
                        } else updateLibrary(library.save(editing, name))
                        editingId = null
                        creatingList = false
                    },
                    remove = {
                        updateLibrary(library.copy(entries = library.entries.filterNot { it.restaurant.id == editing?.id }))
                        editingId = null
                    })
            }
        }
        if (askLogin) AlertDialog(onDismissRequest = { askLogin = false },
            title = { Label("로그인이 필요해요", 20, bold = true) },
            text = { Label("식당 저장과 마감할인 예약은 카카오로 로그인한 뒤 이용할 수 있어요.", 14, C.Body) },
            confirmButton = { TextButton(onClick = { askLogin = false; onLogin() }) { Text("카카오로 로그인") } },
            dismissButton = { TextButton(onClick = { askLogin = false }) { Text("나중에") } })
    }
}

@Composable
private fun SearchBar(query: String, onQuery: (String) -> Unit, onSearch: () -> Unit,
    results: Boolean = false, onBack: () -> Unit = {}) {
    val keyboard = LocalSoftwareKeyboardController.current
    Row(if(results) Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 12.dp) else Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically) {
        if(results) AssetButton(ResultsAssets.ArrowLeft,"검색 닫기",22.dp,onBack)
        Row(Modifier.weight(1f).height(if(results) 44.dp else 50.dp)
            .then(if(!results) Modifier.shadow(4.dp,RoundedCornerShape(16.dp)) else Modifier)
            .background(if(results) Color(0xFFF2F4EF) else Color.White,RoundedCornerShape(16.dp))
            .padding(horizontal = 15.dp), verticalAlignment = Alignment.CenterVertically) {
            if(!results) { AssetIcon(NearbyAssets.Search,22.dp); Spacer(Modifier.width(10.dp)) }
            BasicTextField(query, onQuery, Modifier.weight(1f), singleLine = true,
                textStyle = TextStyle(color = C.Ink,fontSize = 14.sp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); onSearch() }),
                decorationBox = { field ->
                    Box { if(query.isEmpty()) Label("식당이나 혜택을 검색하세요",14,C.Muted); field() }
                })
            if(query.isNotEmpty()) AssetButton(ResultsAssets.X,"검색어 지우기",16.dp) { onQuery("") }
            else if(!results) AssetButton(NearbyAssets.ArrowRight,"검색",16.dp) { keyboard?.hide(); onSearch() }
        }
    }
}

@Composable
private fun BenefitFilters(category: String, onCategory: (String) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        benefitFilters.forEach {
            FilterChipUi(it,category == it,{ onCategory(it) })
        }
    }
}

@Composable
private fun ResultsPage(items: List<PreviewRestaurant>, selected: String, saved: List<String>,
    toggle: (String) -> Unit, open: (String) -> Unit, expanded: Boolean, expand: () -> Unit, noNearbyStores: Boolean) {
    Column(Modifier.fillMaxWidth().background(Color.White,RoundedCornerShape(topStart = 24.dp,topEnd = 24.dp))) {
        Column(Modifier.padding(horizontal = 20.dp),verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                Label("주변 식당",18,bold = true); Label("  ${items.size}",15,C.Green,true)
                Spacer(Modifier.weight(1f)); Label("가까운 순",12,C.Body); AssetIcon(ResultsAssets.ChevronDown,14.dp)
            }
            if(items.isEmpty()) Column(Modifier.fillMaxWidth().padding(vertical = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                AssetIcon(NearbyAssets.Search,28.dp); Spacer(Modifier.height(12.dp))
                Label(if (noNearbyStores) "주변 식당이 없어요" else "검색 결과가 없어요",18,bold = true)
                if (!noNearbyStores) Label("다른 검색어나 카테고리를 선택해 보세요",12,C.Muted)
            }
            val ordered = items.sortedBy { if(it.id == selected) -1 else it.distance }
            ordered.forEachIndexed { index,item ->
                if(index == 0) Column(Modifier.fillMaxWidth().border(1.5.dp,C.Green,RoundedCornerShape(16.dp))
                    .background(Color(0xFFF8FBF6),RoundedCornerShape(16.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    RestaurantCard(item,item.id in saved,{toggle(item.id)},{open(item.id)})
                    Row(Modifier.fillMaxWidth().height(35.dp).background(C.LightGreen,RoundedCornerShape(8.dp))
                        .clickable { open(item.id) }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Label("${item.name} 상세정보 보기",12,C.Green,true,Modifier.weight(1f))
                        AssetIcon(ResultsAssets.ArrowRight,16.dp)
                    }
                } else if(expanded || index == 1) {
                    RestaurantCard(item,item.id in saved,{toggle(item.id)},{open(item.id)},
                        photo = if(item.id == "103" && !item.photo.startsWith("http")) ResultsAssets.NoodleDishPhoto else item.photo)
                    if(item.id == "103") Label("담백한 멸치육수와 매일 뽑는 생면",11,C.Muted)
                }
            }
            Row(Modifier.fillMaxWidth().height(42.dp).clickable(onClick = expand),
                horizontalArrangement = Arrangement.Center,verticalAlignment = Alignment.CenterVertically) {
                AssetIcon(ResultsAssets.List,17.dp); Spacer(Modifier.width(6.dp))
                Label(if(expanded) "목록 줄이기" else "목록 더보기",12,C.Green,true)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SavedPage(restaurants: List<PreviewRestaurant>, saved: List<String>, toggle: (String) -> Unit, open: (String) -> Unit,
    neighborhood: String = "숭실대", onNeighborhood: () -> Unit = {}) {
    var filter by rememberSaveable { mutableStateOf("전체") }
    var reverse by rememberSaveable { mutableStateOf(false) }
    var showCollectionDialog by remember { mutableStateOf(false) }
    val allSaved = restaurants.filter { it.id in saved }
    val items = allSaved.filter { it.matchesBenefit(filter) &&
        (collection == null || it.collection == collection) }.map { it.forFilter(filter) }.let { if(reverse) it.reversed() else it }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        BrandHeader(true, neighborhood, onNeighborhood)
        Column(Modifier.fillMaxWidth().height(80.dp).padding(horizontal = 20.dp,vertical = 12.dp)) {
            Label("저장",24,bold = true); Spacer(Modifier.height(3.dp)); Label("다음에 갈 맛집, 한곳에 모아두세요",12,C.Muted)
        }
        Column(Modifier.fillMaxWidth().height(120.dp).padding(horizontal = 20.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().height(20.dp),verticalAlignment = Alignment.CenterVertically) {
                Label("내 목록",14,bold = true); Label(" ${library.names.size}",14,C.Green,true); Spacer(Modifier.weight(1f))
                Text("＋ 새 목록", Modifier.clickable(onClick = create), color = C.Green)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChipUi("모든 목록", selected == null, { select(null) })
                library.names.forEach { title ->
                    FilterChipUi("$title (${library.entries.count { it.listName == title }})", selected == title, { select(title) })
                }
            }
        }
        SectionBreak()
        Row(Modifier.fillMaxWidth().height(56.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            benefitFilters.forEach { label ->
                FilterChipUi(if(label == "전체") "전체 ${allSaved.size}" else label,filter == label,{filter = label})
            }
        }
        Row(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 20.dp),verticalAlignment = Alignment.CenterVertically) {
            Label("저장한 식당",13,bold = true); Label(" ${items.size}",13,C.Green,true)
            Spacer(Modifier.weight(1f))
            Row(Modifier.clickable { reverse = !reverse },verticalAlignment = Alignment.CenterVertically) {
                Label(if(reverse) "오래된 저장순" else "최근 저장순",11,C.Muted); AssetIcon(SavedAssets.Icon7,14.dp)
            }
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            if(items.isEmpty()) Column(Modifier.fillMaxWidth().padding(vertical = 60.dp),horizontalAlignment = Alignment.CenterHorizontally) {
                AssetIcon(NearbyAssets.Bookmark1,32.dp); Spacer(Modifier.height(12.dp))
                Label("아직 저장한 식당이 없어요",18,bold = true); Label("마음에 드는 식당의 저장 아이콘을 눌러보세요",12,C.Muted)
            }
            items.forEach { item ->
                RestaurantCard(item,true,{toggle(item.id)},{open(item.id)},Modifier.height(124.dp),true, listName = membership[item.id])
                HorizontalDivider(color = C.Line)
            }
        }
    }
}
