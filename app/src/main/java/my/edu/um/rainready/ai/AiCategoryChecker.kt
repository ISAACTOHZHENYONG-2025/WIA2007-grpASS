package my.edu.um.rainready.ai

import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

class AiCategoryChecker(private val settings: AiCheckSettings) {

    private val model by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI())
            .generativeModel("Gemini 3.5 Flash-Lite")
    }

    suspend fun suggest(photo: BlurredPhoto): AiCategory? {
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
            null
        }
    }

    companion object {
        private const val PROMPT =
            "This photo is from a campus incident report. " +
                    "Reply with exactly one word: flood, fallen_tree, blocked_drain, or unsure. " +
                    "Do not describe people. Do not estimate water depth."
    }
}