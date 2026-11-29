package my.edu.um.rainready.faceblur

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A rectangle in photo pixels. Plain ints, so the maths below runs in plain unit tests. */
internal data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

/** The sizes used by the face blur and the photo decoder. No Android classes, so it is unit-tested. */
internal object BlurMaths {
    /** ML Kit's box is tight around the face, so grow it by this much of its size on every side
     *  to cover the hairline, ears and chin too. */
    const val FACE_PADDING = 0.2f

    /** Blocks across a face after pixelating, whatever the size of the face in the photo. */
    const val BLOCKS_ACROSS = 8

    /**
     * [face] grown by [padding] on every side and kept inside the photo,
     * or null when no part of it is inside the photo.
     */
    fun paddedArea(face: Box, imageWidth: Int, imageHeight: Int, padding: Float = FACE_PADDING): Box? {
        val padX = (face.width * padding).roundToInt()
        val padY = (face.height * padding).roundToInt()
        val area = Box(
            left = max(0, face.left - padX),
            top = max(0, face.top - padY),
            right = min(imageWidth, face.right + padX),
            bottom = min(imageHeight, face.bottom + padY),
        )
        return area.takeIf { it.width > 0 && it.height > 0 }
    }

    /**
     * How many blocks across and down to pixelate an area of [width] x [height] into:
     * [blocksAcross] across (fewer for a tiny area), and about square blocks down.
     */
    fun blockGrid(width: Int, height: Int, blocksAcross: Int = BLOCKS_ACROSS): Pair<Int, Int> {
        require(width > 0 && height > 0) { "Empty area" }
        val across = min(blocksAcross, width)
        val down = ((height.toLong() * across + width / 2) / width).toInt().coerceIn(1, height)
        return across to down
    }

    /**
     * The largest power-of-2 step for decoding a [width] x [height] photo that still leaves
     * its long side at least [maxSide]. The exact size is reached afterwards with [fitInside].
     */
    fun sampleSizeFor(width: Int, height: Int, maxSide: Int): Int {
        val longSide = max(width, height)
        var sample = 1
        while (longSide / (sample * 2) >= maxSide) sample *= 2
        return sample
    }

    /** [width] x [height] shrunk to fit [maxSide] on the long side, keeping its shape. Never enlarged. */
    fun fitInside(width: Int, height: Int, maxSide: Int): Pair<Int, Int> {
        val longSide = max(width, height)
        if (longSide <= maxSide) return width to height
        val scale = maxSide.toDouble() / longSide
        return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
    }
}
