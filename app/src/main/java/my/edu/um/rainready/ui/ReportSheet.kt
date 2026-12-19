package my.edu.um.rainready.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import my.edu.um.rainready.R
import my.edu.um.rainready.data.ReportItem
import my.edu.um.rainready.data.ReportLookup

/**
 * The sheet that opens when a report pin on the map is tapped (FR3.2): it loads the report and shows
 * [ReportDetailConfirmationCard], where a signed-in UM student can confirm it ("Still flooded") or
 * report a problem with it. Swipe down or tap outside to close.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportSheet(
    reportId: String,
    onDismiss: () -> Unit,
    lookup: ReportLookup = remember { ReportLookup() },
) {
    var attempt by remember(reportId) { mutableIntStateOf(0) }
    val load by produceState<ReportLoad>(ReportLoad.Loading, reportId, attempt) {
        value = ReportLoad.Loading
        value = lookup.find(reportId).fold(
            onSuccess = { report -> if (report == null) ReportLoad.Gone else ReportLoad.Loaded(report) },
            onFailure = { ReportLoad.Failed },
        )
    }

    // Capture the localized context/resources from RainReadyApp before ModalBottomSheet creates its own window.
    val localizedContext = LocalContext.current
    val localizedConfig = LocalConfiguration.current
    val localizedResources = LocalResources.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        CompositionLocalProvider(
            LocalContext provides localizedContext,
            LocalConfiguration provides localizedConfig,
            LocalResources provides localizedResources,
        ) {
            when (val now = load) {
                ReportLoad.Loading -> SheetMessage(stringResource(R.string.report_sheet_loading), busy = true)
                ReportLoad.Gone -> SheetMessage(stringResource(R.string.report_sheet_gone))
                ReportLoad.Failed -> SheetMessage(stringResource(R.string.report_sheet_failed)) {
                    TextButton(
                        onClick = { attempt++ },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.report_sheet_retry)) }
                }
                is ReportLoad.Loaded -> ReportDetailConfirmationCard(
                    report = now.report,
                    onDeleted = onDismiss,
                )
            }
        }
    }
}

private sealed interface ReportLoad {
    data object Loading : ReportLoad
    data object Gone : ReportLoad
    data object Failed : ReportLoad
    data class Loaded(val report: ReportItem) : ReportLoad
}

@Composable
private fun SheetMessage(text: String, busy: Boolean = false, action: (@Composable () -> Unit)? = null) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Text(text, style = MaterialTheme.typography.bodyLarge)
        }
        action?.invoke()
    }
}
