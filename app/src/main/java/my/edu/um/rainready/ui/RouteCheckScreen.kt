package my.edu.um.rainready.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.map
import my.edu.um.rainready.R
import my.edu.um.rainready.data.RouteChecker
import my.edu.um.rainready.model.Building
import my.edu.um.rainready.model.LocalizedZoneText
import my.edu.um.rainready.model.MapState
import my.edu.um.rainready.model.RouteVerdict
import my.edu.um.rainready.model.Verdict
import my.edu.um.rainready.model.ZoneStatus
import my.edu.um.rainready.model.nearestTo
import my.edu.um.rainready.ui.components.ZoneBadge
import my.edu.um.rainready.ui.components.ZoneSymbol
import my.edu.um.rainready.ui.map.CampusMapView
import my.edu.um.rainready.ui.theme.OnZoneCautionContainer
import my.edu.um.rainready.ui.theme.OnZoneClearContainer
import my.edu.um.rainready.ui.theme.OnZoneFloodedContainer
import my.edu.um.rainready.ui.theme.ZoneCautionContainer
import my.edu.um.rainready.ui.theme.ZoneClearContainer
import my.edu.um.rainready.ui.theme.ZoneFloodedContainer

private const val ROUTE_PREFS_NAME = "rainready_settings"
private const val KEY_RECENT_ROUTE_CHECKS = "recent_route_checks"
private const val MAX_RECENT_ROUTE_CHECKS = 3

private data class RecentTrip(val startId: String, val destinationId: String)

private fun loadRecentTrips(prefs: SharedPreferences): List<RecentTrip> {
    val raw = prefs.getString(KEY_RECENT_ROUTE_CHECKS, null).orEmpty()
    if (raw.isBlank()) return emptyList()
    return raw.lineSequence()
        .mapNotNull { line ->
            val parts = line.split('|')
            if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                RecentTrip(parts[0], parts[1])
            } else {
                null
            }
        }
        .distinct()
        .take(MAX_RECENT_ROUTE_CHECKS)
        .toList()
}

private fun saveRecentTrip(
    prefs: SharedPreferences,
    startId: String,
    destinationId: String,
): List<RecentTrip> {
    val updated = (listOf(RecentTrip(startId, destinationId)) + loadRecentTrips(prefs))
        .distinct()
        .take(MAX_RECENT_ROUTE_CHECKS)
    prefs.edit()
        .putString(
            KEY_RECENT_ROUTE_CHECKS,
            updated.joinToString("\n") { "${it.startId}|${it.destinationId}" },
        )
        .apply()
    return updated
}

/**
 * "Can I get to class?" (FR2.3), from Figma "02 Route check · pick a building" and
 * "03a to 03d Route check". The start is the phone's location, read once and snapped to the nearest
 * building with a checked path; with location off the user picks the start by hand.
 *
 * @param checker gives the verdict; the sample one until Jingying's engine is connected.
 * @param mapState zone colours and pins for the small map and the building list.
 * @param onShowOnMap opens the Map tab with the route highlighted.
 * @param askForLocation false in tests, so no permission dialog appears.
 */
@Composable
fun RouteCheckScreen(
    checker: RouteChecker,
    mapState: MapState?,
    onBack: () -> Unit,
    onShowOnMap: (MapRoute) -> Unit,
    modifier: Modifier = Modifier,
    askForLocation: Boolean = true,
) {
    val campus = checker.campus
    val context = LocalContext.current
    val preferences = remember {
        context.getSharedPreferences(ROUTE_PREFS_NAME, Context.MODE_PRIVATE)
    }
    var recentTrips by remember { mutableStateOf(loadRecentTrips(preferences)) }
    var startId by rememberSaveable { mutableStateOf<String?>(null) }
    var startFromLocation by rememberSaveable { mutableStateOf(false) }
    var locating by rememberSaveable { mutableStateOf(askForLocation) }
    var choosingStart by rememberSaveable { mutableStateOf(false) }
    var destinationId by rememberSaveable { mutableStateOf<String?>(null) }

    // Read the location once, after asking for permission if needed.
    var permissionAnswered by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permissionAnswered = true
    }
    LaunchedEffect(Unit) {
        if (askForLocation && startId == null && !permissionAnswered) {
            if (hasLocationPermission(context)) permissionAnswered = true else permission.launch(LOCATION_PERMISSIONS)
        }
    }
    LaunchedEffect(permissionAnswered) {
        if (permissionAnswered && startId == null) {
            locating = true
            val here = readLocationOnce(context)
            val near = here?.let { campus.startBuildings.nearestTo(it.lat, it.lon) }
            if (near != null) {
                startId = near.id
                startFromLocation = true
            }
            locating = false
        }
    }

    val destination = destinationId
    val start = startId
    LaunchedEffect(start, destination) {
        if (start != null && destination != null) {
            recentTrips = saveRecentTrip(preferences, start, destination)
        }
    }
    if (destination != null && start != null) {
        // The phone's back button does the same as the arrow: back to the building list, not out of the route check.
        BackHandler { destinationId = null }
        VerdictView(
            checker = checker,
            mapState = mapState,
            startId = start,
            destinationId = destination,
            onBack = { destinationId = null },
            onSwap = {
                startId = destination
                destinationId = start
                startFromLocation = false
            },
            onShowOnMap = onShowOnMap,
            modifier = modifier,
        )
    } else {
        PickerView(
            checker = checker,
            mapState = mapState,
            startId = start,
            startFromLocation = startFromLocation,
            locating = locating,
            choosingStart = choosingStart || (start == null && !locating),
            recentTrips = recentTrips,
            onBack = onBack,
            onChangeStart = { choosingStart = true },
            onPickStart = { id ->
                startId = id
                startFromLocation = false
                choosingStart = false
            },
            onPickDestination = { destinationId = it },
            onPickRecentTrip = { trip ->
                startId = trip.startId
                destinationId = trip.destinationId
                startFromLocation = false
                choosingStart = false
            },
            modifier = modifier,
        )
    }
}

/** The building name in the app's language. */
@Composable
private fun Building.displayName(): String =
    if (stringResource(R.string.language_code) == "ms") nameMs else name

@Composable
private fun TopBar(
    title: String,
    onBack: () -> Unit,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(start = 4.dp, end = if (trailingAction != null) 8.dp else 16.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // IconButton gives a 48 dp tap area around the 24 dp icon.
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.back))
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        trailingAction?.invoke()
    }
}

@Composable
private fun PickerView(
    checker: RouteChecker,
    mapState: MapState?,
    startId: String?,
    startFromLocation: Boolean,
    locating: Boolean,
    choosingStart: Boolean,
    recentTrips: List<RecentTrip>,
    onBack: () -> Unit,
    onChangeStart: () -> Unit,
    onPickStart: (String) -> Unit,
    onPickDestination: (String) -> Unit,
    onPickRecentTrip: (RecentTrip) -> Unit,
    modifier: Modifier = Modifier,
) {
    val campus = checker.campus
    var query by rememberSaveable { mutableStateOf("") }
    val start = startId?.let(campus::building)
    val ms = stringResource(R.string.language_code) == "ms"
    val focusManager = LocalFocusManager.current
    fun matches(b: Building) =
        query.isBlank() || listOf(b.name, b.nameMs, b.id).any { it.contains(query.trim(), ignoreCase = true) }

    Column(modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.home_route_title), onBack)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.route_search)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            TextButton(
                                onClick = { query = "" },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(stringResource(R.string.route_search_clear))
                            }
                        }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
            item {
                StartRow(
                    text = when {
                        locating -> stringResource(R.string.route_finding_location)
                        start == null -> stringResource(R.string.route_location_off)
                        startFromLocation -> stringResource(R.string.route_from_location, start.displayName())
                        else -> stringResource(R.string.route_from_building, start.displayName())
                    },
                    locating = locating,
                    showChange = start != null && !choosingStart,
                    onChange = onChangeStart,
                )
            }
            if (locating && start == null) return@LazyColumn

            if (choosingStart) {
                item { SectionLabel(stringResource(R.string.route_pick_start_title)) }
                val starts = campus.startBuildings.filter(::matches).sortedBy { if (ms) it.nameMs else it.name }
                items(starts, key = { "start-" + it.id }) { b ->
                    BuildingRow(
                        title = b.displayName(),
                        subtitle = LocalizedZoneText.zoneLabel(b.zoneId, campus.zoneLabel[b.zoneId] ?: b.zoneId, ms),
                        status = null,
                        onClick = {
                            query = "" // the search was for the start, not the destination
                            onPickStart(b.id)
                        },
                    )
                }
            } else if (start != null) {
                val validRecent = if (query.isBlank()) {
                    recentTrips.mapNotNull { trip ->
                        val from = campus.building(trip.startId)
                        val to = campus.building(trip.destinationId)
                        if (from != null && to != null && campus.destinationsFrom(from.id).any { it.id == to.id }) {
                            Triple(trip, from, to)
                        } else {
                            null
                        }
                    }
                } else {
                    emptyList()
                }
                if (validRecent.isNotEmpty()) {
                    item { SectionLabel(stringResource(R.string.route_recent_trips)) }
                    items(validRecent, key = { "recent-${it.first.startId}-${it.first.destinationId}" }) { (trip, from, to) ->
                        RecentTripRow(
                            label = stringResource(R.string.route_recent_trip, from.displayName(), to.displayName()),
                            onClick = { onPickRecentTrip(trip) },
                        )
                    }
                }
                val destinations = campus.destinationsFrom(start.id)
                val shown = destinations.filter(::matches)
                item { SectionLabel(stringResource(R.string.route_buildings)) }
                if (destinations.isEmpty()) {
                    item { Note(stringResource(R.string.route_no_paths_from, start.displayName())) }
                } else if (shown.isEmpty()) {
                    item { Note(stringResource(R.string.route_no_results, query.trim())) }
                }
                items(shown, key = { "dest-" + it.id }) { b ->
                    val minutes = campus.usualPath(start.id, b.id)?.walkingMinutes
                    BuildingRow(
                        title = b.displayName(),
                        subtitle = minutes?.let { stringResource(R.string.route_usual_walk, it) }.orEmpty(),
                        status = mapState?.zoneStatus?.get(b.zoneId) ?: ZoneStatus.CLEAR,
                        onClick = { onPickDestination(b.id) },
                    )
                }
                if (destinations.isNotEmpty()) item { Note(stringResource(R.string.route_only_checked)) }
            }
        }
    }
}

@Composable
private fun StartRow(text: String, locating: Boolean, showChange: Boolean, onChange: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (locating) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                painterResource(R.drawable.ic_my_location),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (showChange) {
            TextButton(
                onClick = onChange,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.route_change_start)) }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .padding(top = 8.dp, bottom = 4.dp)
            .semantics { heading() },
    )
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 8.dp),
    )
}

/** One building in a list: at least 56 dp tall, and the whole row can be tapped. */
@Composable
private fun BuildingRow(title: String, subtitle: String, status: ZoneStatus?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            if (subtitle.isNotEmpty()) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (status != null) ZoneBadge(status)
    }
}

/** Compact recent-trip shortcut row (at least 48 dp tall). */
@Composable
private fun RecentTripRow(label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** What the verdict screen is showing. */
private sealed interface VerdictState {
    data object Loading : VerdictState
    data object NoPath : VerdictState
    data class Ready(val verdict: RouteVerdict) : VerdictState
}

@Composable
private fun VerdictView(
    checker: RouteChecker,
    mapState: MapState?,
    startId: String,
    destinationId: String,
    onBack: () -> Unit,
    onSwap: () -> Unit,
    onShowOnMap: (MapRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val campus = checker.campus
    val isMalay = stringResource(R.string.language_code) == "ms"
    val destinationName = campus.building(destinationId)?.displayName() ?: destinationId
    val canSwap = remember(startId, destinationId) {
        campus.destinationsFrom(destinationId).any { it.id == startId }
    }
    // The checker changes when "Simulate storm" is turned on or off, so the answer must be worked out again.
    val state by remember(checker, startId, destinationId) {
        checker.check(startId, destinationId).map { v -> v?.let { VerdictState.Ready(it) } ?: VerdictState.NoPath }
    }.collectAsState(initial = VerdictState.Loading)
    val routeTitle = stringResource(R.string.map_route_to, destinationName)

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        TopBar(
            title = destinationName,
            onBack = onBack,
            trailingAction = if (canSwap) {
                {
                    TextButton(
                        onClick = onSwap,
                        modifier = Modifier
                            .widthIn(min = 48.dp)
                            .heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.route_swap))
                    }
                }
            } else {
                null
            },
        )
        Column(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (val s = state) {
                VerdictState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
                VerdictState.NoPath -> Note(stringResource(R.string.route_no_path))
                is VerdictState.Ready -> {
                    val v = s.verdict
                    val route = MapRoute(routeTitle, v.recommendedPath?.line, v.otherPaths.map { it.line })
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        RouteMapCard(mapState, route)
                        if (v.verdict == Verdict.GO && mapState?.zoneStatus?.values?.any { it == ZoneStatus.FLOODED } == true) {
                            Text(
                                stringResource(R.string.route_go_offroute_red),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    VerdictCard(
                        v,
                        destinationName,
                        zoneName = { LocalizedZoneText.zoneLabel(it, campus.zoneLabel[it] ?: it, isMalay) },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Button(
                            onClick = { onShowOnMap(route) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) {
                            Text(
                                stringResource(R.string.route_show_on_map),
                                textAlign = TextAlign.Center,
                            )
                        }
                        OutlinedButton(
                            onClick = onBack,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) {
                            Text(
                                stringResource(R.string.route_check_another),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    Text(
                        stringResource(R.string.route_disclaimer),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** The small map above the verdict: zones, pins and the path, without panning so the page scrolls. */
@Composable
private fun RouteMapCard(mapState: MapState?, route: MapRoute) {
    val context = LocalContext.current
    // New MapView per lifecycle owner, so a destroyed one is never reused (see MapScreen).
    val lifecycleOwner = LocalLifecycleOwner.current
    val map = remember(lifecycleOwner) {
        val zones = context.assets.open("zones.geojson").bufferedReader().use { it.readText() }
        CampusMapView(context, zones, interactive = false)
    }
    MapLifecycle(map)
    LaunchedEffect(map, mapState) { mapState?.let(map::render) }
    LaunchedEffect(map, route) { map.showRoute(route.main, route.others) }
    Box(
        Modifier
            .fillMaxWidth()
            .height(200.dp)
            .clip(RoundedCornerShape(16.dp)),
    ) {
        key(map) { AndroidView(factory = { map.view }, modifier = Modifier.fillMaxSize()) }
        Surface(
            color = Color.White.copy(alpha = 0.85f),
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp),
        ) {
            Text(
                stringResource(R.string.map_credit),
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF4A4F55),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

/** The coloured verdict card: symbol and title, what to do, why, and when the reports are from. */
@Composable
private fun VerdictCard(v: RouteVerdict, destinationName: String, zoneName: (String) -> String) {
    val (container, onContainer) = when (v.verdict) {
        Verdict.GO -> ZoneClearContainer to OnZoneClearContainer
        Verdict.GO_TAKE_CARE -> ZoneCautionContainer to OnZoneCautionContainer
        Verdict.USE_SAFER_ROUTE -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        Verdict.NO_SAFE_ROUTE -> ZoneFloodedContainer to OnZoneFloodedContainer
    }
    val cause = v.causeZoneId?.let(zoneName)
    val title = when (v.verdict) {
        Verdict.GO -> stringResource(R.string.verdict_go_title)
        Verdict.GO_TAKE_CARE -> stringResource(R.string.verdict_care_title)
        Verdict.USE_SAFER_ROUTE -> stringResource(R.string.verdict_safer_title)
        Verdict.NO_SAFE_ROUTE -> stringResource(R.string.verdict_none_title)
    }
    val body = when (v.verdict) {
        Verdict.GO -> stringResource(R.string.verdict_go_body, destinationName, v.usualPath.walkingMinutes)
        Verdict.GO_TAKE_CARE -> stringResource(R.string.verdict_care_body, cause.orEmpty(), v.usualPath.walkingMinutes)
        Verdict.USE_SAFER_ROUTE -> stringResource(R.string.verdict_safer_body, cause.orEmpty())
        Verdict.NO_SAFE_ROUTE -> stringResource(R.string.verdict_none_body)
    }
    // FR2.3: every verdict says why. The text above already does for "Go" and for caution, so the
    // reason line adds the report's category when there is one, and names the zone for "No safe route".
    val confirmations = v.causeConfirmations
    val reason = when {
        v.causeCategory != null && confirmations != null && cause != null ->
            pluralStringResource(R.plurals.verdict_cause_report, confirmations, categoryText(v.causeCategory), confirmations, cause)
        v.causeCategory != null && cause != null ->
            stringResource(R.string.verdict_cause_category, categoryText(v.causeCategory), cause)
        cause != null && v.verdict == Verdict.NO_SAFE_ROUTE -> stringResource(R.string.verdict_cause_unsafe, cause)
        else -> null
    }

    Column(
        Modifier
            .fillMaxWidth()
            .background(container, RoundedCornerShape(24.dp))
            .padding(20.dp)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            when (v.verdict) {
                Verdict.GO -> ZoneSymbol(ZoneStatus.CLEAR, size = 32.dp)
                Verdict.GO_TAKE_CARE -> ZoneSymbol(ZoneStatus.CAUTION, size = 32.dp)
                Verdict.NO_SAFE_ROUTE -> ZoneSymbol(ZoneStatus.FLOODED, size = 32.dp)
                Verdict.USE_SAFER_ROUTE -> Icon(
                    painterResource(R.drawable.ic_alt_route),
                    contentDescription = null,
                    tint = onContainer,
                    modifier = Modifier.size(32.dp),
                )
            }
            Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = onContainer)
        }
        Text(body, style = MaterialTheme.typography.bodyLarge, color = onContainer)
        if (v.leaveEarly) {
            Text(
                stringResource(R.string.verdict_leave_early),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = onContainer,
            )
        }
        val safer = v.recommendedPath
        if (v.verdict == Verdict.USE_SAFER_ROUTE && safer != null) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, shape = RoundedCornerShape(8.dp)) {
                Text(
                    stringResource(R.string.verdict_safer_minutes, v.extraMinutes, safer.walkingMinutes),
                    style = MaterialTheme.typography.labelLarge,
                    color = onContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        reason?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = onContainer) }
        Text(
            stringResource(R.string.verdict_based_on, timeText(v.updatedAtMillis)),
            style = MaterialTheme.typography.bodySmall,
            color = onContainer,
        )
    }
}

@Composable
private fun categoryText(category: String): String = when (category.trim().lowercase()) {
    "flood" -> stringResource(R.string.category_flood)
    "fallen tree" -> stringResource(R.string.category_fallen_tree)
    "blocked drain" -> stringResource(R.string.category_blocked_drain)
    else -> category
}
