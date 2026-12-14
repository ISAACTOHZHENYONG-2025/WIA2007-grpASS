package my.edu.um.rainready.model

/**
 * Bilingual (EN/BM) zone colour explanations and UM campus flood safety guidelines
 * shown in the Home "What do the colours mean?" dialog.
 */
data class ZoneLegendEntry(
    val status: ZoneStatus,
    val explanationEn: String,
    val explanationMs: String,
)

data class FloodSafetyTip(
    val titleEn: String,
    val titleMs: String,
    val bodyEn: String,
    val bodyMs: String,
)

data class LocalizedZoneLegend(
    val status: ZoneStatus,
    val explanation: String,
)

data class LocalizedSafetyTip(
    val title: String,
    val body: String,
)

object FloodSafetyGuidelines {
    val zoneLegend: List<ZoneLegendEntry> = listOf(
        ZoneLegendEntry(
            status = ZoneStatus.CLEAR,
            explanationEn = "No confirmed hazard reports or rain caution are active right now. Based on current reports — stay alert if weather worsens.",
            explanationMs = "Tiada laporan bahaya disahkan atau amaran hujan aktif buat masa ini. Berdasarkan laporan semasa — kekal berwaspada jika cuaca memburuk.",
        ),
        ZoneLegendEntry(
            status = ZoneStatus.CAUTION,
            explanationEn = "Forecast only (moderate or heavy rain on low ground, or heavy rain on medium ground) or a staff caution override. Allow extra walking time and avoid low-lying drains.",
            explanationMs = "Ramalan sahaja (hujan sederhana atau lebat di kawasan rendah, atau hujan lebat di kawasan sederhana) atau amaran kakitangan. Rancang masa perjalanan tambahan dan elakkan longkang rendah.",
        ),
        ZoneLegendEntry(
            status = ZoneStatus.FLOODED,
            explanationEn = "Confirmed hazard report (3+ verified UM users or staff) or a staff flood override. Avoid this zone and take a safer route.",
            explanationMs = "Laporan bahaya disahkan (3+ pengguna UM disahkan atau kakitangan) atau tindihan banjir kakitangan. Elakkan zon ini dan guna laluan lebih selamat.",
        ),
    )

    val safetyTips: List<FloodSafetyTip> = listOf(
        FloodSafetyTip(
            titleEn = "1. Do not enter moving or murky floodwater",
            titleMs = "1. Jangan meredah air banjir yang mengalir atau keruh",
            bodyEn = "Hidden drains, sharp debris, and strong currents can be deeper and faster than they look. Never walk or ride through flooded paths.",
            bodyMs = "Longkang tersembunyi, serpihan tajam dan arus deras boleh menjadi lebih dalam dan laju daripada yang disangkakan. Jangan berjalan atau menunggang melalui laluan banjir.",
        ),
        FloodSafetyTip(
            titleEn = "2. Watch for fallen trees, blocked drains, and electrical hazards",
            titleMs = "2. Berwaspada terhadap pokok tumbang, longkang tersumbat dan bahaya elektrik",
            bodyEn = "Keep clear of leaning trees, pooled water near electrical boxes, and downed cables after heavy rain or strong winds.",
            bodyMs = "Jauhi pokok condong, takungan air berhampiran kotak elektrik dan kabel yang terjatuh selepas hujan lebat atau angin kencang.",
        ),
        FloodSafetyTip(
            titleEn = "3. Follow official UM / JPPHB notices and staff directions",
            titleMs = "3. Ikut notis rasmi UM / JPPHB dan arahan kakitangan",
            bodyEn = "Check the Notices tab and obey barriers, diversions, or instructions from UM Security and JPPHB staff on site.",
            bodyMs = "Semak tab Notis dan patuhi penghadang, lencongan atau arahan daripada Keselamatan UM dan kakitangan JPPHB di lokasi.",
        ),
        FloodSafetyTip(
            titleEn = "4. Wait on higher ground when no safer route is reported",
            titleMs = "4. Tunggu di tempat tinggi jika tiada laluan lebih selamat dilaporkan",
            bodyEn = "Stay inside a dry building or on higher ground until water recedes, and contact UM Security if someone is stranded or injured.",
            bodyMs = "Kekal di dalam bangunan kering atau di kawasan tinggi sehingga air surut, dan hubungi Keselamatan UM jika ada yang terkandas atau cedera.",
        ),
    )

    fun legendFor(isMalay: Boolean): List<LocalizedZoneLegend> = zoneLegend.map { entry ->
        LocalizedZoneLegend(
            status = entry.status,
            explanation = if (isMalay) entry.explanationMs else entry.explanationEn,
        )
    }

    fun tipsFor(isMalay: Boolean): List<LocalizedSafetyTip> = safetyTips.map { tip ->
        LocalizedSafetyTip(
            title = if (isMalay) tip.titleMs else tip.titleEn,
            body = if (isMalay) tip.bodyMs else tip.bodyEn,
        )
    }
}
