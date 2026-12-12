package my.edu.um.rainready.ui.map

/** A report pin near a tap: the report's ID and where the pin's head is on screen, in pixels. */
internal data class PinHit(val reportId: String, val x: Float, val y: Float) {
    companion object {
        /** The report whose pin head is nearest the tap at ([x], [y]), or null when no pin is near. On a tie, the first pin wins. */
        fun nearest(x: Float, y: Float, pins: List<PinHit>): String? =
            pins.minByOrNull { (it.x - x) * (it.x - x) + (it.y - y) * (it.y - y) }?.reportId
    }
}
