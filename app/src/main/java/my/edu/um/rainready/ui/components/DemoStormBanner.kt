package my.edu.um.rainready.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import my.edu.um.rainready.R

/**
 * Persistent high-contrast banner shown at the top of the app whenever the "Simulate storm"
 * demo switch is enabled, fulfilling `docs/DEMO_VIDEO_SCRIPT.md` section 2.1.
 */
@Composable
fun DemoStormBanner(
    onTurnOff: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color(0xFF4A148C),
        contentColor = Color.White,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.demo_storm_banner),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) {
                        liveRegion = LiveRegionMode.Polite
                    },
            )
            TextButton(
                onClick = onTurnOff,
                modifier = Modifier
                    .widthIn(min = 48.dp)
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.demo_storm_turn_off),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color(0xFFFFE082),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
