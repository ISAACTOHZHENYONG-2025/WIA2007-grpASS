package my.edu.um.rainready.ui

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import my.edu.um.rainready.R
import my.edu.um.rainready.data.StaffAdminRepository
import my.edu.um.rainready.data.StaffAdminRules
import java.util.Date

@Composable
fun NoticesScreen(
    repository: StaffAdminRepository = remember { StaffAdminRepository() },
) {
    val context = LocalContext.current
    val isMalay = remember {
        context.getSharedPreferences("rainready_settings", Context.MODE_PRIVATE)
            .getString("language", "en") == "ms"
    }
    val notices by repository.observeNotices().collectAsState(initial = emptyList())

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.tab_notices),
            style = MaterialTheme.typography.headlineMedium,
        )

        if (notices.isEmpty()) {
            Text(
                text = if (isMalay) {
                    "Tiada notis rasmi kakitangan buat masa ini."
                } else {
                    "No official staff notices at the moment."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            notices.forEach { notice ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = StaffAdminRules.displayNoticeText(
                                textEn = notice.textEn,
                                textMs = notice.textMs,
                                isMalay = isMalay,
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        notice.createdAtMillis?.let { millis ->
                            val formatted = DateFormat.getMediumDateFormat(context).format(Date(millis)) +
                                " · " + DateFormat.getTimeFormat(context).format(Date(millis))
                            Text(
                                text = formatted,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
