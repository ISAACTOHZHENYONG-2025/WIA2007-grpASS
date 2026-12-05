package my.edu.um.rainready

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.gms.tasks.Tasks
import my.edu.um.rainready.faceblur.Box
import my.edu.um.rainready.faceblur.FaceBlurProcessor
import my.edu.um.rainready.faceblur.PhotoDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Face blur (FR5.2) on a phone or emulator, with generated pictures, so no real photos of people
 * are needed in the repo: the blur itself, and the decoder that turns photos upright and shrinks them.
 */
@RunWith(AndroidJUnit4::class)
class FaceBlurTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun photoWithNoFaces_comesBackUnchanged() {
        val photo = gradient(640, 480)
        val processor = FaceBlurProcessor()
        try {
            val result = Tasks.await(processor.process(photo), 30, TimeUnit.SECONDS)
            assertEquals(0, result.facesDetected)
            assertNotSame(photo, result.bitmap)
            assertTrue(result.bitmap.sameAs(photo))
        } finally {
            processor.close()
        }
    }

    @Test
    fun faceArea_isPixelatedIntoEightBlocksAcross_andTheRestIsUntouched() {
        val photo = noise(400, 400)
        // ML Kit's box 100..200 grows by a fifth on every side: 80..220.
        val blurred = FaceBlurProcessor.blurAreas(photo, listOf(Box(100, 100, 200, 200)))

        val faceColours = mutableSetOf<Int>()
        for (y in 0 until 400) for (x in 0 until 400) {
            if (x in 80 until 220 && y in 80 until 220) {
                faceColours += blurred.getPixel(x, y)
            } else {
                assertEquals("pixel $x,$y outside the face changed", photo.getPixel(x, y), blurred.getPixel(x, y))
            }
        }
        // 140 x 140 px of noise (thousands of colours) is now 8 x 8 blocks.
        assertTrue("${faceColours.size} colours left in the face", faceColours.size <= 64)
        assertFalse(photo.isRecycled)
    }

    @Test
    fun faceFillingTheWholePhoto_leavesTheOriginalPhotoUsable() {
        // Immutable, like a photo decoded on Android 7 and 8. Cropping the whole of it used to
        // return the photo itself, which was then recycled.
        val photo = noise(120, 90)
        val blurred = FaceBlurProcessor.blurAreas(photo, listOf(Box(0, 0, 120, 90)))

        assertFalse(photo.isRecycled)
        assertNotSame(photo, blurred)
        assertTrue(colours(blurred) <= 8 * 6)
        photo.getPixel(0, 0) // Throws if the photo was recycled.
    }

    @Test
    fun sidewaysCameraPhoto_isTurnedUpright_onTheAndroid7And8Path() {
        val uri = jpeg(halves(), ExifInterface.ORIENTATION_ROTATE_90, "rotated-legacy.jpg")
        assertUpright(PhotoDecoder.decodeLegacy(context.contentResolver, uri, PhotoDecoder.MAX_SIDE_PX))
    }

    @Test
    fun sidewaysCameraPhoto_isTurnedUpright_onTheAndroid9Path() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
        val uri = jpeg(halves(), ExifInterface.ORIENTATION_ROTATE_90, "rotated.jpg")
        assertUpright(PhotoDecoder.decodeWithImageDecoder(context.contentResolver, uri, PhotoDecoder.MAX_SIDE_PX))
    }

    @Test
    fun bigPhoto_isShrunkToTheLimit_onBothPaths() {
        val uri = jpeg(gradient(1000, 750), ExifInterface.ORIENTATION_NORMAL, "big.jpg")

        val legacy = PhotoDecoder.decodeLegacy(context.contentResolver, uri, maxSide = 300)
        assertEquals(300 to 225, legacy.width to legacy.height)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val modern = PhotoDecoder.decodeWithImageDecoder(context.contentResolver, uri, maxSide = 300)
            assertEquals(300 to 225, modern.width to modern.height)
        }
    }

    /** Turned a quarter clockwise: 200 wide, 400 tall, and the red left half is now on top. */
    private fun assertUpright(bitmap: Bitmap) {
        assertEquals(200 to 400, bitmap.width to bitmap.height)
        val top = bitmap.getPixel(100, 100)
        val bottom = bitmap.getPixel(100, 300)
        assertTrue("top is not red: ${Integer.toHexString(top)}", Color.red(top) > 200 && Color.blue(top) < 60)
        assertTrue("bottom is not blue: ${Integer.toHexString(bottom)}", Color.blue(bottom) > 200 && Color.red(bottom) < 60)
    }

    /** Saves [bitmap] as a JPEG with an EXIF [orientation] tag, as a phone camera does. */
    private fun jpeg(bitmap: Bitmap, orientation: Int, name: String): Uri {
        val file = File(context.cacheDir, name)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        ExifInterface(file.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            saveAttributes()
        }
        return Uri.fromFile(file)
    }

    /** 400 x 200: red on the left half, blue on the right. */
    private fun halves(): Bitmap {
        val bitmap = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawRect(0f, 0f, 200f, 200f, Paint().apply { color = Color.RED })
        canvas.drawRect(200f, 0f, 400f, 200f, Paint().apply { color = Color.BLUE })
        return bitmap
    }

    private fun gradient(width: Int, height: Int): Bitmap {
        val pixels = IntArray(width * height) { i -> Color.rgb(i % width * 255 / width, i / width * 255 / height, 128) }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    /** Coloured noise, immutable: every pixel differs, so any change shows. */
    private fun noise(width: Int, height: Int): Bitmap {
        val random = Random(7)
        val pixels = IntArray(width * height) { Color.rgb(random.nextInt(256), random.nextInt(256), random.nextInt(256)) }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun colours(bitmap: Bitmap): Int {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return pixels.toSet().size
    }
}
