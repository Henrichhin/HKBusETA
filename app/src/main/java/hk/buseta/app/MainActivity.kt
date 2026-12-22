package hk.buseta.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import hk.buseta.app.data.BusOperator
import hk.buseta.app.data.BusRouteItem
import hk.buseta.app.data.BusStopItem
import hk.buseta.app.data.EtaEntry
import hk.buseta.app.ui.BusEtaUiState
import hk.buseta.app.ui.BusEtaViewModel
import hk.buseta.app.ui.components.LiveEtaPulseDot
import hk.buseta.app.ui.components.MainTab
import hk.buseta.app.ui.components.NeoBadge
import hk.buseta.app.ui.components.NeoBrutalCard
import hk.buseta.app.ui.components.NeoFloatingBottomBar
import hk.buseta.app.ui.components.RouteMapViewer
import hk.buseta.app.ui.theme.NeoColors

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HKBusEtaApp()
        }
    }
}

@Composable
fun HKBusEtaApp(vm: BusEtaViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()
    var selectedTab by remember { mutableStateOf(MainTab.ROUTES) }
    var autoHideBottomBar by remember { mutableStateOf(true) }
    var isBottomBarVisible by remember { mutableStateOf(true) }

    val nestedScrollConnection = remember(autoHideBottomBar) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!autoHideBottomBar) {
                    if (!isBottomBarVisible) isBottomBarVisible = true
                    return Offset.Zero
                }
                if (available.y < -8f && isBottomBarVisible) {
                    isBottomBarVisible = false
                } else if (available.y > 8f && !isBottomBarVisible) {
                    isBottomBarVisible = true
                }
                return Offset.Zero
            }
        }
    }

    BackHandler(enabled = state.selectedRoute != null) {
        vm.closeRoute()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NeoColors.CreamBg)
            .statusBarsPadding()
            .nestedScroll(nestedScrollConnection)
    ) {
        AnimatedContent(
            targetState = state.selectedRoute,
            transitionSpec = {
                if (targetState != null) {
                    (slideInHorizontally { it / 3 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally { -it / 4 } + fadeOut(tween(180)))
                } else {
                    (slideInHorizontally { -it / 4 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally { it / 3 } + fadeOut(tween(180)))
                }
            },
            label = "routeDetailTransition"
        ) { activeRoute ->
            if (activeRoute != null) {
                RouteDetailScreen(
                    route = activeRoute,
                    state = state,
                    onBack = vm::closeRoute,
                    onToggleStop = vm::toggleStopEta,
                    onRefreshStop = vm::refreshCurrentEta
                )
            } else {
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                    },
                    label = "mainTabTransition"
                ) { tab ->
                    when (tab) {
                        MainTab.ROUTES -> RouteListScreen(
                            state = state,
                            onSearchChange = vm::onSearchQueryChange,
                            onSelectOperator = vm::onSelectOperator,
                            onRouteClick = vm::openRoute,
                            onRetry = vm::loadRoutes
                        )
                        MainTab.NEARBY -> PlaceholderTabScreen(
                            title = "附近站點",
                            subtitle = "開啟定位後自動顯示最近九巴及城巴站",
                            accentColor = NeoColors.NeoCyan
                        )
                        MainTab.FAVORITES -> PlaceholderTabScreen(
                            title = "我的收藏",
                            subtitle = "將常用路線及巴士站釘選喺度，一撳即睇 ETA",
                            accentColor = NeoColors.CtbYellow
                        )
                        MainTab.SETTINGS -> SettingsTabScreen(
                            autoHideBottomBar = autoHideBottomBar,
                            onAutoHideChange = { enabled ->
                                autoHideBottomBar = enabled
                                if (!enabled) isBottomBarVisible = true
                            }
                        )
                    }
                }
            }
        }

        // Animated floating bottom navigation bar: slides down out of view on scroll down when enabled
        AnimatedVisibility(
            visible = state.selectedRoute == null && (!autoHideBottomBar || isBottomBarVisible),
            enter = slideInVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                initialOffsetY = { it + 48 }
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(
                animationSpec = tween(durationMillis = 220),
                targetOffsetY = { it + 48 }
            ) + fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            NeoFloatingBottomBar(
                selectedTab = selectedTab,
                onSelectTab = {
                    selectedTab = it
                    isBottomBarVisible = true
                }
            )
        }
    }
}

@Composable
private fun SettingsTabScreen(
    autoHideBottomBar: Boolean,
    onAutoHideChange: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(top = 14.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "設定",
            fontSize = 30.sp,
            fontWeight = FontWeight.Black,
            color = NeoColors.InkBlack,
            letterSpacing = (-1).sp
        )

        // Bottom Navigation Behavior Card
        NeoBrutalCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = NeoColors.CardWhite,
            shadowOffset = 4.dp,
            cornerRadius = 12.dp
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "底部導航模式",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = NeoColors.InkBlack
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "選擇浮動導航欄係固定顯示，定係向下滑動頁面時自動收合",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.DarkGray
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NeoBrutalCard(
                        modifier = Modifier.weight(1f),
                        containerColor = if (!autoHideBottomBar) NeoColors.NeoCyan else NeoColors.CardWhite,
                        shadowOffset = if (!autoHideBottomBar) 3.dp else 2.dp,
                        borderWidth = 2.5.dp,
                        cornerRadius = 10.dp,
                        onClick = { onAutoHideChange(false) }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "固定顯示",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Black,
                                color = NeoColors.InkBlack
                            )
                        }
                    }
                    NeoBrutalCard(
                        modifier = Modifier.weight(1f),
                        containerColor = if (autoHideBottomBar) NeoColors.ElectricLime else NeoColors.CardWhite,
                        shadowOffset = if (autoHideBottomBar) 3.dp else 2.dp,
                        borderWidth = 2.5.dp,
                        cornerRadius = 10.dp,
                        onClick = { onAutoHideChange(true) }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "滑動收合",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Black,
                                color = NeoColors.InkBlack
                            )
                        }
                    }
                }
            }
        }

        // Data Source Card
        NeoBrutalCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = NeoColors.NeoPink,
            shadowOffset = 4.dp,
            cornerRadius = 12.dp
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "數據來源",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                    color = NeoColors.InkBlack
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "九巴 / 城巴開放數據 API\n參考：hk-bus-crawling · route-waypoints",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = NeoColors.InkBlack
                )
            }
        }
    }
}

@Composable
private fun PlaceholderTabScreen(
    title: String,
    subtitle: String,
    accentColor: Color
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(top = 20.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        NeoBrutalCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = accentColor,
            shadowOffset = 5.dp,
            cornerRadius = 12.dp
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black,
                    color = NeoColors.InkBlack
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = subtitle,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = NeoColors.InkBlack
                )
            }
        }
    }
}

@Composable
private fun RouteListScreen(
    state: BusEtaUiState,
    onSearchChange: (String) -> Unit,
    onSelectOperator: (BusOperator?) -> Unit,
    onRouteClick: (BusRouteItem) -> Unit,
    onRetry: () -> Unit
) {
    var refreshRotation by remember { mutableFloatStateOf(0f) }
    val animatedRotation by animateFloatAsState(
        targetValue = refreshRotation,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "refreshSpin"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))

        // Neo-Brutalism Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "HK BUS ETA",
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Black,
                    color = NeoColors.InkBlack,
                    letterSpacing = (-1).sp
                )
                Text(
                    text = "九巴 · 城巴 實時到站",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = NeoColors.InkBlack
                )
            }
            NeoBrutalCard(
                containerColor = NeoColors.ElectricLime,
                shadowOffset = 3.dp,
                onClick = {
                    refreshRotation += 360f
                    onRetry()
                }
            ) {
                Box(modifier = Modifier.padding(10.dp)) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "重新整理",
                        tint = NeoColors.InkBlack,
                        modifier = Modifier
                            .size(22.dp)
                            .rotate(animatedRotation)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Search Box
        NeoBrutalCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = NeoColors.CardWhite,
            shadowOffset = 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = NeoColors.InkBlack,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (state.searchQuery.isEmpty()) {
                        Text(
                            text = "搜尋路線 / 目的地 (例如 1A, 101, 旺角)",
                            color = Color.DarkGray,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                    BasicTextField(
                        value = state.searchQuery,
                        onValueChange = onSearchChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = NeoColors.InkBlack,
                            fontWeight = FontWeight.Black,
                            fontSize = 16.sp
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Operator Filter Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilterChip(
                label = "全部",
                selected = state.selectedOperator == null,
                selectedColor = NeoColors.NeoCyan,
                onClick = { onSelectOperator(null) }
            )
            FilterChip(
                label = "九巴 KMB",
                selected = state.selectedOperator == BusOperator.KMB,
                selectedColor = NeoColors.KmbRed,
                selectedTextColor = Color.White,
                onClick = { onSelectOperator(BusOperator.KMB) }
            )
            FilterChip(
                label = "城巴 CTB",
                selected = state.selectedOperator == BusOperator.CTB,
                selectedColor = NeoColors.CtbYellow,
                onClick = { onSelectOperator(BusOperator.CTB) }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        when {
            state.isLoadingRoutes -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = NeoColors.InkBlack, strokeWidth = 4.dp)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("載入九巴及城巴路線中...", fontWeight = FontWeight.Black)
                    }
                }
            }
            state.errorMessage != null && state.allRoutes.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    NeoBrutalCard(containerColor = NeoColors.NeoPink) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(state.errorMessage, fontWeight = FontWeight.Black)
                            Spacer(modifier = Modifier.height(12.dp))
                            NeoBrutalCard(
                                containerColor = NeoColors.CardWhite,
                                shadowOffset = 3.dp,
                                onClick = onRetry
                            ) {
                                Text(
                                    "重試",
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 110.dp)
                ) {
                    items(state.filteredRoutes, key = { it.uniqueKey }) { route ->
                        RouteCard(
                            route = route,
                            onClick = { onRouteClick(route) },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChip(
    label: String,
    selected: Boolean,
    selectedColor: Color,
    selectedTextColor: Color = NeoColors.InkBlack,
    onClick: () -> Unit
) {
    NeoBrutalCard(
        containerColor = if (selected) selectedColor else NeoColors.CardWhite,
        shadowOffset = if (selected) 3.dp else 2.dp,
        borderWidth = 2.5.dp,
        onClick = onClick
    ) {
        Text(
            text = label,
            fontWeight = FontWeight.Black,
            fontSize = 13.sp,
            color = if (selected) selectedTextColor else NeoColors.InkBlack,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun RouteCard(
    route: BusRouteItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val badgeBg = if (route.operator == BusOperator.KMB) NeoColors.KmbRed else NeoColors.CtbYellow
    val badgeFg = if (route.operator == BusOperator.KMB) Color.White else NeoColors.InkBlack

    NeoBrutalCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = NeoColors.CardWhite,
        shadowOffset = 4.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .background(badgeBg, RoundedCornerShape(6.dp))
                    .border(2.5.dp, NeoColors.InkBlack, RoundedCornerShape(6.dp))
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = route.route,
                    color = badgeFg,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    NeoBadge(
                        text = route.operator.labelTc,
                        backgroundColor = if (route.operator == BusOperator.KMB) NeoColors.NeoOrange else NeoColors.CtbYellow,
                        fontSize = 10.sp
                    )
                    Text(
                        text = "往 ${route.destTc}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        color = NeoColors.InkBlack,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "由 ${route.originTc}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.DarkGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (route.fareText.isNotBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                NeoBadge(
                    text = route.fareText,
                    backgroundColor = NeoColors.ElectricLime,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun RouteDetailScreen(
    route: BusRouteItem,
    state: BusEtaUiState,
    onBack: () -> Unit,
    onToggleStop: (String) -> Unit,
    onRefreshStop: (String) -> Unit
) {
    val headerBg = if (route.operator == BusOperator.KMB) NeoColors.KmbRed else NeoColors.CtbYellow
    val headerFg = if (route.operator == BusOperator.KMB) Color.White else NeoColors.InkBlack

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            NeoBrutalCard(
                containerColor = NeoColors.CardWhite,
                shadowOffset = 3.dp,
                cornerRadius = 10.dp,
                onClick = onBack
            ) {
                Box(modifier = Modifier.padding(10.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = NeoColors.InkBlack
                    )
                }
            }
            NeoBadge(
                text = "${route.operator.labelTc} · ${route.operator.code}",
                backgroundColor = headerBg,
                textColor = headerFg,
                fontSize = 12.sp
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Redesigned Route Hero Card with Full Fare
        NeoBrutalCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = headerBg,
            shadowOffset = 5.dp,
            cornerRadius = 14.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = route.route,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Black,
                        color = headerFg,
                        letterSpacing = (-1).sp
                    )
                    Text(
                        text = "往 ${route.destTc}",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black,
                        color = headerFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "由 ${route.originTc}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = headerFg.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (route.fareText.isNotBlank()) {
                    NeoBrutalCard(
                        containerColor = NeoColors.ElectricLime,
                        shadowOffset = 3.dp,
                        borderWidth = 2.5.dp,
                        cornerRadius = 10.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "全程車費",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = NeoColors.InkBlack
                            )
                            Text(
                                text = route.fareText,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Black,
                                color = NeoColors.InkBlack
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Interactive MapViewer showing route polyline (走線)
        AnimatedVisibility(
            visible = !state.isLoadingStops && state.stops.isNotEmpty(),
            enter = fadeIn(tween(260)) + expandVertically()
        ) {
            Column {
                RouteMapViewer(
                    operator = route.operator,
                    stops = state.stops,
                    selectedStopId = state.expandedStopId
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NeoBadge(
                        text = "沿途分站 (${state.stops.size})",
                        backgroundColor = NeoColors.CtbYellow,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "撳站名睇實時 ETA",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.DarkGray
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }

        when {
            state.isLoadingStops -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = NeoColors.InkBlack, strokeWidth = 4.dp)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("載入巴士站及走線中...", fontWeight = FontWeight.Black)
                    }
                }
            }
            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 32.dp)
                ) {
                    items(state.stops, key = { "${it.seq}_${it.stopId}" }) { stop ->
                        val isExpanded = state.expandedStopId == stop.stopId
                        val etas = state.etaMap[stop.stopId].orEmpty()
                        val isLoadingEta = state.loadingEtaStopIds.contains(stop.stopId)
                        StopEtaTimelineCard(
                            stop = stop,
                            accentColor = headerBg,
                            isExpanded = isExpanded,
                            isLoadingEta = isLoadingEta,
                            etas = etas,
                            onClick = { onToggleStop(stop.stopId) },
                            onRefresh = { onRefreshStop(stop.stopId) },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StopEtaTimelineCard(
    stop: BusStopItem,
    accentColor: Color,
    isExpanded: Boolean,
    isLoadingEta: Boolean,
    etas: List<EtaEntry>,
    onClick: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Timeline spine & node
        Column(
            modifier = Modifier.width(34.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(
                        if (isExpanded) NeoColors.ElectricLime else accentColor,
                        RoundedCornerShape(14.dp)
                    )
                    .border(2.5.dp, NeoColors.InkBlack, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stop.seq.toString(),
                    color = if (isExpanded || accentColor == NeoColors.CtbYellow) NeoColors.InkBlack else Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        NeoBrutalCard(
            modifier = Modifier.weight(1f),
            containerColor = if (isExpanded) NeoColors.ElectricLime else NeoColors.CardWhite,
            shadowOffset = if (isExpanded) 5.dp else 3.dp,
            cornerRadius = 10.dp,
            onClick = onClick
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stop.nameTc,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            color = NeoColors.InkBlack
                        )
                        if (stop.nameEn.isNotBlank()) {
                            Text(
                                text = stop.nameEn,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.DarkGray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (isExpanded) {
                        LiveEtaPulseDot()
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    if (stop.fareText.isNotBlank()) {
                        NeoBadge(
                            text = stop.fareText,
                            backgroundColor = if (isExpanded) NeoColors.CardWhite else NeoColors.MutedGray,
                            fontSize = 12.sp
                        )
                    }
                }

                AnimatedVisibility(
                    visible = isExpanded,
                    enter = fadeIn(tween(180)) + expandVertically(),
                    exit = fadeOut(tween(140)) + shrinkVertically()
                ) {
                    Column(modifier = Modifier.padding(top = 12.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(NeoColors.InkBlack)
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        when {
                            isLoadingEta -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = NeoColors.InkBlack,
                                        strokeWidth = 3.dp
                                    )
                                    Text("更新到站時間中...", fontWeight = FontWeight.Black, fontSize = 13.sp)
                                }
                            }
                            etas.isEmpty() -> {
                                Text("暫無實時班次資料", fontWeight = FontWeight.Black, fontSize = 14.sp)
                            }
                            else -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        etas.forEachIndexed { idx, entry ->
                                            val timeText = when (val mins = entry.minutesRemaining) {
                                                null -> entry.remarkTc.ifBlank { "—" }
                                                0 -> "即將到達"
                                                else -> "$mins 分鐘"
                                            }
                                            NeoBadge(
                                                text = timeText,
                                                backgroundColor = if (idx == 0) NeoColors.NeoCyan else NeoColors.CardWhite,
                                                fontSize = 13.sp
                                            )
                                        }
                                    }
                                    NeoBrutalCard(
                                        containerColor = NeoColors.CardWhite,
                                        shadowOffset = 2.dp,
                                        borderWidth = 2.dp,
                                        onClick = onRefresh
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = "更新ETA",
                                            modifier = Modifier
                                                .padding(6.dp)
                                                .size(16.dp),
                                            tint = NeoColors.InkBlack
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
