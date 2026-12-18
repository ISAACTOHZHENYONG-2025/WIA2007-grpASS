package my.edu.um.rainready.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import my.edu.um.rainready.R

/** FR4.2: a new official notice, shown once as a pop-up while the app is open. */
@Composable
fun StaffNoticeDialog(
    text: String,
    onDismiss: () -> Unit,
    onViewAll: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.home_official_notice)) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.notice_popup_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onViewAll) { Text(stringResource(R.string.home_view_all_notices)) }
        },
    )
}
