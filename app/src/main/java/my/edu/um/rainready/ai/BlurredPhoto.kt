package my.edu.um.rainready.ai

import android.graphics.Bitmap
import my.edu.um.rainready.data.PreparedReportPhoto
import my.edu.um.rainready.faceblur.FaceBlurResult

class BlurredPhoto private constructor(val bitmap: Bitmap) {
    companion object {
        fun fromPreparedPhoto(photo: PreparedReportPhoto): BlurredPhoto =
            BlurredPhoto(photo.blurredBitmap)

        fun fromFaceBlurResult(result: FaceBlurResult): BlurredPhoto =
            BlurredPhoto(result.bitmap)
    }
}