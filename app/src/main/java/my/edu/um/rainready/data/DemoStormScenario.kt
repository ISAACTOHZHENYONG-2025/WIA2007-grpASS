package my.edu.um.rainready.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import my.edu.um.rainready.model.ReportPin
import my.edu.um.rainready.zone.ReportInput
import my.edu.um.rainready.zone.ZoneInput

/**
 * In-memory toggle for the RainReady "Simulate storm" demo switch.
 *
 * Always defaults to `false` on fresh app launch so live campus users never accidentally
 * see simulated storm data. Toggling it ON switches Home, Map, and Route Check to
 * [DemoStormScenario] and shows the persistent `SIMULATED DEMO DATA` banner everywhere.
 */
object DemoStormController {
    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    val isEnabled: Boolean get() = _enabled.value

    fun setEnabled(active: Boolean) {
        _enabled.value = active
    }

    fun reset() {
        _enabled.value = false
    }
}

/**
 * Scripted UM storm scenario fed through the real [ZoneColourRules] engine via
 * [ZoneRulesRepository] so demo recordings can show all four route verdicts, confirmed red
 * pins, an unconfirmed grey pin, and the FR5.4 indicative yellow rain score without touching
 * live Firestore data.
 *
 * Matches `tools/demo-reset/demo-reset-logic.js` (`--seed-storm`) and `docs/DEMO_VIDEO_SCRIPT.md`.
 */
object DemoStormScenario {
    private const val MINUTE_MS = 60_000L

    /** Heavy rain forecast (> 15 mm/h) so low-ground Z6 shows FR5.4 indicative yellow & "Leave 10 min early". */
    const val STORM_RAIN_MM_PER_HOUR = 22.0

    val stormPins: List<ReportPin> = listOf(
        ReportPin(
            id = "DEMO_STORM_Z7_FLOOD",
            latitude = 3.1185,
            longitude = 101.6552,
            confirmed = true,
        ),
        ReportPin(
            id = "DEMO_STORM_Z5_TREE",
            latitude = 3.1246,
            longitude = 101.6525,
            confirmed = true,
        ),
        ReportPin(
            id = "DEMO_STORM_Z6_UNCONFIRMED",
            latitude = 3.1208,
            longitude = 101.6537,
            confirmed = false,
        ),
    )

    fun stormInputs(groundLevel: Map<String, String>, nowMillis: Long): List<ZoneInput> = (1..10).map { n ->
        val id = "Z$n"
        ZoneInput(
            zoneId = id,
            groundLevel = groundLevel[id],
            staffOverride = null,
            staffOverrideUntilMillis = null,
            reports = when (id) {
                "Z7" -> listOf(ReportInput("confirmed", "flood", nowMillis - 25 * MINUTE_MS, null))
                "Z5" -> listOf(ReportInput("confirmed", "fallen tree", nowMillis - 40 * MINUTE_MS, null))
                "Z6" -> listOf(ReportInput("unconfirmed", "flood", nowMillis - 10 * MINUTE_MS, null))
                else -> emptyList()
            },
            rainMmPerHour = if (id == "Z6") STORM_RAIN_MM_PER_HOUR else 1.0,
            weatherFetchedAtMillis = nowMillis - 5 * MINUTE_MS,
        )
    }

    fun stormFeed(groundLevel: Map<String, String>, nowMillis: Long): ZoneFeed = ZoneFeed(
        inputs = stormInputs(groundLevel, nowMillis),
        pins = stormPins,
        updatedAtMillis = nowMillis,
        rainNextHourMm = STORM_RAIN_MM_PER_HOUR,
    )

    fun repository(
        campus: CampusData,
        clock: () -> Long = System::currentTimeMillis,
    ): ZoneRulesRepository = ZoneRulesRepository(
        feed = flow { emit(stormFeed(campus.groundLevel, clock())) },
        zoneLabel = campus.zoneLabel,
        weatherLine = "",
        clock = clock,
    )
}
