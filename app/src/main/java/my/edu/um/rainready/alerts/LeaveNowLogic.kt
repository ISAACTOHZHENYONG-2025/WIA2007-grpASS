package my.edu.um.rainready.alerts

import java.util.Locale

/**
 * FR4.3 leave-now alert: pure rules for the data-only push sent by the GitHub robot
 * (`robot/leave-now.js`, `docs/RAIN_WARNING.md` "Leave-now alerts"). Kept free of Android imports
 * so it can be unit tested on the JVM.
 *
 * Payload: `type = "leave_now"`, `zoneId = "Z1".."Z10"`, `eventId = "red_<zoneId>_<unixSeconds>"`.
 * One eventId = one red period of one zone, so the same eventId is shown only once.
 */
object LeaveNowLogic {
    const val TYPE = "leave_now"
    const val NOTIFICATION_CHANNEL_ID = "rainready_leave_now"
    /** Same id for every zone; the tag `leave_now_<zoneId>` keeps one notification per zone. */
    const val NOTIFICATION_ID = 3001
    /** How long a shown eventId is remembered. A red period older than this is long over. */
    const val SEEN_RETENTION_MS = 7 * 24 * 60 * 60 * 1000L

    /** Intent extra that asks MainActivity to open the route check (tap on the notification). */
    const val EXTRA_OPEN_ROUTE_CHECK = "my.edu.um.rainready.OPEN_ROUTE_CHECK"
    const val EXTRA_ZONE_ID = "my.edu.um.rainready.ZONE_ID"

    private val EVENT_ID = Regex("^red_(Z(?:[1-9]|10))_(\\d{1,12})$")

    data class LeaveNowAlert(val zoneId: String, val eventId: String)

    /**
     * Returns the alert, or null when the payload is not a valid leave-now message:
     * wrong type, unknown zone, or an eventId that is badly formed or names another zone.
     */
    fun parse(data: Map<String, String>): LeaveNowAlert? {
        if (data["type"] != TYPE) return null
        val zoneId = normaliseZone(data["zoneId"]) ?: return null
        val eventId = data["eventId"]?.trim().orEmpty()
        val match = EVENT_ID.matchEntire(eventId) ?: return null
        if (match.groupValues[1] != zoneId) return null
        return LeaveNowAlert(zoneId, eventId)
    }

    fun normaliseZone(zoneId: String?): String? {
        val z = zoneId?.trim()?.uppercase(Locale.ROOT) ?: return null
        return if (z in RainWarningLogic.ALL_ZONES) z else null
    }

    /** Same followed-zone rule as the rain warning: no zones saved means all zones. */
    fun shouldDeliver(zoneId: String, savedFollowedZones: Set<String>): Boolean =
        zoneId in RainWarningLogic.effectiveFollowedZones(savedFollowedZones)

    fun notificationTag(zoneId: String): String = "leave_now_$zoneId"

    /** Short zone name such as "Science and APM"; falls back to the zone id. */
    fun zoneName(zoneId: String, labels: Map<String, String>): String =
        labels[zoneId]?.takeIf { it.isNotBlank() } ?: zoneId

    fun title(zoneName: String): String =
        "Leave now: $zoneName / Keluar sekarang: $zoneName"

    fun body(zoneName: String): String =
        "$zoneName is now marked red. Leave now and avoid routes through it. Tap to check your route.\n" +
            "$zoneName kini ditanda merah. Keluar sekarang dan elakkan laluan melaluinya. Ketik untuk menyemak laluan anda."
}
