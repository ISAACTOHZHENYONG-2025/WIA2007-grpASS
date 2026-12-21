package my.edu.um.rainready.ai

import my.edu.um.rainready.data.ReportCategory

enum class AiCategory(val label: String) {
    FLOOD("flood"),
    FALLEN_TREE("fallen_tree"),
    BLOCKED_DRAIN("blocked_drain");

    fun toReportCategory(): ReportCategory = when (this) {
        FLOOD -> ReportCategory.FLOOD
        FALLEN_TREE -> ReportCategory.FALLEN_TREE
        BLOCKED_DRAIN -> ReportCategory.BLOCKED_DRAIN
    }

    companion object {
        fun fromModelText(text: String?): AiCategory? {
            val cleaned = text
                ?.trim()
                ?.trim { it in ".,!?:;\"'`" }
                ?.trim()
                ?.lowercase()
                ?.replace(Regex("[\\s-]+"), "_")
                ?: return null
            return entries.firstOrNull { it.label == cleaned }
        }
    }
}