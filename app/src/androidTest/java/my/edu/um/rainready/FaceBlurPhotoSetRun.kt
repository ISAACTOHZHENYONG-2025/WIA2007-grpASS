package my.edu.um.rainready

import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.gms.tasks.Tasks
import my.edu.um.rainready.faceblur.FaceBlurProcessor
import my.edu.um.rainready.faceblur.PhotoDecoder
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * NFR2 30-photo face-blur run. It is skipped unless test photos have been copied to the phone,
 * so it never runs in normal test runs and no photos are needed in the repo.
 *
 * Each photo goes through the same steps as a report photo: [PhotoDecoder] (upright, at most
 * 1600 px), then [FaceBlurProcessor]. The blurred copies and `results.csv` (photo, width, height,
 * faces found, milliseconds) are written to `files/blur-test-out`, to be checked by eye against the
 * clear-face counts written down before the run. Steps: `ai-tests/face-blur-30-photo-test.md`.
 */
@RunWith(AndroidJUnit4::class)
class FaceBlurPhotoSetRun {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun blurEveryPhotoInTheTestFolder() {
        val input = context.getExternalFilesDir(INPUT_DIR)
        val photos = input
            ?.listFiles { file -> file.isFile && file.extension.lowercase() in PHOTO_TYPES }
            ?.sortedBy { it.name }
            .orEmpty()
        assumeTrue("No photos in $input, so the 30-photo run is skipped", photos.isNotEmpty())

        val output = File(context.getExternalFilesDir(null), OUTPUT_DIR).apply {
            deleteRecursively()
            mkdirs()
        }
        val rows = mutableListOf("photo,width,height,faces_found,ms")
        val processor = FaceBlurProcessor()
        try {
            for (photo in photos) {
                val started = SystemClock.elapsedRealtime()
                val bitmap = PhotoDecoder.decode(context, Uri.fromFile(photo))
                val result = Tasks.await(processor.process(bitmap), 60, TimeUnit.SECONDS)
                val ms = SystemClock.elapsedRealtime() - started

                File(output, "${photo.nameWithoutExtension}_blurred.jpg").outputStream().use {
                    result.bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)
                }
                val name = photo.name.replace(',', ' ')
                rows += "$name,${bitmap.width},${bitmap.height},${result.facesDetected},$ms"
            }
        } finally {
            processor.close()
        }
        File(output, "results.csv").writeText(rows.joinToString("\n", postfix = "\n"))
        Log.i(TAG, "Blurred ${photos.size} photos into $output")
    }

    private companion object {
        const val TAG = "FaceBlurPhotoSetRun"
        const val INPUT_DIR = "blur-test"
        const val OUTPUT_DIR = "blur-test-out"
        val PHOTO_TYPES = setOf("jpg", "jpeg", "png", "webp", "heic")
    }
}
