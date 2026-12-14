package my.edu.um.rainready.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import my.edu.um.rainready.R
import my.edu.um.rainready.data.ReportItem
import my.edu.um.rainready.data.ReportRepository
import my.edu.um.rainready.model.LocalizedReportError

/**
 * FR3.2 Safe Report Confirmation Card/Sheet.
 * - Shows live confirmCount (e.g., 2 / 3 confirmations).
 * - Disables the button while confirming or if this user already confirmed.
 * - Uses ReportRepository.confirmReport() Firestore Transaction so simultaneous
 *   taps never lose a count and 1 account = 1 vote.
 */
@Composable
fun ReportDetailConfirmationCard(
    report: ReportItem,
    repository: ReportRepository = remember { ReportRepository() },
    onUpdated: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmCount by remember(report.reportId) { mutableIntStateOf(report.confirmCount) }
    var status by remember(report.reportId) { mutableStateOf(report.status) }
    var alreadyConfirmed by remember(report.reportId) { mutableStateOf(false) }
    var isConfirming by remember { mutableStateOf(false) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(report.reportId) {
        alreadyConfirmed = repository.hasUserConfirmed(report.reportId)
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
                        CircularProgressIndicator(modifier = Modifier.size(18.dp))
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
                    onClick = {
                        scope.launch {
                            val res = repository.flagReportPhoto(report.reportId, "face visible")
                            feedbackMessage = res.fold(
                                onSuccess = { context.getString(R.string.flag_recorded) },
                                onFailure = {
                                    LocalizedReportError.resolve(
                                        context,
                                        it.message,
                                        R.string.flag_failed,
                                    )
                                }
                            )
                        }
                    }
                ) {
                    Text(stringResource(R.string.flag_button))
                }
            }
        }
    }
}
