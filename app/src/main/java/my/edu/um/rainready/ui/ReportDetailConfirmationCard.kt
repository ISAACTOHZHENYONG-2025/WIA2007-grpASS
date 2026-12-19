package my.edu.um.rainready.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import my.edu.um.rainready.R
import my.edu.um.rainready.data.ReportItem
import my.edu.um.rainready.data.ReportLimitRules
import my.edu.um.rainready.data.ReportRepository
import my.edu.um.rainready.model.LocalizedReportError

/**
 * FR3.2 & FR3.3 Report Detail Card:
 * - Safe confirmation ("Still flooded")
 * - "Report a problem" dialog with reason picker (face visible / wrong place / spam)
 *   and auto-hides photos once flagCount >= 3 until staff review
 * - "Delete my report" button (visible only to the original reporter) with confirmation dialog
 */
@Composable
fun ReportDetailConfirmationCard(
    report: ReportItem,
    repository: ReportRepository = remember { ReportRepository() },
    onUpdated: () -> Unit = {},
    onDeleted: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmCount by remember(report.reportId) { mutableIntStateOf(report.confirmCount) }
    var flagCount by remember(report.reportId) { mutableIntStateOf(report.flagCount) }
    var status by remember(report.reportId) { mutableStateOf(report.status) }
    var alreadyConfirmed by remember(report.reportId) { mutableStateOf(false) }
    var alreadyFlagged by remember(report.reportId) { mutableStateOf(false) }
    var isOwner by remember(report.reportId) { mutableStateOf(false) }

    var isConfirming by remember { mutableStateOf(false) }
    var isDeleting by remember { mutableStateOf(false) }
    var showFlagDialog by remember { mutableStateOf(false) }
    var selectedFlagReason by remember { mutableStateOf("face visible") }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(report.reportId) {
        alreadyConfirmed = repository.hasUserConfirmed(report.reportId)
        alreadyFlagged = repository.hasUserFlagged(report.reportId)
        isOwner = repository.isOwnReport(report.reportId)
    }

    // "Report a problem" reason picker dialog (FR3.3)
    if (showFlagDialog) {
        // Resolve strings before AlertDialog opens its own window so live EN/BM switching holds (FR1.1).
        val flagDialogTitle = stringResource(R.string.flag_dialog_title)
        val flagDialogHelp = stringResource(R.string.flag_dialog_help)
        val flagSubmitLabel = stringResource(R.string.flag_submit_button)
        val cancelLabel = stringResource(R.string.report_dialog_cancel)
        val reasons = listOf(
            "face visible" to stringResource(R.string.flag_reason_face_visible),
            "wrong place" to stringResource(R.string.flag_reason_wrong_place),
            "spam" to stringResource(R.string.flag_reason_spam)
        )
        AlertDialog(
            onDismissRequest = { showFlagDialog = false },
            title = {
                Text(
                    text = flagDialogTitle,
                    modifier = Modifier.semantics { heading() },
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = flagDialogHelp,
                        style = MaterialTheme.typography.bodySmall
                    )
                    reasons.forEach { (key, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .selectable(
                                    selected = selectedFlagReason == key,
                                    role = Role.RadioButton,
                                    onClick = { selectedFlagReason = key },
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(
                                selected = selectedFlagReason == key,
                                onClick = null
                            )
                            Text(text = label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showFlagDialog = false
                        scope.launch {
                            val res = repository.flagReportPhoto(report.reportId, selectedFlagReason)
                            res.onSuccess { outcome ->
                                flagCount = outcome.newFlagCount
                                alreadyFlagged = true
                                feedbackMessage = if (outcome.photoHidden) {
                                    context.getString(R.string.flag_recorded_hidden, flagCount)
                                } else {
                                    context.getString(R.string.flag_recorded_count, flagCount)
                                }
                                onUpdated()
                            }.onFailure { err ->
                                feedbackMessage = LocalizedReportError.resolve(
                                    context,
                                    err.message,
                                    R.string.flag_failed,
                                )
                            }
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(flagSubmitLabel)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showFlagDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(cancelLabel)
                }
            }
        )
    }

    // "Delete my report" confirmation dialog (FR3.3)
    if (showDeleteDialog) {
        val deleteTitle = stringResource(R.string.delete_report_dialog_title)
        val deleteBody = stringResource(R.string.delete_report_dialog_body)
        val deleteConfirm = stringResource(R.string.delete_report_confirm)
        val cancelLabel = stringResource(R.string.report_dialog_cancel)
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = {
                Text(
                    text = deleteTitle,
                    modifier = Modifier.semantics { heading() },
                )
            },
            text = {
                Text(deleteBody)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        scope.launch {
                            isDeleting = true
                            val res = repository.deleteOwnReport(report.reportId)
                            isDeleting = false
                            res.onSuccess {
                                feedbackMessage = context.getString(R.string.delete_report_success)
                                onDeleted()
                            }.onFailure { err ->
                                feedbackMessage = LocalizedReportError.resolve(
                                    context,
                                    err.message,
                                    R.string.delete_report_failed,
                                )
                            }
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        deleteConfirm,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(cancelLabel)
                }
            }
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val categoryText = when (report.category.trim().lowercase()) {
                "flood" -> stringResource(R.string.category_flood)
                "fallen_tree", "fallen tree" -> stringResource(R.string.category_fallen_tree)
                "blocked_drain", "blocked drain" -> stringResource(R.string.category_blocked_drain)
                else -> report.category.replaceFirstChar { it.uppercase() }
            }
            val statusLabel = when (status.trim().lowercase()) {
                "confirmed" -> stringResource(R.string.confirm_status_confirmed)
                "fixed" -> stringResource(R.string.confirm_status_fixed)
                "unconfirmed" -> stringResource(R.string.confirm_status_unconfirmed)
                else -> status
            }
            Text(
                text = "${report.zoneId} • $categoryText",
                style = MaterialTheme.typography.titleMedium
            )
            if (report.note.isNotBlank()) {
                Text(text = report.note, style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                text = stringResource(R.string.confirm_status, statusLabel, confirmCount),
                style = MaterialTheme.typography.labelLarge
            )

            // Hide photos once flagCount >= 3 (FR3.3)
            if (ReportLimitRules.shouldHidePhotos(flagCount)) {
                Text(
                    text = stringResource(R.string.flag_photos_hidden_notice, flagCount),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            feedbackMessage?.let { msg ->
                Text(
                    text = msg,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            isConfirming = true
                            feedbackMessage = null
                            val res = repository.confirmReport(report.reportId)
                            isConfirming = false
                            res.onSuccess { outcome ->
                                confirmCount = outcome.newConfirmCount
                                status = outcome.newStatus
                                alreadyConfirmed = true
                                feedbackMessage = if (outcome.confirmedByStaff) {
                                    context.getString(R.string.confirm_by_staff)
                                } else {
                                    context.getString(R.string.confirm_recorded, confirmCount)
                                }
                                onUpdated()
                            }.onFailure { err ->
                                feedbackMessage = LocalizedReportError.resolve(
                                    context,
                                    err.message,
                                    R.string.confirm_failed,
                                )
                            }
                        }
                    },
                    enabled = !isConfirming && !alreadyConfirmed && status != "fixed",
                    modifier = Modifier.weight(1f)
                ) {
                    if (isConfirming) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text(
                            stringResource(
                                if (alreadyConfirmed) R.string.confirm_button_confirmed
                                else R.string.confirm_button_still_flooded
                            )
                        )
                    }
                }

                OutlinedButton(
                    onClick = { showFlagDialog = true },
                    enabled = !alreadyFlagged
                ) {
                    Text(
                        stringResource(
                            if (alreadyFlagged) R.string.flag_button_flagged
                            else R.string.flag_button
                        )
                    )
                }
            }

            if (isOwner) {
                OutlinedButton(
                    onClick = { showDeleteDialog = true },
                    enabled = !isDeleting,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        stringResource(
                            if (isDeleting) R.string.delete_report_deleting
                            else R.string.delete_report_button
                        )
                    )
                }
            }
        }
    }
}
