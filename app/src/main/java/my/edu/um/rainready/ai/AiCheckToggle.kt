package my.edu.um.rainready.ai

import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview as Preview1

@Composable
fun AiCheckToggle(settings: AiCheckSettings) {
    var enabled by remember { mutableStateOf(settings.enabled) }
    var showNotice by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("AI photo category suggestion", style = MaterialTheme.typography.titleMedium)
            Text(
                "Off by default. You can report without it.",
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
                }
            }
        )
    }

    if (showNotice) {
        AlertDialog(
            onDismissRequest = { showNotice = false },
            title = { Text("Before you turn this on") },
            text = {
                Text(
                    "If on, the blurred photo (no location or time data) is sent to " +
                            "Google Gemini to suggest flood, fallen tree or blocked drain.\n\n" +
                            "Because we use Google's free tier, Google may use what is sent to " +
                            "improve its products, and people may review it.\n\n" +
                            "You choose the final category. You can turn this off any time, " +
                            "and reporting works without it."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    settings.enabled = true
                    enabled = true
                    showNotice = false
                }) { Text("Turn on") }
            },
            dismissButton = {
                TextButton(onClick = { showNotice = false }) { Text("Cancel") }
            }
        )
    }

}

@Preview1(showBackground = true)
@Composable
fun AiCheckTogglePreview() {
    AiCheckToggle(AiCheckSettings(LocalContext.current))
}