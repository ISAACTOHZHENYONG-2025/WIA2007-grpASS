package my.edu.um.rainready.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import my.edu.um.rainready.BuildConfig

fun interface PhotoCategorySuggester {
    suspend fun suggest(photo: BlurredPhoto): AiCategory?
}

class AiCategoryChecker(private val settings: AiCheckSettings) : PhotoCategorySuggester {

    private val model by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI())
            .generativeModel(MODEL_ID)
    }

    override suspend fun suggest(photo: BlurredPhoto): AiCategory? {
        if (!settings.enabled) return null

        return try {
            withTimeoutOrNull(10_000) {
                val response = model.generateContent(
                    content {
                        image(photo.bitmap)
                        text(PROMPT)
                    }
                )
                AiCategory.fromModelText(response.text)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.w(TAG, "AI photo category suggestion failed", e)
            }
            null
        }
    }

    companion object {
        const val MODEL_ID = "gemini-3.5-flash-lite"
        private const val TAG = "AiCategoryChecker"
        private const val PROMPT =
            "This photo is from a campus incident report. " +
                    "Reply with exactly one word: flood, fallen_tree, blocked_drain, or unsure. " +
                    "Do not describe people. Do not estimate water depth."
    }
}