package my.edu.um.rainready.risk

/** The indicative flood-risk score (FR5.4). It has no red: only a confirmed report or staff can make a zone red. */
enum class RiskScore { GREEN, YELLOW }

/** How much rain the forecast gives for the next hour, in the bands of the FR5.4 table. */
enum class RainBand { LIGHT, MODERATE, HEAVY }

/**
 * FR5.4: an "indicative" flood-risk score for a zone, worked out from the forecast rain for the
 * next hour and the zone's ground level (`groundLevel` in zones.geojson). Rule-based, not AI.
 *
 * | Forecast rain          | High ground | Medium ground | Low ground |
 * |------------------------|-------------|---------------|------------|
 * | Light (under 5 mm/h)   | green       | green         | green      |
 * | Moderate (5 to 15)     | green       | green         | yellow     |
 * | Heavy (over 15)        | green       | yellow        | yellow     |
 *
 * This is the table in docs/FEATURES.md. [my.edu.um.rainready.zone.ZoneColourRules] uses it for its
 * forecast-only yellow, so the map, Home and the route check all show this score.
 */
object FloodRiskScore {

    /** From this much rain (mm in the next hour) the forecast is moderate. 5 mm is moderate. */
    const val MODERATE_FROM_MM = 5.0

    /** Above this much rain the forecast is heavy. Exactly 15 mm is still moderate. */
    const val HEAVY_ABOVE_MM = 15.0

    fun rainBand(mmPerHour: Double): RainBand = when {
        mmPerHour > HEAVY_ABOVE_MM -> RainBand.HEAVY
        mmPerHour >= MODERATE_FROM_MM -> RainBand.MODERATE
        else -> RainBand.LIGHT
    }

    /**
     * The score for one zone, or null when it can't be worked out: no forecast, a rain value that is
     * not a real amount (negative, NaN or infinite), or a ground level that is not high, medium or low.
     * A null score is not green: the screen should not claim the zone is safe from rain.
     */
    fun indicative(groundLevel: String?, rainMmPerHour: Double?): RiskScore? {
        val ground = groundLevel?.trim()?.lowercase()
        if (ground != "high" && ground != "medium" && ground != "low") return null
        val mm = rainMmPerHour ?: return null
        if (mm.isNaN() || mm.isInfinite() || mm < 0.0) return null

        val band = rainBand(mm)
        val yellow = when (ground) {
            "low" -> band != RainBand.LIGHT
            "medium" -> band == RainBand.HEAVY
            else -> false
        }
        return if (yellow) RiskScore.YELLOW else RiskScore.GREEN
    }
}
