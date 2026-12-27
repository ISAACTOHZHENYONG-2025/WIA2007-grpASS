package my.edu.um.rainready.data

import android.graphics.Bitmap
import android.util.Base64
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.tasks.await
import java.io.ByteArrayOutputStream
import java.util.Date
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class ConfirmationOutcome(
    val newConfirmCount: Int,
    val newStatus: String,
    val confirmedByStaff: Boolean
)

data class FlagOutcome(
    val newFlagCount: Int,
    val photoHidden: Boolean
)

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

/**
 * Pure validation helper for FR3.1 report submission (unit-testable offline without Firebase).
 */
object ReportValidationRules {
    const val MIN_LAT = ReportLocationRules.MIN_LAT
    const val MAX_LAT = ReportLocationRules.MAX_LAT
    const val MIN_LNG = ReportLocationRules.MIN_LNG
    const val MAX_LNG = ReportLocationRules.MAX_LNG
    val VALID_ZONES = (1..10).map { "Z$it" }.toSet()

    fun isUmEmail(email: String?): Boolean {
        val normalized = email?.trim()?.lowercase() ?: return false
        return normalized.endsWith("@siswa.um.edu.my") || normalized.endsWith("@um.edu.my")
    }

    fun isInsideUm(lat: Double, lng: Double): Boolean = ReportLocationRules.isInsideUm(lat, lng)

    fun isValidZone(zoneId: String): Boolean = zoneId in VALID_ZONES

    fun isValidPhotoCount(photoCount: Int): Boolean = photoCount in 1..3
}

/**
 * Pure state-transition helper for FR3.2 confirmations (unit-testable offline).
 */
object ConfirmationRules {
    const val STALE_WINDOW_MS = 6L * 60 * 60 * 1000

    fun nextState(
        currentCount: Int,
        currentStatus: String,
        alreadyConfirmedByUser: Boolean,
        isStaff: Boolean,
        isStale: Boolean = false
    ): Result<Pair<Int, String>> {
        if (alreadyConfirmedByUser) {
            return Result.failure(IllegalStateException("You have already confirmed this report."))
        }
        if (currentStatus == "fixed") {
            return Result.failure(IllegalStateException("This report has already been marked fixed."))
        }
        if (isStale) {
            return Result.failure(IllegalStateException("This report is older than 6 hours and can no longer be confirmed."))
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
 * Pure rules helper for FR3.1 & FR3.3:
 * - Open report duplicate check within 50 m (Haversine distance)
 * - 1 new report per zone per hour
 * - 5 reports per person per day (deleting own report frees a slot)
 * - Photo flagging (1 vote/person, >= 3 flags hides photos until staff review)
 * - Delete ownership check
 */
object ReportLimitRules {
    const val DUPLICATE_RADIUS_METERS = 50.0
    const val ZONE_HOURLY_LIMIT = 1
    const val DAILY_USER_LIMIT = 5
    const val FLAG_HIDE_THRESHOLD = 3
    val VALID_FLAG_REASONS = setOf("face visible", "wrong place", "spam")

    /**
     * Haversine great-circle distance in metres between two WGS84 coordinates.
     */
    fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val earthRadiusM = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        return 2 * earthRadiusM * asin(sqrt(a))
    }

    /**
     * Returns the first open (status != "fixed", age <= 6 hours) report within 50 m,
     * or null if no nearby open duplicate exists.
     */
    fun findOpenDuplicateWithin50m(
        candidateLat: Double,
        candidateLng: Double,
        existingReports: List<ReportItem>,
        nowMs: Long = System.currentTimeMillis()
    ): ReportItem? {
        return existingReports.firstOrNull { report ->
            val isOpen = report.status != "fixed"
            val isFresh = (nowMs - report.createdAt.toDate().time) <= ConfirmationRules.STALE_WINDOW_MS
            isOpen && isFresh &&
                haversineMeters(candidateLat, candidateLng, report.lat, report.lng) <= DUPLICATE_RADIUS_METERS
        }
    }

    fun checkZoneHourlyLimit(activeReportsInZoneLastHour: Int): Result<Unit> {
        return if (activeReportsInZoneLastHour >= ZONE_HOURLY_LIMIT) {
            Result.failure(
                IllegalStateException("Limit reached: only 1 new report per zone per hour. Tap 'Still flooded' to confirm the existing report.")
            )
        } else {
            Result.success(Unit)
        }
    }

    fun checkDailyUserLimit(activeUserReportsLast24h: Int): Result<Unit> {
        return if (activeUserReportsLast24h >= DAILY_USER_LIMIT) {
            Result.failure(
                IllegalStateException("Daily limit reached (5 reports per person per day). Delete one of your own reports to free a slot.")
            )
        } else {
            Result.success(Unit)
        }
    }

    fun validateFlag(alreadyFlaggedByUser: Boolean, reason: String, currentFlagCount: Int): Result<FlagOutcome> {
        if (alreadyFlaggedByUser) {
            return Result.failure(IllegalStateException("You have already flagged this report."))
        }
        if (reason !in VALID_FLAG_REASONS) {
            return Result.failure(IllegalArgumentException("Invalid flag reason: $reason"))
        }
        val nextCount = currentFlagCount + 1
        return Result.success(
            FlagOutcome(
                newFlagCount = nextCount,
                photoHidden = nextCount >= FLAG_HIDE_THRESHOLD
            )
        )
    }

    fun shouldHidePhotos(flagCount: Int): Boolean = flagCount >= FLAG_HIDE_THRESHOLD

    fun canDeleteReport(currentUserUid: String?, reportCreatorUid: String?, isStaff: Boolean): Boolean {
        if (currentUserUid.isNullOrBlank()) return false
        return isStaff || currentUserUid == reportCreatorUid
    }
}

class ReportRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    companion object {
        private const val MAX_PHOTO_DIMENSION_PX = 800
        private const val MAX_JPEG_BYTES = 100 * 1024

        const val MIN_LAT = ReportValidationRules.MIN_LAT
        const val MAX_LAT = ReportValidationRules.MAX_LAT
        const val MIN_LNG = ReportValidationRules.MIN_LNG
        const val MAX_LNG = ReportValidationRules.MAX_LNG

        private val VALID_ZONES = ReportValidationRules.VALID_ZONES
    }

    fun isUmEmail(email: String?): Boolean = ReportValidationRules.isUmEmail(email)

    fun isInsideUm(lat: Double, lng: Double): Boolean = ReportValidationRules.isInsideUm(lat, lng)

    fun encodeCompressedJpegBase64(blurredBitmap: Bitmap): Result<Triple<String, Int, Int>> {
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

        var quality = 85
        var bytes: ByteArray
        do {
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            bytes = out.toByteArray()
            quality -= 10
        } while (bytes.size > MAX_JPEG_BYTES && quality >= 35)

        if (bytes.size > MAX_JPEG_BYTES) {
            return Result.failure(
                IllegalStateException("Photo still exceeds 100 KB after compression (${bytes.size / 1024} KB). Please retake.")
            )
        }

        val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return Result.success(Triple(base64, scaled.width, scaled.height))
    }

    /**
     * FR3.1: Enforces UM auth, UM bounds, 5/person/day limit (deleting own report frees slot),
     * 1/zone/hour limit, and 50 m open-report duplicate check before creating the report batch.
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
        db.requireInternet().onFailure { return Result.failure(it) }

        // 1. Enforce 5 reports per person per day (Decision 2 Option A: active reports_private docs)
        // Deleting your own report removes its reports_private doc, immediately freeing the slot.
        val oneDayAgo = Timestamp(Date(System.currentTimeMillis() - 24L * 60 * 60 * 1000))
        val dailySnap = db.collection("reports_private")
            .whereEqualTo("createdBy", user.uid)
            .whereGreaterThanOrEqualTo("createdAt", oneDayAgo)
            .get()
            .await()
        ReportLimitRules.checkDailyUserLimit(dailySnap.size()).onFailure { return Result.failure(it) }

        // 2. Enforce 1 new report per zone per hour
        val oneHourAgo = Timestamp(Date(System.currentTimeMillis() - 60L * 60 * 1000))
        val zoneSnap = db.collection("reports")
            .whereEqualTo("zoneId", zoneId)
            .whereGreaterThanOrEqualTo("createdAt", oneHourAgo)
            .get()
            .await()
        ReportLimitRules.checkZoneHourlyLimit(zoneSnap.size()).onFailure { return Result.failure(it) }

        // 3. Enforce open-report duplicate check within 50 m (last 6 hours, status != "fixed")
        val sixHoursAgo = Timestamp(Date(System.currentTimeMillis() - ConfirmationRules.STALE_WINDOW_MS))
        val recentSnap = db.collection("reports")
            .whereGreaterThanOrEqualTo("createdAt", sixHoursAgo)
            .get()
            .await()
        val recentReports = recentSnap.documents.mapNotNull { it.toObject(ReportItem::class.java) }
        val nearbyOpen = ReportLimitRules.findOpenDuplicateWithin50m(lat, lng, recentReports)
        if (nearbyOpen != null) {
            return Result.failure(
                IllegalStateException(
                    "An open report (${nearbyOpen.reportId} in ${nearbyOpen.zoneId}) already exists within 50 m. Tap 'Still flooded' on that pin to confirm it instead."
                )
            )
        }

        val serverTime = FieldValue.serverTimestamp()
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
                "createdAt" to serverTime,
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
                "createdAt" to serverTime
            )
        )
        batch.set(
            reportRef.collection("confirmations").document(user.uid),
            mapOf("userId" to user.uid, "createdAt" to serverTime)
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
                    "createdAt" to serverTime
                )
            )
        }

        batch.commit().await()
        return Result.success(reportId)
    }

    suspend fun hasUserConfirmed(reportId: String): Boolean {
        val uid = auth.currentUser?.uid ?: return false
        return existsOrFalse(db.collection("reports").document(reportId).collection("confirmations").document(uid))
    }

    suspend fun hasUserFlagged(reportId: String): Boolean {
        val uid = auth.currentUser?.uid ?: return false
        return existsOrFalse(db.collection("reports").document(reportId).collection("flags").document(uid))
    }

    /** False when offline with no copy saved on the phone, so opening a pin offline never closes the app. */
    private suspend fun existsOrFalse(doc: DocumentReference): Boolean = try {
        doc.get().await().exists()
    } catch (_: FirebaseFirestoreException) {
        false
    }

    /**
     * Checks via reports_private/{reportId} whether the current user owns this report.
     * Non-owners get PERMISSION_DENIED from firestore.rules, safely returning false.
     */
    suspend fun isOwnReport(reportId: String): Boolean {
        val uid = auth.currentUser?.uid ?: return false
        return try {
            val snap = db.collection("reports_private").document(reportId).get().await()
            snap.exists() && snap.getString("createdBy") == uid
        } catch (_: Exception) {
            false
        }
    }

    suspend fun confirmReport(
        reportId: String,
        userLat: Double? = null,
        userLng: Double? = null
    ): Result<ConfirmationOutcome> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Sign in with your UM email to confirm."))
        if (!user.isEmailVerified || !isUmEmail(user.email)) {
            return Result.failure(IllegalStateException("Only verified @siswa.um.edu.my or @um.edu.my emails can confirm."))
        }
        if (userLat != null && userLng != null && !isInsideUm(userLat, userLng)) {
            return Result.failure(IllegalArgumentException("You must be inside Universiti Malaya campus to confirm a report."))
        }
        db.requireInternet().onFailure { return Result.failure(it) }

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
                if (!reportSnap.exists()) throw IllegalStateException("Report not found.")
                val confirmSnap = tx.get(confirmRef)
                val currentCount = (reportSnap.getLong("confirmCount") ?: 1L).toInt()
                val currentStatus = reportSnap.getString("status") ?: "unconfirmed"
                val createdAt = reportSnap.getTimestamp("createdAt")
                val isStale = createdAt != null &&
                    (System.currentTimeMillis() - createdAt.toDate().time) > ConfirmationRules.STALE_WINDOW_MS

                val (updatedCount, nextStatus) = ConfirmationRules.nextState(
                    currentCount = currentCount,
                    currentStatus = currentStatus,
                    alreadyConfirmedByUser = confirmSnap.exists(),
                    isStaff = isStaff,
                    isStale = isStale
                ).getOrThrow()

                tx.set(confirmRef, mapOf("userId" to user.uid, "createdAt" to FieldValue.serverTimestamp()))
                tx.update(reportRef, mapOf("confirmCount" to updatedCount, "status" to nextStatus))
                ConfirmationOutcome(updatedCount, nextStatus, isStaff)
            }.await()
            Result.success(outcome)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * FR3.3: Atomic "Report a problem" photo flag transaction (1 flag per student;
     * 3 flags from distinct students hide the photo until staff review).
     */
    suspend fun flagReportPhoto(reportId: String, reason: String): Result<FlagOutcome> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Sign in with your UM email to report a problem."))
        if (!user.isEmailVerified || !isUmEmail(user.email)) {
            return Result.failure(IllegalStateException("Only verified @siswa.um.edu.my or @um.edu.my emails can flag photos."))
        }
        db.requireInternet().onFailure { return Result.failure(it) }

        val reportRef = db.collection("reports").document(reportId)
        val flagRef = reportRef.collection("flags").document(user.uid)

        return try {
            val outcome = db.runTransaction { tx ->
                val reportSnap = tx.get(reportRef)
                if (!reportSnap.exists()) throw IllegalStateException("Report not found.")
                val currentFlagCount = (reportSnap.getLong("flagCount") ?: 0L).toInt()
                val validated = ReportLimitRules.validateFlag(
                    alreadyFlaggedByUser = tx.get(flagRef).exists(),
                    reason = reason,
                    currentFlagCount = currentFlagCount
                ).getOrThrow()

                tx.set(
                    flagRef,
                    mapOf(
                        "userId" to user.uid,
                        "reason" to reason,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(reportRef, mapOf("flagCount" to validated.newFlagCount))
                validated
            }.await()
            Result.success(outcome)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * FR3.3: Atomically deletes the report, its reports_private record, and all
     * subcollection docs (photos, confirmations, flags) in one WriteBatch.
     * Deleting reports_private/{reportId} immediately frees the reporter's 5/day slot.
     */
    suspend fun deleteOwnReport(reportId: String): Result<Unit> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Sign in with your UM email to delete your report."))
        if (!user.isEmailVerified || !isUmEmail(user.email)) {
            return Result.failure(IllegalStateException("Only verified UM accounts can delete reports."))
        }
        db.requireInternet().onFailure { return Result.failure(it) }

        return try {
            val reportRef = db.collection("reports").document(reportId)
            val photosSnap = reportRef.collection("photos").get().await()
            val confirmationsSnap = reportRef.collection("confirmations").get().await()
            val flagsSnap = reportRef.collection("flags").get().await()

            val batch = db.batch()
            photosSnap.documents.forEach { batch.delete(it.reference) }
            confirmationsSnap.documents.forEach { batch.delete(it.reference) }
            flagsSnap.documents.forEach { batch.delete(it.reference) }
            batch.delete(reportRef)
            batch.delete(db.collection("reports_private").document(reportId))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
