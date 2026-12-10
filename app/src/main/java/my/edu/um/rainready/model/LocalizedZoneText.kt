package my.edu.um.rainready.model

/**
 * Pure Kotlin EN/BM localization helpers for zone names/labels and ZoneColourRules messages.
 * Keeps `zones.geojson` and `ZoneColourRules` unchanged while localizing UI display text.
 */
object LocalizedZoneText {

    private val malayLabels: Map<String, String> = mapOf(
        "Z1" to "FSKTM",
        "Z2" to "Kolej Barat",
        "Z3" to "KK9 dan KK13",
        "Z4" to "Sastera, Pendidikan, Perniagaan",
        "Z5" to "Sains dan APM",
        "Z6" to "Perpustakaan Utama & DTC",
        "Z7" to "Kejuruteraan",
        "Z8" to "Undang-undang & Pintu KL",
        "Z9" to "PASUM dan KK12",
        "Z10" to "Pusat Sukan dan API",
    )

    private val malayNames: Map<String, String> = mapOf(
        "Z1" to "Barat laut: FSKTM, KK8, KK10",
        "Z2" to "Kolej barat: KK3, KK4, KK7, Bahasa",
        "Z3" to "Hujung barat: KK9, KK13",
        "Z4" to "Sastera, Pendidikan, Perniagaan",
        "Z5" to "Sains dan APM",
        "Z6" to "Tengah: Perpustakaan Utama, Perdanasiswa, DTC, tasik",
        "Z7" to "Selatan: Kejuruteraan, Alam Bina, KK2, KK6",
        "Z8" to "Tenggara: KK1, Undang-undang, Dewan Peperiksaan, Pintu KL",
        "Z9" to "Timur: PASUM, KK12",
        "Z10" to "Timur laut: KK5, KK11, Pusat Sukan, API",
    )

    fun zoneLabel(zoneId: String, fallback: String, isMalay: Boolean): String =
        if (!isMalay) fallback else malayLabels[zoneId.trim().uppercase()] ?: fallback

    fun zoneName(zoneId: String, fallback: String, isMalay: Boolean): String =
        if (!isMalay) fallback else malayNames[zoneId.trim().uppercase()] ?: fallback

    fun zoneDetail(detail: String, isMalay: Boolean): String {
        if (!isMalay) return detail
        return when (detail.trim().lowercase()) {
            "no problems reported" -> "Tiada masalah dilaporkan"
            "set by staff" -> "Ditetapkan oleh kakitangan"
            "flood confirmed" -> "Banjir disahkan"
            "fallen tree confirmed", "fallen_tree confirmed" -> "Pokok tumbang disahkan"
            "blocked drain confirmed", "blocked_drain confirmed" -> "Longkang tersumbat disahkan"
            "heavy rain forecast on low ground, forecast only" ->
                "Hujan lebat diramalkan di kawasan rendah, ramalan sahaja"
            "heavy rain forecast on medium ground, forecast only" ->
                "Hujan lebat diramalkan di kawasan sederhana, ramalan sahaja"
            "weather data stale or unavailable; no active incidents reported" ->
                "Data cuaca lama atau tidak tersedia; tiada insiden aktif dilaporkan"
            else -> detail
        }
    }
}
