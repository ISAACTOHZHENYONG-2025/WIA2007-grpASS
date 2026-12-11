package my.edu.um.rainready.data

import android.util.Log
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Reads one report for the sheet that opens when a report pin on the map is tapped (FR3.2).
 * Anyone can read `reports`, so the sheet opens when signed out too; confirming still needs a
 * verified UM account ([ReportRepository.confirmReport]).
 */
class ReportLookup(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    /**
     * The report, or null when it no longer exists (deleted by its reporter or by staff). A failure
     * means it could not be read, for example offline before the report was ever loaded.
     */
    suspend fun find(reportId: String): Result<ReportItem?> = try {
        val snap = db.collection("reports").document(reportId).get().await()
        Result.success(snap.data?.let { toReportItem(snap.id, it) })
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        Log.w(TAG, "Loading report $reportId failed", error)
        Result.failure(error)
    }

    companion object {
        private const val TAG = "ReportLookup"

        /** A `reports` document as a [ReportItem]. Missing or wrongly typed fields get the same defaults as a new report. */
        fun toReportItem(reportId: String, data: Map<String, Any?>): ReportItem {
            val blank = ReportItem(reportId = reportId)
            return blank.copy(
                zoneId = data["zoneId"] as? String ?: blank.zoneId,
                category = data["category"] as? String ?: blank.category,
                note = data["note"] as? String ?: blank.note,
                lat = (data["lat"] as? Number)?.toDouble() ?: blank.lat,
                lng = (data["lng"] as? Number)?.toDouble() ?: blank.lng,
                createdAt = data["createdAt"] as? Timestamp ?: blank.createdAt,
                status = data["status"] as? String ?: blank.status,
                confirmCount = (data["confirmCount"] as? Number)?.toInt() ?: blank.confirmCount,
                photoCount = (data["photoCount"] as? Number)?.toInt() ?: blank.photoCount,
                flagCount = (data["flagCount"] as? Number)?.toInt() ?: blank.flagCount,
                fixedAt = data["fixedAt"] as? Timestamp,
            )
        }
    }
}
