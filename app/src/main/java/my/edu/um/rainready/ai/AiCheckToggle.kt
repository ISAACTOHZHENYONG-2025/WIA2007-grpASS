package my.edu.um.rainready.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import my.edu.um.rainready.R
import androidx.compose.ui.tooling.preview.Preview as Preview1

@Composable
fun AiCheckToggle(
    settings: AiCheckSettings,
    modifier: Modifier = Modifier,
    onEnabledChanged: (Boolean) -> Unit = {},
) {
    var enabled by remember { mutableStateOf(settings.enabled) }
    var showNotice by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                stringResource(R.string.ai_check_title),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                stringResource(R.string.ai_check_subtitle),
                style = MaterialTheme.typography.bodySmall
            )
        }
        Switch(
            checked = enabled,
            onCheckedChange = { wantOn ->
                if (wantOn) {
                    showNotice = true
                } else {
                    settings.enabled = false
                    enabled = false
                    onEnabledChanged(false)
                }
            }
        )
    }

    if (showNotice) {
        // Resolve localized strings in the parent composition so the Dialog window keeps the app's chosen language.
        val noticeTitle = stringResource(R.string.ai_check_notice_title)
        val noticeBody = stringResource(R.string.ai_check_notice_body)
        val turnOnLabel = stringResource(R.string.ai_check_turn_on)
        val cancelLabel = stringResource(R.string.ai_check_cancel)

        AlertDialog(
            onDismissRequest = { showNotice = false },
            title = { Text(noticeTitle) },
            text = { Text(noticeBody) },
            confirmButton = {
                TextButton(onClick = {
                    settings.enabled = true
                    enabled = true
                    showNotice = false
                    onEnabledChanged(true)
                }) { Text(turnOnLabel) }
            },
            dismissButton = {
                TextButton(onClick = { showNotice = false }) {
                    Text(cancelLabel)
                }
            }
        )
    }
}

@Preview1(showBackground = true)
@Composable
fun AiCheckTogglePreview() {
    AiCheckToggle(AiCheckSettings(LocalContext.current))
}