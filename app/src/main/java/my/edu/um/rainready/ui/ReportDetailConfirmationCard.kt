package my.edu.um.rainready.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import my.edu.um.rainready.data.ReportItem
import my.edu.um.rainready.data.ReportLimitRules
import my.edu.um.rainready.data.ReportRepository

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
        val reasons = listOf(
            "face visible" to "Unblurred face visible",
            "wrong place" to "Wrong campus location",
            "spam" to "Spam or not a hazard"
        )
        AlertDialog(
            onDismissRequest = { showFlagDialog = false },
            title = { Text("Report a Problem") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "3 flags from different students will hide the photo until staff review.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    reasons.forEach { (key, label) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = selectedFlagReason == key,
                                onClick = { selectedFlagReason = key }
                            )
                            Text(text = label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showFlagDialog = false
                    scope.launch {
                        val res = repository.flagReportPhoto(report.reportId, selectedFlagReason)
                        res.onSuccess { outcome ->
                            flagCount = outcome.newFlagCount
                            alreadyFlagged = true
                            feedbackMessage = if (outcome.photoHidden) {
                                "Photo flagged ($flagCount/3) and hidden until staff review."
                            } else {
                                "Problem reported ($flagCount/3 flags)."
                            }
                            onUpdated()
                        }.onFailure { err ->
                            feedbackMessage = err.message ?: "Could not flag report."
                        }
                    }
                }) {
                    Text("Submit Flag")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFlagDialog = false }) { Text("Cancel") }
            }
        )
    }

    // "Delete my report" confirmation dialog (FR3.3)
    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Your Report?") },
            text = {
                Text("This permanently removes your report, photos, and confirmations, and frees up 1 slot in your daily 5-report limit.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    scope.launch {
                        isDeleting = true
                        val res = repository.deleteOwnReport(report.reportId)
                        isDeleting = false
                        res.onSuccess {
                            feedbackMessage = "Report deleted. Your daily slot has been freed."
                            onDeleted()
                        }.onFailure { err ->
                            feedbackMessage = err.message ?: "Could not delete report."
                        }
                    }
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") }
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
            Text(
                text = "${report.zoneId} • ${report.category.replaceFirstChar { it.uppercase() }}",
                style = MaterialTheme.typography.titleMedium
            )
            if (report.note.isNotBlank()) {
                Text(text = report.note, style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                text = "Status: $status ($confirmCount / 3 confirmations)",
                style = MaterialTheme.typography.labelLarge
            )

            // Hide photos once flagCount >= 3 (FR3.3)
            if (ReportLimitRules.shouldHidePhotos(flagCount)) {
                Text(
                    text = "Photos hidden pending staff review ($flagCount flags).",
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
                                    "Confirmed by staff."
                                } else {
                                    "Thanks! Confirmation recorded ($confirmCount/3)."
                                }
                                onUpdated()
                            }.onFailure { err ->
                                feedbackMessage = err.message ?: "Could not confirm report."
                            }
                        }
                    },
                    enabled = !isConfirming && !alreadyConfirmed && status != "fixed",
                    modifier = Modifier.weight(1f)
                ) {
                    if (isConfirming) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    } else {
                        Text(if (alreadyConfirmed) "Confirmed" else "Still flooded")
                    }
                }

                OutlinedButton(
                    onClick = { showFlagDialog = true },
                    enabled = !alreadyFlagged
                ) {
                    Text(if (alreadyFlagged) "Flagged" else "Report a problem")
                }
            }

            if (isOwner) {
                OutlinedButton(
                    onClick = { showDeleteDialog = true },
                    enabled = !isDeleting,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isDeleting) "Deleting..." else "Delete My Report")
                }
            }
        }
    }
}
