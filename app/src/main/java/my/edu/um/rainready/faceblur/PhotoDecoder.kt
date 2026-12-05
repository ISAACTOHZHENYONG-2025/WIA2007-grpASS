package my.edu.um.rainready.faceblur

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.IOException
import kotlin.math.max

/**
 * Opens a picked photo for the face blur:
 * - upright, with the camera's rotation tag applied, so ML Kit sees faces the right way up
 *   (a sideways face can be missed and then uploaded unblurred);
 * - at most [MAX_SIDE_PX] on its long side, so a 12 MP photo (about 48 MB as a bitmap) does not
 *   run a cheap phone out of memory. Faces are still easy to find at this size, and the upload
 *   is cut to 800 px afterwards anyway.
 */
object PhotoDecoder {
    const val MAX_SIDE_PX = 1600

    fun decode(context: Context, uri: Uri, maxSide: Int = MAX_SIDE_PX): Bitmap =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            decodeWithImageDecoder(context.contentResolver, uri, maxSide)
        } else {
            decodeLegacy(context.contentResolver, uri, maxSide)
        }

    /** Android 9 and newer. ImageDecoder turns the photo upright by itself. */
    @RequiresApi(Build.VERSION_CODES.P)
    internal fun decodeWithImageDecoder(resolver: ContentResolver, uri: Uri, maxSide: Int): Bitmap {
        val source = ImageDecoder.createSource(resolver, uri)
        val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            // A normal (not hardware) bitmap, so the blur can read and copy its pixels.
            decoder.isMutableRequired = true
            decoder.setTargetSampleSize(BlurMaths.sampleSizeFor(info.size.width, info.size.height, maxSide))
        }
        return shrink(decoded, maxSide)
    }

    /**
     * Android 7 and 8. BitmapFactory ignores the rotation tag, so it is read with ExifInterface and
     * applied here. Internal so the tests can run it on any Android version.
     */
    internal fun decodeLegacy(resolver: ContentResolver, uri: Uri, maxSide: Int): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(resolver, uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Not a photo: $uri")

        val options = BitmapFactory.Options().apply {
            inSampleSize = BlurMaths.sampleSizeFor(bounds.outWidth, bounds.outHeight, maxSide)
        }
        val decoded = open(resolver, uri).use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("Could not read the photo: $uri")

        val orientation = try {
            open(resolver, uri).use { input ->
                ExifInterface(input).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        } catch (_: IOException) {
            ExifInterface.ORIENTATION_NORMAL // No readable tag (for example a PNG): keep it as stored.
        }
        return upright(decoded, orientation, maxSide)
    }

    /** [bitmap] turned and flipped as the EXIF [orientation] says, and shrunk to [maxSide], in one step. */
    private fun upright(bitmap: Bitmap, orientation: Int, maxSide: Int): Bitmap {
        val matrix = Matrix()
        // Same mapping as Glide's TransformationUtils.
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> { matrix.setRotate(180f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.setRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.setRotate(-90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
        }
        val longSide = max(bitmap.width, bitmap.height)
        if (longSide > maxSide) matrix.postScale(maxSide.toFloat() / longSide, maxSide.toFloat() / longSide)
        if (matrix.isIdentity) return bitmap

        val turned = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (turned !== bitmap) bitmap.recycle()
        return turned
    }

    private fun shrink(bitmap: Bitmap, maxSide: Int): Bitmap {
        val (width, height) = BlurMaths.fitInside(bitmap.width, bitmap.height, maxSide)
        if (width == bitmap.width && height == bitmap.height) return bitmap
        val smaller = Bitmap.createScaledBitmap(bitmap, width, height, true)
        if (smaller !== bitmap) bitmap.recycle()
        return smaller
    }

    private fun open(resolver: ContentResolver, uri: Uri) =
        resolver.openInputStream(uri) ?: throw IOException("Could not open the photo: $uri")
}
