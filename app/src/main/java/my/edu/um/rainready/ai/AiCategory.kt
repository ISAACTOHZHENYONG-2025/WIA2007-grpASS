package my.edu.um.rainready.ai
enum class AiCategory(val label: String) {
    FLOOD("flood"),
    FALLEN_TREE("fallen_tree"),
    BLOCKED_DRAIN("blocked_drain");

    companion object {
        fun fromModelText(text: String?): AiCategory? {
            val cleaned = text?.trim()?.lowercase() ?: return null
            return values().firstOrNull { it.label == cleaned }
        }
    }
}