package my.edu.um.rainready.model

import android.content.Context
import androidx.annotation.StringRes
import my.edu.um.rainready.R
import my.edu.um.rainready.data.NO_INTERNET_MESSAGE

/**
 * Maps known English [my.edu.um.rainready.data.ReportRepository] error messages to localized
 * string resources so Malay UI users do not see raw English error banners on Lapor / Confirm / Flag.
 */
object LocalizedReportError {

    @StringRes
    fun stringResFor(rawMessage: String?): Int? {
        val msg = rawMessage?.trim() ?: return null
        return when {
            msg == NO_INTERNET_MESSAGE -> R.string.report_err_no_internet
            msg == "Please sign in with your UM email first." -> R.string.report_err_sign_in_report
            msg == "Only verified @siswa.um.edu.my or @um.edu.my emails can report." -> R.string.report_err_um_email_report
            msg.startsWith("Invalid zone ID:") -> R.string.report_err_invalid_zone
            msg == "Location is outside Universiti Malaya campus bounds." -> R.string.report_err_outside_um
            msg == "Attach 1 to 3 blurred photos before submitting." -> R.string.report_err_attach_photos
            msg.startsWith("Daily limit reached (5 reports per day)") ||
                msg.startsWith("Daily limit reached (5 reports per person per day)") -> R.string.report_err_daily_limit
            msg == "A report was already posted for this zone in the last hour." ||
                msg.startsWith("Limit reached: only 1 new report per zone per hour") -> R.string.report_err_hourly_zone_limit
            msg == "Sign in with your UM email to confirm." -> R.string.report_err_sign_in_confirm
            msg == "Only verified @siswa.um.edu.my or @um.edu.my emails can confirm." -> R.string.report_err_um_email_confirm
            msg == "Report not found." -> R.string.report_err_not_found
            msg == "You have already confirmed this report." -> R.string.report_err_already_confirmed
            msg == "This report has already been marked fixed." -> R.string.report_err_already_fixed
            msg == "This report is older than 6 hours and can no longer be confirmed." -> R.string.report_err_stale_confirm
            msg == "Sign in with your UM email to flag a photo." -> R.string.report_err_sign_in_flag
            msg == "Sign in with your UM email to report a problem." -> R.string.report_err_sign_in_flag
            msg == "Only verified @siswa.um.edu.my or @um.edu.my emails can flag photos." -> R.string.report_err_um_email_flag
            msg == "You have already flagged this report." -> R.string.report_err_already_flagged
            msg == "Sign in with your UM email to delete your report." -> R.string.report_err_sign_in_delete
            msg == "Only verified UM accounts can delete reports." -> R.string.report_err_um_email_delete
            msg == "You must be inside Universiti Malaya campus to confirm a report." -> R.string.report_err_outside_um_confirm
            msg.startsWith("An open report (") && msg.contains("already exists within 50 m") -> R.string.report_err_duplicate_within_50m
            else -> null
        }
    }

    fun resolve(context: Context, rawMessage: String?, @StringRes fallbackResId: Int): String {
        val mapped = stringResFor(rawMessage)
        if (mapped != null) return context.getString(mapped)
        val clean = rawMessage?.trim()
        return if (!clean.isNullOrEmpty()) clean else context.getString(fallbackResId)
    }
}
