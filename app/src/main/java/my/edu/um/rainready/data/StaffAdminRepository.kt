package my.edu.um.rainready.data

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class OfficialNotice(
    val noticeId: String,
    val textEn: String,
    val textMs: String,
    val createdAtMillis: Long?,
)

data class AdminReportSummary(
    val reportId: String,
    val zoneId: String,
    val category: String,
    val note: String,
    val status: String,
    val confirmCount: Int,
    val photoCount: Int,
    val flagCount: Int,
    val createdAtMillis: Long?,
    val fixedAtMillis: Long?,
)

data class AdminReportPhoto(
    val photoId: String,
    val imageBase64: String,
    val widthPx: Int,
    val heightPx: Int,
)

data class CleanupSummary(
    val reportsCleaned: Int,
    val photosDeleted: Int,
)

data class ZoneOverrideSummary(
    val zoneId: String,
    val staffOverride: String,
    val staffOverrideUntilMillis: Long?,
)

data class AdminFeed<T>(
    val data: T,
    val error: String? = null,
)

/**
 * Pure, unit-testable rules for the Staff Admin page (FR1.1, FR1.3, FR2.2, FR3.2, FR3.3, FR4.2).
 */
object StaffAdminRules {
    const val FOURTEEN_DAYS_MS = 14L * 24 * 60 * 60 * 1000
    const val MAX_OVERRIDE_HOURS = 12
    val VALID_ZONES: Set<String> = (1..10).map { "Z$it" }.toSet()
    val VALID_OVERRIDES: Set<String> = setOf("", "green", "yellow", "red")

    /** FR1.1: Show Malay notice if Malay is selected and non-empty; otherwise fall back to English. */
    fun displayNoticeText(textEn: String, textMs: String, isMalay: Boolean): String =
        if (isMalay && textMs.isNotBlank()) textMs.trim() else textEn.trim()

    /** FR4.2 / firestore.rules: English notice text is required. */
    fun validateNotice(textEn: String, textMs: String): Result<Pair<String, String>> {
        val cleanEn = textEn.trim()
        val cleanMs = textMs.trim()
        if (cleanEn.isEmpty()) {
            return Result.failure(IllegalArgumentException("English notice text cannot be empty."))
        }
        return Result.success(cleanEn to cleanMs)
    }

    /** FR2.2 / DATA_LAYOUT 3.1: Staff override colour and duration (max 12 hours). */
    fun validateOverride(zoneId: String, colour: String, durationHours: Int): Result<Int> {
        if (zoneId !in VALID_ZONES) {
            return Result.failure(IllegalArgumentException("Invalid zone ID: $zoneId"))
        }
        if (colour !in VALID_OVERRIDES) {
            return Result.failure(IllegalArgumentException("Invalid override colour: $colour"))
        }
        if (colour.isEmpty()) return Result.success(0)
        return Result.success(durationHours.coerceIn(1, MAX_OVERRIDE_HOURS))
    }

    /** FR3.3: Cutoff epoch ms for 14-day photo cleanup (also used to bound the Firestore `createdAt` query). */
    fun cleanupCutoffMillis(nowMillis: Long): Long = nowMillis - FOURTEEN_DAYS_MS

    /** FR3.3: Photos are eligible for cleanup 14 days after fixed, or 14 days after creation if never fixed. */
    fun isEligibleForPhotoCleanup(
        createdAtMillis: Long?,
        fixedAtMillis: Long?,
        nowMillis: Long,
    ): Boolean {
        val cutoff = cleanupCutoffMillis(nowMillis)
        val reference = fixedAtMillis ?: createdAtMillis ?: return false
        return reference <= cutoff
    }

    /** Anonymous time-to-fix metric (minutes) for `stats/{statId}`. */
    fun timeToFixMinutes(createdAtMillis: Long?, fixedAtMillis: Long?): Long? {
        if (createdAtMillis == null || fixedAtMillis == null || fixedAtMillis < createdAtMillis) return null
        return (fixedAtMillis - createdAtMillis) / 60_000L
    }
}

class StaffAdminRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
    /** Verifies against Firestore server that the signed-in verified UM user is in `admins/{uid}`. */
    suspend fun verifyStaffAccess(): Boolean {
        val user = auth.currentUser ?: return false
        val email = user.email?.trim()?.lowercase(Locale.ROOT) ?: return false
        val domain = email.substringAfterLast("@", "")
        if (!user.isEmailVerified || domain !in setOf("siswa.um.edu.my", "um.edu.my")) {
            return false
        }
        val doc = db.collection("admins").document(user.uid).get(Source.SERVER).await()
        return doc.exists()
    }

    /** Live stream of `zones` overrides by zoneId so staff can see active overrides. */
    fun observeZoneOverrides(): Flow<AdminFeed<Map<String, ZoneOverrideSummary>>> = callbackFlow {
        var latest: Map<String, ZoneOverrideSummary> = emptyMap()
        val reg = db.collection("zones")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(AdminFeed(latest, error.message ?: "Failed to load zone overrides."))
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    latest = snapshot.documents.associate { doc ->
                        doc.id to ZoneOverrideSummary(
                            zoneId = doc.id,
                            staffOverride = doc.getString("staffOverride").orEmpty(),
                            staffOverrideUntilMillis = doc.getTimestamp("staffOverrideUntil")?.toDate()?.time,
                        )
                    }
                    trySend(AdminFeed(latest))
                }
            }
        awaitClose { reg.remove() }
    }

    /** Live stream of official notices, newest first (readable by everyone per FR4.2). */
    fun observeNotices(limit: Long = 30): Flow<AdminFeed<List<OfficialNotice>>> = callbackFlow {
        var latest: List<OfficialNotice> = emptyList()
        val reg = db.collection("notices")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(AdminFeed(latest, error.message ?: "Failed to load notices."))
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    latest = snapshot.documents.map { doc ->
                        OfficialNotice(
                            noticeId = doc.id,
                            textEn = doc.getString("textEn").orEmpty(),
                            textMs = doc.getString("textMs").orEmpty(),
                            createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time,
                        )
                    }
                    trySend(AdminFeed(latest))
                }
            }
        awaitClose { reg.remove() }
    }

    /** Live stream of recent reports for staff moderation, newest first. */
    fun observeReports(limit: Long = 50): Flow<AdminFeed<List<AdminReportSummary>>> = callbackFlow {
        var latest: List<AdminReportSummary> = emptyList()
        val reg = db.collection("reports")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(AdminFeed(latest, error.message ?: "Failed to load reports."))
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    latest = snapshot.documents.map { doc ->
                        AdminReportSummary(
                            reportId = doc.id,
                            zoneId = doc.getString("zoneId").orEmpty(),
                            category = doc.getString("category").orEmpty(),
                            note = doc.getString("note").orEmpty(),
                            status = doc.getString("status") ?: "unconfirmed",
                            confirmCount = (doc.get("confirmCount") as? Number)?.toInt() ?: 1,
                            photoCount = (doc.get("photoCount") as? Number)?.toInt() ?: 0,
                            flagCount = (doc.get("flagCount") as? Number)?.toInt() ?: 0,
                            createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time,
                            fixedAtMillis = doc.getTimestamp("fixedAt")?.toDate()?.time,
                        )
                    }
                    trySend(AdminFeed(latest))
                }
            }
        awaitClose { reg.remove() }
    }

    /** FR4.2: Post a new official notice (EN required, MY optional). */
    suspend fun postNotice(textEn: String, textMs: String): Result<String> = runCatching {
        val (cleanEn, cleanMs) = StaffAdminRules.validateNotice(textEn, textMs).getOrThrow()
        db.requireInternet().getOrThrow()
        val ref = db.collection("notices").document()
        ref.set(
            mapOf(
                "noticeId" to ref.id,
                "textEn" to cleanEn,
                "textMs" to cleanMs,
                "createdAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
        ref.id
    }

    /** Delete an official notice. */
    suspend fun deleteNotice(noticeId: String): Result<Unit> = runCatching {
        db.requireInternet().getOrThrow()
        db.collection("notices").document(noticeId).delete().await()
    }

    /** FR2.2: Set or clear a staff override on `zones/{zoneId}` (max 12 hours). */
    suspend fun setZoneOverride(zoneId: String, colour: String, durationHours: Int = 6): Result<Unit> = runCatching {
        val hours = StaffAdminRules.validateOverride(zoneId, colour, durationHours).getOrThrow()
        db.requireInternet().getOrThrow()
        val until = if (colour.isEmpty()) {
            null
        } else {
            Timestamp(Date(System.currentTimeMillis() + hours * 60L * 60L * 1000L))
        }
        db.collection("zones").document(zoneId).set(
            mapOf(
                "zoneId" to zoneId,
                "staffOverride" to colour,
                "staffOverrideUntil" to until,
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
    }

    /** FR3.2: Staff instant confirmation (matches firestore.rules isValidStaffModeration). */
    suspend fun confirmReport(reportId: String): Result<Unit> = runCatching {
        db.requireInternet().getOrThrow()
        db.collection("reports").document(reportId)
            .update(mapOf("status" to "confirmed", "fixedAt" to null))
            .await()
    }

    /** FR3.3: Staff mark fixed (fixedAt MUST be serverTimestamp per firestore.rules L70). */
    suspend fun markReportFixed(reportId: String): Result<Unit> = runCatching {
        db.requireInternet().getOrThrow()
        db.collection("reports").document(reportId)
            .update(mapOf("status" to "fixed", "fixedAt" to FieldValue.serverTimestamp()))
            .await()
    }

    /** Load photos for a report so staff can review flagged images. */
    suspend fun loadReportPhotos(reportId: String): Result<List<AdminReportPhoto>> = runCatching {
        val snap = db.collection("reports").document(reportId).collection("photos").get().await()
        snap.documents.map { doc ->
            AdminReportPhoto(
                photoId = doc.id,
                imageBase64 = doc.getString("imageBase64").orEmpty(),
                widthPx = (doc.get("widthPx") as? Number)?.toInt() ?: 0,
                heightPx = (doc.get("heightPx") as? Number)?.toInt() ?: 0,
            )
        }.sortedBy { it.photoId }
    }

    /** FR3.3: Delete a single photo from a report. */
    suspend fun deletePhoto(reportId: String, photoId: String): Result<Unit> = runCatching {
        db.requireInternet().getOrThrow()
        db.collection("reports").document(reportId).collection("photos").document(photoId).delete().await()
    }

    /** FR3.3: Clear flags after staff review (deletes `flags/{uid}` and resets `flagCount` to 0). */
    suspend fun clearFlags(reportId: String): Result<Unit> = runCatching {
        db.requireInternet().getOrThrow()
        val reportRef = db.collection("reports").document(reportId)
        val flags = reportRef.collection("flags").get().await()
        val batch = db.batch()
        flags.documents.forEach { batch.delete(it.reference) }
        batch.update(reportRef, "flagCount", 0)
        batch.commit().await()
    }

    /**
     * FR3.3: Delete a report and its private/subcollection docs atomically so
     * `reports_private/{id}` passes `!existsAfter(/reports/{id})` in firestore.rules.
     */
    suspend fun deleteReport(reportId: String): Result<Unit> = runCatching {
        db.requireInternet().getOrThrow()
        val reportRef = db.collection("reports").document(reportId)
        val photos = reportRef.collection("photos").get().await()
        val confirmations = reportRef.collection("confirmations").get().await()
        val flags = reportRef.collection("flags").get().await()
        val batch = db.batch()
        photos.documents.forEach { batch.delete(it.reference) }
        confirmations.documents.forEach { batch.delete(it.reference) }
        flags.documents.forEach { batch.delete(it.reference) }
        batch.delete(reportRef)
        batch.delete(db.collection("reports_private").document(reportId))
        batch.commit().await()
    }

    /**
     * FR3.3: Manual "Clean Now" button — deletes photos from reports fixed > 14 days ago
     * (or created > 14 days ago if never fixed) and writes an anonymous summary to `stats/{id}`.
     */
    suspend fun runCleanupNow(nowMillis: Long = System.currentTimeMillis()): Result<CleanupSummary> = runCatching {
        db.requireInternet().getOrThrow()
        val cutoffTimestamp = Timestamp(Date(StaffAdminRules.cleanupCutoffMillis(nowMillis)))
        val reports = db.collection("reports")
            .whereLessThanOrEqualTo("createdAt", cutoffTimestamp)
            .get()
            .await()
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Kuala_Lumpur")
        }
        var reportsCleaned = 0
        var photosDeleted = 0

        for (doc in reports.documents) {
            val createdMs = doc.getTimestamp("createdAt")?.toDate()?.time
            val fixedMs = doc.getTimestamp("fixedAt")?.toDate()?.time
            if (!StaffAdminRules.isEligibleForPhotoCleanup(createdMs, fixedMs, nowMillis)) continue

            val photosSnap = doc.reference.collection("photos").get().await()
            if (photosSnap.isEmpty) continue

            val batch = db.batch()
            photosSnap.documents.forEach { batch.delete(it.reference) }
            val status = doc.getString("status") ?: "unconfirmed"
            val statData = mapOf(
                "statId" to doc.id,
                "zoneId" to doc.getString("zoneId").orEmpty(),
                "category" to doc.getString("category").orEmpty(),
                "date" to createdMs?.let { dateFmt.format(Date(it)) }.orEmpty(),
                "wasConfirmed" to (status == "confirmed" || status == "fixed"),
                "timeToFixMinutes" to StaffAdminRules.timeToFixMinutes(createdMs, fixedMs),
                "cleanedAt" to FieldValue.serverTimestamp(),
            )
            batch.set(db.collection("stats").document(doc.id), statData)
            batch.commit().await()

            reportsCleaned += 1
            photosDeleted += photosSnap.size()
        }
        CleanupSummary(reportsCleaned = reportsCleaned, photosDeleted = photosDeleted)
    }
}
