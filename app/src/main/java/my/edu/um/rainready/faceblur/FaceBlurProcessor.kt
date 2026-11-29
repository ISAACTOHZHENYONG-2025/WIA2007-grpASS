
package my.edu.um.rainready.faceblur

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions

data class FaceBlurResult(
    val bitmap: Bitmap,
    val facesDetected: Int
)

/**
 * Finds faces with ML Kit on the phone and pixelates them in a copy of the photo.
 * The photo should already be upright (see [PhotoDecoder]): ML Kit is told it has no rotation.
 */
class FaceBlurProcessor {

    private val options = FaceDetectorOptions.Builder()
        .setPerformanceMode(
            FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE
        )
        .build()

    private val detector = FaceDetection.getClient(options)

    fun process(bitmap: Bitmap): Task<FaceBlurResult> {
        val result = TaskCompletionSource<FaceBlurResult>()

        try {
            val image = InputImage.fromBitmap(bitmap, 0)

            detector.process(image)
                .addOnSuccessListener { faces ->
                    try {
                        val boxes = faces.map { face ->
                            face.boundingBox.let { Box(it.left, it.top, it.right, it.bottom) }
                        }
                        result.setResult(
                            FaceBlurResult(blurAreas(bitmap, boxes), faces.size)
                        )
                    } catch (error: Throwable) {
                        // Throwable, so running out of memory also blocks the upload
                        // instead of crashing the app.
                        result.setException(error.asException())
                    }
                }
                .addOnFailureListener { error ->
                    result.setException(error)
                }

        } catch (error: Throwable) {
            result.setException(error.asException())
        }

        return result.task
    }

    fun close() {
        detector.close()
    }

    internal companion object {
        /**
         * A copy of [bitmap] with each face box in [faces] grown by [BlurMaths.FACE_PADDING] and
         * pixelated. [bitmap] itself is left as it is.
         */
        fun blurAreas(bitmap: Bitmap, faces: List<Box>): Bitmap {
            val output = bitmap.copy(
                Bitmap.Config.ARGB_8888,
                true
            ) ?: throw IllegalStateException(
                "Could not create editable image"
            )

            val canvas = Canvas(output)

            for (face in faces) {
                val area = BlurMaths.paddedArea(face, bitmap.width, bitmap.height)
                    ?: throw IllegalStateException(
                        "Invalid face boundary"
                    )

                pixelateFace(bitmap, canvas, area)
            }

            return output
        }

        /**
         * Shrinks [area] of [source] to [BlurMaths.BLOCKS_ACROSS] pixels across, then draws it back
         * over the same area of [canvas] without smoothing, so the face becomes large hard-edged blocks.
         */
        private fun pixelateFace(
            source: Bitmap,
            canvas: Canvas,
            area: Box
        ) {
            val (across, down) = BlurMaths.blockGrid(area.width, area.height)
            val rect = Rect(area.left, area.top, area.right, area.bottom)

            // A new small bitmap, so the photo itself is never shared with it or recycled.
            val small = Bitmap.createBitmap(across, down, Bitmap.Config.ARGB_8888)
            try {
                Canvas(small).drawBitmap(
                    source,
                    rect,
                    Rect(0, 0, across, down),
                    Paint(Paint.FILTER_BITMAP_FLAG)
                )

                val paint = Paint().apply {
                    isFilterBitmap = false
                    isAntiAlias = false
                }

                canvas.drawBitmap(
                    small,
                    null,
                    rect,
                    paint
                )
            } finally {
                small.recycle()
            }
        }

        private fun Throwable.asException(): Exception =
            this as? Exception ?: IllegalStateException("Could not blur the photo", this)
    }
}
