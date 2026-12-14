package my.edu.um.rainready.data

import android.graphics.Bitmap
import android.util.Base64
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import my.edu.um.rainready.UmEmailRules
import java.io.ByteArrayOutputStream
import java.util.Date
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

data class ConfirmationOutcome(
    val newConfirmCount: Int,
    val newStatus: String,
    val confirmedByStaff: Boolean
)

/**
 * Pure state-transition helper for FR3.2 confirmations (unit-testable offline).
 */
object ConfirmationRules {
    fun nextState(
        currentCount: Int,
        currentStatus: String,
        alreadyConfirmedByUser: Boolean,
        isStaff: Boolean
    ): Result<Pair<Int, String>> {
        if (alreadyConfirmedByUser) {
            return Result.failure(IllegalStateException("You have already confirmed this report."))
        }
        if (currentStatus == "fixed") {
            return Result.failure(IllegalStateException("This report has already been marked fixed."))
        }
        val updatedCount = currentCount + 1
        val nextStatus = when {
            isStaff -> "confirmed"
            updatedCount >= 3 && currentStatus == "unconfirmed" -> "confirmed"
            else -> currentStatus
        }
        return Result.success(updatedCount to nextStatus)
    }
}

/**
 * Pure NFR2 campus geofence (+100 m margin) and ~20 m coordinate rounding helpers (unit-testable offline).
 */
object ReportLocationRules {
    const val MIN_LAT = 3.1119
    const val MAX_LAT = 3.1356
    const val MIN_LNG = 101.6365
    const val MAX_LNG = 101.6651
    private const val ROUNDING_SCALE = 5000.0 // 0.0002 deg ~= 22 m at UM latitude

    fun isInsideUm(lat: Double, lng: Double): Boolean =
        lat in MIN_LAT..MAX_LAT && lng in MIN_LNG..MAX_LNG

    /**
     * Rounds coordinates to the nearest ~20 m grid point (0.0002 deg). Any coordinate that
     * starts inside UM bounds stays inside `[MIN_LAT..MAX_LAT]` / `[MIN_LNG..MAX_LNG]` on the
     * 0.0002 deg grid so boundary points like `MAX_LNG = 101.6651` never overshoot to `101.6652`
     * and fail `firestore.rules`.
     */
    fun roundTo20m(lat: Double, lng: Double): Pair<Double, Double> =
        roundAxis(lat, MIN_LAT, MAX_LAT) to roundAxis(lng, MIN_LNG, MAX_LNG)

    private fun roundAxis(value: Double, minBound: Double, maxBound: Double): Double {
        if (!value.isFinite()) return value
        val rounded = (value * ROUNDING_SCALE).roundToInt() / ROUNDING_SCALE
        if (value !in minBound..maxBound) return rounded
        return when {
            rounded > maxBound -> floor(value * ROUNDING_SCALE) / ROUNDING_SCALE
            rounded < minBound -> ceil(value * ROUNDING_SCALE) / ROUNDING_SCALE
            else -> rounded
        }
    }
}

class ReportRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    companion object {
        private const val MAX_PHOTO_DIMENSION_PX = 800
        private const val MAX_JPEG_BYTES = 100 * 1024
        private const val DAILY_REPORT_LIMIT = 5
        const val MIN_LAT = ReportLocationRules.MIN_LAT
        const val MAX_LAT = ReportLocationRules.MAX_LAT
        const val MIN_LNG = ReportLocationRules.MIN_LNG
        const val MAX_LNG = ReportLocationRules.MAX_LNG
        private val VALID_ZONES = (1..10).map { "Z$it" }.toSet()
    }

    fun isUmEmail(email: String?): Boolean = UmEmailRules.isValidUmEmail(email)

    fun isInsideUm(lat: Double, lng: Double): Boolean = ReportLocationRules.isInsideUm(lat, lng)

    /**
     * Resizes a blurred bitmap to <= 800 px on the longest side and compresses
     * to JPEG <= 100 KB (EXIF stripped because Bitmap re-encode omits EXIF).
     */
    fun encodeCompressedJpegBase64(blurredBitmap: Bitmap): Triple<String, Int, Int> {
        val scale = MAX_PHOTO_DIMENSION_PX.toFloat() /
            max(blurredBitmap.width, blurredBitmap.height).coerceAtLeast(1)
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                blurredBitmap,
                (blurredBitmap.width * scale).roundToInt().coerceAtLeast(1),
                (blurredBitmap.height * scale).roundToInt().coerceAtLeast(1),
                true
            )
        } else {
            blurredBitmap
        }

        for (quality in 85 downTo 35 step 10) {
            val output = ByteArrayOutputStream()
            check(scaled.compress(Bitmap.CompressFormat.JPEG, quality, output)) {
                "Could not encode the photo."
            }

            if (output.size() <= MAX_JPEG_BYTES) {
                val base64 = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                return Triple(base64, scaled.width, scaled.height)
            }
        }

        error("Could not compress the photo to 100 KB.")
    }

    /**
     * FR3.1: Creates reports/{reportId}, reports_private/{reportId},
     * reports/{reportId}/confirmations/{uid}, and reports/{reportId}/photos/{p1..p3}.
     */
    suspend fun submitReport(
        zoneId: String,
        category: ReportCategory,
        note: String,
        lat: Double,
        lng: Double,
        photos: List<PreparedReportPhoto>
    ): Result<String> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Please sign in with your UM email first."))
        if (!user.isEmailVerified || !isUmEmail(user.email)) {
            return Result.failure(IllegalStateException("Only verified @siswa.um.edu.my or @um.edu.my emails can report."))
        }
        if (zoneId !in VALID_ZONES) {
            return Result.failure(IllegalArgumentException("Invalid zone ID: $zoneId"))
        }
        if (!isInsideUm(lat, lng)) {
            return Result.failure(IllegalArgumentException("Location is outside Universiti Malaya campus bounds."))
        }
        if (photos.isEmpty() || photos.size > 3) {
            return Result.failure(IllegalArgumentException("Attach 1 to 3 blurred photos before submitting."))
        }

        // Enforce Decision 2 (Option A): max 5 reports per person per day
        val oneDayAgo = Timestamp(Date(System.currentTimeMillis() - 24L * 60 * 60 * 1000))
        val dailySnap = db.collection("reports_private")
            .whereEqualTo("createdBy", user.uid)
            .whereGreaterThanOrEqualTo("createdAt", oneDayAgo)
            .get()
            .await()
        if (dailySnap.size() >= DAILY_REPORT_LIMIT) {
            return Result.failure(IllegalStateException("Daily limit reached (5 reports per day). Delete an older report to free a slot."))
        }

        // Enforce 1 report per zone per hour
        val oneHourAgo = Timestamp(Date(System.currentTimeMillis() - 60L * 60 * 1000))
        val zoneSnap = db.collection("reports")
            .whereEqualTo("zoneId", zoneId)
            .whereGreaterThanOrEqualTo("createdAt", oneHourAgo)
            .get()
            .await()
        if (!zoneSnap.isEmpty) {
            return Result.failure(IllegalStateException("A report was already posted for this zone in the last hour."))
        }

        val createdAt = FieldValue.serverTimestamp()
        val reportRef = db.collection("reports").document()
        val reportId = reportRef.id
        val (roundedLat, roundedLng) = ReportLocationRules.roundTo20m(lat, lng)

        val batch = db.batch()

        batch.set(
            reportRef,
            mapOf(
                "reportId" to reportId,
                "zoneId" to zoneId,
                "category" to category.firestoreValue,
                "note" to note.trim().take(300),
                "lat" to roundedLat,
                "lng" to roundedLng,
                "createdAt" to createdAt,
                "status" to "unconfirmed",
                "confirmCount" to 1,
                "photoCount" to photos.size,
                "flagCount" to 0,
                "fixedAt" to null
            )
        )

        batch.set(
            db.collection("reports_private").document(reportId),
            mapOf(
                "reportId" to reportId,
                "createdBy" to user.uid,
                "reporterEmail" to (user.email ?: ""),
                "createdAt" to createdAt
            )
        )

        batch.set(
            reportRef.collection("confirmations").document(user.uid),
            mapOf(
                "userId" to user.uid,
                "createdAt" to createdAt
            )
        )

        photos.take(3).forEachIndexed { index, photo ->
            val photoId = "p${index + 1}"
            batch.set(
                reportRef.collection("photos").document(photoId),
                mapOf(
                    "photoId" to photoId,
                    "imageBase64" to photo.imageBase64,
                    "widthPx" to photo.widthPx,
                    "heightPx" to photo.heightPx,
                    "createdAt" to createdAt
                )
            )
        }

        batch.commit().await()
        return Result.success(reportId)
    }

    /**
     * Checks whether the current user has already confirmed this report.
     * When it can't tell (offline, and the vote was never loaded), it says no rather than throwing:
     * the report card calls it as it opens, and an exception there would close the app. A second
     * vote is still refused by [confirmReport]'s transaction and the rules.
     */
    suspend fun hasUserConfirmed(reportId: String): Boolean {
        val uid = auth.currentUser?.uid ?: return false
        return try {
            db.collection("reports")
                .document(reportId)
                .collection("confirmations")
                .document(uid)
                .get()
                .await()
                .exists()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    /**
     * FR3.2: Safe atomic confirmation using a Firestore Transaction.
     * - Prevents lost updates when two phones tap 'Still flooded' at once.
     * - Enforces 1 vote per userId (confirmations/{uid} document ID).
     * - Flips status to 'confirmed' at confirmCount >= 3 (or immediately for staff).
     */
    suspend fun confirmReport(reportId: String): Result<ConfirmationOutcome> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Sign in with your UM email to confirm."))
        if (!user.isEmailVerified || !isUmEmail(user.email)) {
            return Result.failure(IllegalStateException("Only verified @siswa.um.edu.my or @um.edu.my emails can confirm."))
        }

        val isStaff = try {
            db.collection("admins").document(user.uid).get().await().exists()
        } catch (_: Exception) {
            false
        }

        val reportRef = db.collection("reports").document(reportId)
        val confirmRef = reportRef.collection("confirmations").document(user.uid)

        return try {
            val outcome = db.runTransaction { tx ->
                val reportSnap = tx.get(reportRef)
                if (!reportSnap.exists()) {
                    throw IllegalStateException("Report not found.")
                }
                val confirmSnap = tx.get(confirmRef)
                val currentCount = (reportSnap.getLong("confirmCount") ?: 1L).toInt()
                val currentStatus = reportSnap.getString("status") ?: "unconfirmed"

                val transition = ConfirmationRules.nextState(
                    currentCount = currentCount,
                    currentStatus = currentStatus,
                    alreadyConfirmedByUser = confirmSnap.exists(),
                    isStaff = isStaff
                ).getOrThrow()

                val (updatedCount, nextStatus) = transition

                tx.set(
                    confirmRef,
                    mapOf("userId" to user.uid, "createdAt" to FieldValue.serverTimestamp())
                )
                tx.update(
                    reportRef,
                    mapOf("confirmCount" to updatedCount, "status" to nextStatus)
                )
                ConfirmationOutcome(
                    newConfirmCount = updatedCount,
                    newStatus = nextStatus,
                    confirmedByStaff = isStaff
                )
            }.await()
            Result.success(outcome)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * FR3.3: Atomic photo flag transaction (1 flag vote per student).
     */
    suspend fun flagReportPhoto(reportId: String, reason: String): Result<Unit> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Sign in with your UM email to flag a photo."))

        val reportRef = db.collection("reports").document(reportId)
        val flagRef = reportRef.collection("flags").document(user.uid)

        return try {
            db.runTransaction { tx ->
                val reportSnap = tx.get(reportRef)
                if (tx.get(flagRef).exists()) {
                    throw IllegalStateException("You have already flagged this report.")
                }
                val nextFlagCount = (reportSnap.getLong("flagCount") ?: 0L).toInt() + 1
                tx.set(
                    flagRef,
                    mapOf(
                        "userId" to user.uid,
                        "reason" to reason,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(reportRef, mapOf("flagCount" to nextFlagCount))
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * FR3.3: Allows the original reporter to delete their own report.
     */
    suspend fun deleteOwnReport(reportId: String): Result<Unit> {
        return try {
            val batch = db.batch()
            batch.delete(db.collection("reports").document(reportId))
            batch.delete(db.collection("reports_private").document(reportId))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
