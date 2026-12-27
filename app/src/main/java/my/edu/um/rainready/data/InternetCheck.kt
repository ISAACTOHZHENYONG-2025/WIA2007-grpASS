package my.edu.um.rainready.data

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

/** Shown in English or Malay by [my.edu.um.rainready.model.LocalizedReportError]. */
const val NO_INTERNET_MESSAGE = "No internet connection. Check your network and try again."

/**
 * Call before saving or deleting anything. Firestore holds a change made offline and waits, with no
 * time limit, for the phone to be online again, so the button would spin forever. A read that must
 * come from the server fails instead, and the user gets [NO_INTERNET_MESSAGE].
 */
internal suspend fun FirebaseFirestore.requireInternet(): Result<Unit> = try {
    collection("zones").document("Z1").get(Source.SERVER).await() // everyone may read the zones
    Result.success(Unit)
} catch (e: FirebaseFirestoreException) {
    val offline = e.code == FirebaseFirestoreException.Code.UNAVAILABLE
    Result.failure(if (offline) IllegalStateException(NO_INTERNET_MESSAGE, e) else e)
}
