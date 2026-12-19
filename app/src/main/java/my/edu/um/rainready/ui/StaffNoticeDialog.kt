package my.edu.um.rainready.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import my.edu.um.rainready.R

/** FR4.2: a new official notice, shown once as a pop-up while the app is open. */
@Composable
fun StaffNoticeDialog(
    text: String,
    onDismiss: () -> Unit,
    onViewAll: () -> Unit,
) {
    // Resolve the strings here, not inside the AlertDialog slots: the dialog opens its own window,
    // which can miss MainActivity's live EN/BM override and fall back to English (FR1.1,
    // same fix as ColourLegendDialog).
    val titleText = stringResource(R.string.home_official_notice)
    val okText = stringResource(R.string.notice_popup_ok)
    val viewAllText = stringResource(R.string.home_view_all_notices)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = titleText,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = { Text(text) },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(okText) }
        },
        dismissButton = {
            TextButton(
                onClick = onViewAll,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(viewAllText) }
        },
    )
}
