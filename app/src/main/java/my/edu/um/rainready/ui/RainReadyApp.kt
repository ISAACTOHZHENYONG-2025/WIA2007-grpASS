package my.edu.um.rainready.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.google.firebase.firestore.FirebaseFirestore
import my.edu.um.rainready.BuildConfig
import my.edu.um.rainready.R
import my.edu.um.rainready.data.AdminFeed
import my.edu.um.rainready.data.CampusData
import my.edu.um.rainready.data.DemoStormController
import my.edu.um.rainready.data.DemoStormScenario
import my.edu.um.rainready.data.HomeRepository
import my.edu.um.rainready.data.MapRepository
import my.edu.um.rainready.data.RouteChecker
import my.edu.um.rainready.data.SampleRouteChecker
import my.edu.um.rainready.data.StaffAdminRepository
import my.edu.um.rainready.data.StaffAdminRules
import my.edu.um.rainready.alerts.StaffNoticePopupLogic
import my.edu.um.rainready.alerts.StaffNoticeSeenStore
import my.edu.um.rainready.data.ZoneRulesRepository
import my.edu.um.rainready.ui.components.DemoStormBanner

/** The four bottom-bar tabs from the Figma nav bar. */
enum class Tab(val route: String, @param:StringRes val label: Int, @param:DrawableRes val icon: Int) {
    HOME("home", R.string.tab_home, R.drawable.ic_nav_home),
    MAP("map", R.string.tab_map, R.drawable.ic_nav_map),
    NOTICES("notices", R.string.tab_notices, R.drawable.ic_nav_notices),
    SETTINGS("settings", R.string.tab_settings, R.drawable.ic_nav_settings),
}

/** Screens outside the bottom bar. */
object Routes {
    const val ROUTE_CHECK = "route_check"
    const val REPORT = "report"
    const val SIGN_IN = "sign_in"
    const val STAFF_ADMIN = "staff_admin"
}

/** True when the user moves from one bottom-bar tab to another. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch(): Boolean {
    fun NavBackStackEntry.isTab() = Tab.entries.any { it.route == destination.route }
    return initialState.isTab() && targetState.isTab()
}

/**
 * The app shell: bottom bar + navigation between the tabs.
 * The bottom bar shows on the four tabs and hides on full-screen flows such as the route check.
 */
@Composable
fun RainReadyApp(
    homeRepository: HomeRepository? = null,
    mapRepository: MapRepository? = null,
    routeChecker: RouteChecker? = null,
    /** True after the user taps a leave-now notification (FR4.3): open the route check once. */
    openRouteCheckRequest: Boolean = false,
    onRouteCheckOpened: () -> Unit = {},
) {
    val context = LocalContext.current
    val campus = remember { CampusData.load(context) }
    val scope = rememberCoroutineScope()
    // One zone feed for Home, the map and the route check: Jingying's zone colour rules run over the
    // live reports and staff overrides (Firestore) and the rain forecast (Open-Meteo). Demo builds made
    // with -Prainready.sampleData=true use the sample inputs instead.
    val isDemoStorm by DemoStormController.enabled.collectAsState()
    val liveZones = remember {
        if (BuildConfig.SAMPLE_DATA) ZoneRulesRepository.sample(campus)
        else ZoneRulesRepository.live(campus, FirebaseFirestore.getInstance(), scope)
    }
    val demoZones = remember(isDemoStorm) {
        if (isDemoStorm) DemoStormScenario.repository(campus) else null
    }
    val zones = demoZones ?: liveZones
    val home = homeRepository ?: zones
    val map = mapRepository ?: zones
    // The route checker follows the same map data, so a new report changes the verdict by itself.
    val checker = routeChecker ?: remember(map) { SampleRouteChecker(campus, map.map) }
    // A route from "Show on map", highlighted on the Map tab until the user clears it.
    var mapRoute by remember { mutableStateOf<MapRoute?>(null) }
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val onTab = Tab.entries.any { tab -> destination?.hierarchy?.any { it.route == tab.route } == true }

    // FR4.2 pop-up (option A): watch the newest notice while the app is open and show each new one once.
    val isMalay = stringResource(R.string.language_code) == "ms"
    val popupFeed = remember(homeRepository) {
        if (BuildConfig.SAMPLE_DATA || homeRepository != null) null
        else StaffAdminRepository().observeNotices(limit = 1)
    }
    val newestNotice = popupFeed?.collectAsState(initial = AdminFeed(emptyList()))?.value?.data?.firstOrNull()
    // Saved across rotation, so an open pop-up stays open; the "seen" record keeps it to one showing.
    var popupNoticeId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(newestNotice?.noticeId, newestNotice?.createdAtMillis) {
        val notice = newestNotice ?: return@LaunchedEffect
        val text = StaffAdminRules.displayNoticeText(notice.textEn, notice.textMs, isMalay)
        val now = System.currentTimeMillis()
        if (StaffNoticePopupLogic.shouldPopUp(notice.noticeId, notice.createdAtMillis, text, now) &&
            StaffNoticeSeenStore.forContext(context).tryClaim(notice.noticeId, now)
        ) {
            popupNoticeId = notice.noticeId
        }
    }

    LaunchedEffect(openRouteCheckRequest) {
        if (openRouteCheckRequest) {
            nav.navigate(Routes.ROUTE_CHECK) { launchSingleTop = true }
            onRouteCheckOpened()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            if (onTab) {
                NavigationBar {
                    Tab.entries.forEach { tab ->
                        val selected = destination?.hierarchy?.any { it.route == tab.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                nav.navigate(tab.route) {
                                    // Keep one copy of each tab and remember its scroll position.
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                            label = { Text(stringResource(tab.label)) },
                            // Same colours as the Figma nav bar.
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        val popupNotice = newestNotice?.takeIf { it.noticeId == popupNoticeId }
        if (popupNotice != null) {
            StaffNoticeDialog(
                text = StaffAdminRules.displayNoticeText(popupNotice.textEn, popupNotice.textMs, isMalay),
                onDismiss = { popupNoticeId = null },
                onViewAll = {
                    popupNoticeId = null
                    nav.navigate(Tab.NOTICES.route) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (isDemoStorm) {
                DemoStormBanner(onTurnOff = { DemoStormController.setEnabled(false) })
            }
            NavHost(
                navController = nav,
                startDestination = Tab.HOME.route,
                modifier = Modifier.weight(1f),
                // Bottom-bar tabs, and leaving the map, switch at once instead of the default
                // 700 ms cross-fade. The map draws on its own surface and cannot fade, so it stayed
                // on screen while the next tab faded in: about a second of lag after leaving Map.
                enterTransition = {
                    if (isTabSwitch()) EnterTransition.None else fadeIn(tween(700))
                },
                exitTransition = {
                    if (isTabSwitch() || initialState.destination.route == Tab.MAP.route) ExitTransition.None
                    else fadeOut(tween(700))
                },
            ) {
            composable(Tab.HOME.route) {
                val state by home.home.collectAsState(initial = null)
                val noticesFlow = remember(homeRepository) {
                    if (BuildConfig.SAMPLE_DATA || homeRepository != null) null
                    else StaffAdminRepository().observeNotices(limit = 1)
                }
                val noticesFeed = noticesFlow
                    ?.collectAsState(initial = AdminFeed(emptyList()))
                    ?.value
                var showLegend by remember { mutableStateOf(false) }
                val homeState = state
                if (homeState == null) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = stringResource(R.string.home_loading),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    HomeScreen(
                        state = homeState,
                        onChooseBuilding = { nav.navigate(Routes.ROUTE_CHECK) },
                        onShowLegend = { showLegend = true },
                        latestNotice = noticesFeed?.data?.firstOrNull(),
                        onOpenNotices = {
                            nav.navigate(Tab.NOTICES.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onOpenMap = {
                            nav.navigate(Tab.MAP.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                }
                if (showLegend) {
                    ColourLegendDialog(onDismiss = { showLegend = false })
                }
            }
            composable(Tab.MAP.route) {
                val state by map.map.collectAsState(initial = null)
                MapScreen(
                    state = state,
                    route = mapRoute,
                    onClearRoute = { mapRoute = null },
                    onReport = { nav.navigate(Routes.REPORT) },
                )
            }
            composable(Tab.NOTICES.route) { NoticesScreen() }
            composable(Tab.SETTINGS.route) {
                SettingsScreen(
                    onSignIn = { nav.navigate(Routes.SIGN_IN) },
                    onOpenStaffAdmin = { nav.navigate(Routes.STAFF_ADMIN) },
                )
            }

            composable(Routes.SIGN_IN) {
                SignInScreen(onBack = { nav.popBackStack() })
            }
            composable(Routes.STAFF_ADMIN) {
                StaffAdminScreen(onBack = { nav.popBackStack() })
            }
            composable(Routes.ROUTE_CHECK) {
                val state by map.map.collectAsState(initial = null)
                RouteCheckScreen(
                    checker = checker,
                    mapState = state,
                    onBack = { nav.popBackStack() },
                    onShowOnMap = { route ->
                        mapRoute = route
                        nav.navigate(Tab.MAP.route) {
                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
            composable(Routes.REPORT) {
                // ReportScreen's default blur (MlKitPhotoBlurProcessor) opens and closes the
                // ML Kit detector for each photo, so it is not left open after the screen closes.
                ReportScreen(
                    onReportSubmitted = { nav.popBackStack() },
                    onBack = { nav.popBackStack() },
                )
            }
        }
        }
    }
}
