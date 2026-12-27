package my.edu.um.rainready.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.text.format.DateFormat
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.edu.um.rainready.R
import my.edu.um.rainready.data.AdminFeed
import my.edu.um.rainready.data.AdminReportPhoto
import my.edu.um.rainready.data.AdminReportSummary
import my.edu.um.rainready.data.CampusData
import my.edu.um.rainready.data.OfficialNotice
import my.edu.um.rainready.data.StaffAdminRepository
import my.edu.um.rainready.model.LocalizedReportError
import my.edu.um.rainready.model.LocalizedZoneText
import my.edu.um.rainready.model.ZoneStatus
import my.edu.um.rainready.model.zoneStatusOf
import my.edu.um.rainready.ui.components.ZoneBadge
import my.edu.um.rainready.ui.components.ZoneSymbol
import java.util.Date

private enum class AdminSection { NOTICES, ZONES, REPORTS, CLEANUP }

private data class PendingConfirmation(
    val title: String,
    val body: String,
    val confirmLabel: String,
    val onConfirm: () -> Unit,
)

@Composable
fun StaffAdminScreen(
    onBack: () -> Unit,
    repository: StaffAdminRepository = remember { StaffAdminRepository() },
) {
    val context = LocalContext.current
    val isMalay = stringResource(R.string.language_code) == "ms"
    val zoneLabels = remember { CampusData.load(context).zoneLabel }
    // Staff actions run here, not in a report's own card: the card is gone once its report is deleted,
    // and its scope with it, before the result can be shown.
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var checkingAccess by remember { mutableStateOf(true) }
    var isStaff by remember { mutableStateOf(false) }
    var section by rememberSaveable { mutableStateOf(AdminSection.NOTICES) }
    var pendingConfirm by remember { mutableStateOf<PendingConfirmation?>(null) }

    fun showFeedback(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(Unit) {
        isStaff = runCatching { repository.verifyStaffAccess() }.getOrDefault(false)
        checkingAccess = false
    }

    // Pre-resolve cancel label before AlertDialog creates its own window (preserves live EN/BM).
    val cancelLabel = stringResource(R.string.report_dialog_cancel)
    pendingConfirm?.let { dialog ->
        AlertDialog(
            onDismissRequest = { pendingConfirm = null },
            title = {
                Text(
                    text = dialog.title,
                    modifier = Modifier.semantics { heading() },
                )
            },
            text = { Text(dialog.body) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingConfirm = null
                        dialog.onConfirm()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(dialog.confirmLabel)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingConfirm = null },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(cancelLabel)
                }
            },
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.back),
                    )
                }
                Text(
                    text = stringResource(R.string.staff_admin_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
            }

            if (checkingAccess) {
                val loadingLabel = stringResource(R.string.staff_admin_checking_access)
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        modifier = Modifier.semantics { contentDescription = loadingLabel },
                    )
                }
                return@Scaffold
            }

            if (!isStaff) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                ) {
                    Text(
                        text = stringResource(R.string.staff_admin_access_denied),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
                return@Scaffold
            }

            val tabs = AdminSection.entries
            PrimaryTabRow(selectedTabIndex = tabs.indexOf(section)) {
                tabs.forEach { tab ->
                    val label = when (tab) {
                        AdminSection.NOTICES -> stringResource(R.string.tab_notices)
                        AdminSection.ZONES -> stringResource(R.string.staff_admin_tab_zones)
                        AdminSection.REPORTS -> stringResource(R.string.staff_admin_tab_reports)
                        AdminSection.CLEANUP -> stringResource(R.string.staff_admin_tab_cleanup)
                    }
                    Tab(
                        selected = section == tab,
                        onClick = { section = tab },
                        text = {
                            Text(
                                text = label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when (section) {
                    AdminSection.NOTICES -> NoticesAdminSection(
                        repository = repository,
                        scope = scope,
                        onFeedback = ::showFeedback,
                        onRequestConfirm = { pendingConfirm = it },
                    )
                    AdminSection.ZONES -> ZoneOverrideAdminSection(
                        repository = repository,
                        scope = scope,
                        zoneLabels = zoneLabels,
                        isMalay = isMalay,
                        onFeedback = ::showFeedback,
                    )
                    AdminSection.REPORTS -> ReportsModerationSection(
                        repository = repository,
                        scope = scope,
                        onFeedback = ::showFeedback,
                        onRequestConfirm = { pendingConfirm = it },
                    )
                    AdminSection.CLEANUP -> CleanupAdminSection(
                        repository = repository,
                        scope = scope,
                        onFeedback = ::showFeedback,
                        onRequestConfirm = { pendingConfirm = it },
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactSpinner() {
    CircularProgressIndicator(
        modifier = Modifier.size(16.dp),
        strokeWidth = 2.dp,
        color = LocalContentColor.current,
    )
    Spacer(Modifier.width(8.dp))
}

@Composable
private fun FeedErrorCard(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(12.dp),
        )
    }
}

@Composable
private fun NoticesAdminSection(
    repository: StaffAdminRepository,
    scope: CoroutineScope,
    onFeedback: (String) -> Unit,
    onRequestConfirm: (PendingConfirmation) -> Unit,
) {
    val context = LocalContext.current
    val noticesFlow = remember(repository) { repository.observeNotices() }
    val noticesFeed by noticesFlow.collectAsState(initial = AdminFeed(emptyList()))
    val notices = noticesFeed.data
    var textEn by rememberSaveable { mutableStateOf("") }
    var textMs by rememberSaveable { mutableStateOf("") }
    var busyKey by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.staff_admin_notices_heading),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )

        OutlinedTextField(
            value = textEn,
            onValueChange = { textEn = it },
            label = { Text(stringResource(R.string.staff_admin_notice_en_label)) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )

        OutlinedTextField(
            value = textMs,
            onValueChange = { textMs = it },
            label = { Text(stringResource(R.string.staff_admin_notice_ms_label)) },
            supportingText = { Text(stringResource(R.string.staff_admin_notice_ms_help)) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )

        Button(
            onClick = {
                scope.launch {
                    busyKey = "post"
                    val res = repository.postNotice(textEn, textMs)
                    busyKey = null
                    res.onSuccess {
                        textEn = ""
                        textMs = ""
                        onFeedback(context.getString(R.string.staff_admin_notice_posted))
                    }.onFailure {
                        onFeedback(
                            LocalizedReportError.resolve(context, it.message, R.string.staff_admin_notice_post_failed),
                        )
                    }
                }
            },
            enabled = busyKey == null && textEn.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            if (busyKey == "post") CompactSpinner()
            Text(stringResource(R.string.staff_admin_notice_post_button))
        }

        HorizontalDivider()

        Text(
            text = stringResource(R.string.staff_admin_notices_recent, notices.size),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )

        noticesFeed.error?.let { FeedErrorCard(it) }

        if (noticesFeed.error == null && notices.isEmpty()) {
            Text(
                text = stringResource(R.string.notices_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        notices.forEach { notice ->
            NoticeAdminCard(
                notice = notice,
                isDeleting = busyKey == "del:${notice.noticeId}",
                enabled = busyKey == null,
                onDelete = {
                    onRequestConfirm(
                        PendingConfirmation(
                            title = context.getString(R.string.staff_admin_notice_delete_title),
                            body = context.getString(R.string.staff_admin_notice_delete_body),
                            confirmLabel = context.getString(R.string.delete_report_confirm),
                            onConfirm = {
                                scope.launch {
                                    busyKey = "del:${notice.noticeId}"
                                    val res = repository.deleteNotice(notice.noticeId)
                                    busyKey = null
                                    onFeedback(
                                        res.fold(
                                            onSuccess = { context.getString(R.string.staff_admin_notice_deleted) },
                                            onFailure = {
                                                LocalizedReportError.resolve(context, it.message, R.string.staff_admin_notice_delete_failed)
                                            },
                                        ),
                                    )
                                }
                            },
                        ),
                    )
                },
            )
        }
    }
}

@Composable
private fun NoticeAdminCard(
    notice: OfficialNotice,
    isDeleting: Boolean,
    enabled: Boolean,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(notice.textEn, style = MaterialTheme.typography.bodyLarge)
            if (notice.textMs.isNotBlank()) {
                Text(
                    stringResource(R.string.staff_admin_notice_bm_prefix, notice.textMs),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            notice.createdAtMillis?.let { millis ->
                val dateText = DateFormat.getMediumDateFormat(context).format(Date(millis)) +
                    " · " + DateFormat.getTimeFormat(context).format(Date(millis))
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = onDelete,
                    enabled = enabled,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    if (isDeleting) CompactSpinner()
                    Text(stringResource(R.string.delete_report_confirm))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ZoneOverrideAdminSection(
    repository: StaffAdminRepository,
    scope: CoroutineScope,
    zoneLabels: Map<String, String>,
    isMalay: Boolean,
    onFeedback: (String) -> Unit,
) {
    val context = LocalContext.current
    val overridesFlow = remember(repository) { repository.observeZoneOverrides() }
    val overridesFeed by overridesFlow.collectAsState(initial = AdminFeed(emptyMap()))
    val overrides = overridesFeed.data
    var selectedZone by remember { mutableStateOf("Z1") }
    var selectedColour by remember { mutableStateOf("red") }
    var durationHours by remember { mutableIntStateOf(6) }
    var busyKey by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.staff_admin_zones_heading),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.staff_admin_zones_description),
            style = MaterialTheme.typography.bodyMedium,
        )

        overridesFeed.error?.let { FeedErrorCard(it) }

        val nowMillis = System.currentTimeMillis()
        val activeOverrides = (1..10).map { "Z$it" }.mapNotNull { zoneId ->
            val info = overrides[zoneId] ?: return@mapNotNull null
            val isActive = info.staffOverride.isNotBlank() &&
                (info.staffOverrideUntilMillis == null || info.staffOverrideUntilMillis > nowMillis)
            if (!isActive) return@mapNotNull null
            val status = zoneStatusOf(info.staffOverride) ?: return@mapNotNull null
            Triple(zoneId, status, info.staffOverrideUntilMillis)
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.staff_admin_active_overrides_heading, activeOverrides.size),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() },
                )
                if (activeOverrides.isEmpty()) {
                    Text(
                        text = stringResource(R.string.staff_admin_active_overrides_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    activeOverrides.forEach { (zoneId, status, untilMillis) ->
                        val entryTitle = zoneLabels[zoneId]?.let {
                            "$zoneId — ${LocalizedZoneText.zoneLabel(zoneId, it, isMalay)}"
                        } ?: zoneId
                        val untilStr = untilMillis?.let {
                            DateFormat.getTimeFormat(context).format(Date(it))
                        }
                        val untilText = if (untilStr != null) {
                            stringResource(R.string.staff_admin_override_until, untilStr)
                        } else {
                            stringResource(R.string.staff_admin_override_active)
                        }
                        val isSelected = selectedZone == zoneId
                        val rowBg = if (isSelected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLowest
                        }
                        val rowFg = if (isSelected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(rowBg)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = stringResource(R.string.staff_admin_select_zone, zoneId),
                                    onClick = { selectedZone = zoneId },
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .semantics(mergeDescendants = true) {},
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = entryTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = rowFg,
                                )
                                Text(
                                    text = untilText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            ZoneBadge(status)
                        }
                    }
                }
            }
        }

        val zoneTitle = zoneLabels[selectedZone]?.let {
            "$selectedZone — ${LocalizedZoneText.zoneLabel(selectedZone, it, isMalay)}"
        } ?: selectedZone
        val activeOverride = overrides[selectedZone]
        val activeStatus = activeOverride
            ?.takeIf { it.staffOverride.isNotBlank() && (it.staffOverrideUntilMillis == null || it.staffOverrideUntilMillis > nowMillis) }
            ?.let { zoneStatusOf(it.staffOverride) }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(zoneTitle, style = MaterialTheme.typography.titleSmall)
                if (activeStatus != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ZoneBadge(activeStatus)
                        val untilStr = activeOverride.staffOverrideUntilMillis?.let {
                            DateFormat.getTimeFormat(context).format(Date(it))
                        }
                        Text(
                            text = if (untilStr != null) {
                                stringResource(R.string.staff_admin_override_active_until, untilStr)
                            } else {
                                stringResource(R.string.staff_admin_override_active)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.staff_admin_override_none),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.staff_admin_zones_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            (1..10).map { "Z$it" }.forEach { zone ->
                FilterChip(
                    selected = selectedZone == zone,
                    onClick = { selectedZone = zone },
                    label = { Text(zone) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }

        Text(
            text = stringResource(R.string.staff_admin_status_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val statusChoices = listOf(
                Triple("red", ZoneStatus.FLOODED, stringResource(R.string.zone_flooded)),
                Triple("yellow", ZoneStatus.CAUTION, stringResource(R.string.zone_caution)),
                Triple("green", ZoneStatus.CLEAR, stringResource(R.string.zone_clear)),
            )
            statusChoices.forEach { (value, status, label) ->
                FilterChip(
                    selected = selectedColour == value,
                    onClick = { selectedColour = value },
                    leadingIcon = { ZoneSymbol(status, size = 14.dp) },
                    label = { Text(label) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }

        Text(
            text = stringResource(R.string.staff_admin_duration_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(2, 6, 12).forEach { hrs ->
                FilterChip(
                    selected = durationHours == hrs,
                    onClick = { durationHours = hrs },
                    label = { Text(stringResource(R.string.staff_admin_duration_hours, hrs)) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }

        val selectedStatusLabel = when (selectedColour) {
            "red" -> stringResource(R.string.zone_flooded)
            "yellow" -> stringResource(R.string.zone_caution)
            else -> stringResource(R.string.zone_clear)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    scope.launch {
                        busyKey = "set"
                        val res = repository.setZoneOverride(selectedZone, selectedColour, durationHours)
                        busyKey = null
                        onFeedback(
                            res.fold(
                                onSuccess = {
                                    context.getString(
                                        R.string.staff_admin_override_set_success,
                                        selectedZone,
                                        selectedStatusLabel,
                                        durationHours,
                                    )
                                },
                                onFailure = {
                                    LocalizedReportError.resolve(context, it.message, R.string.staff_admin_override_set_failed)
                                },
                            ),
                        )
                    }
                },
                enabled = busyKey == null,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
            ) {
                if (busyKey == "set") CompactSpinner()
                Text(stringResource(R.string.staff_admin_override_set_button))
            }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        busyKey = "clear"
                        val res = repository.setZoneOverride(selectedZone, "", 0)
                        busyKey = null
                        onFeedback(
                            res.fold(
                                onSuccess = {
                                    context.getString(R.string.staff_admin_override_clear_success, selectedZone)
                                },
                                onFailure = {
                                    LocalizedReportError.resolve(context, it.message, R.string.staff_admin_override_clear_failed)
                                },
                            ),
                        )
                    }
                },
                enabled = busyKey == null,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
            ) {
                if (busyKey == "clear") CompactSpinner()
                Text(stringResource(R.string.staff_admin_override_clear_button))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportsModerationSection(
    repository: StaffAdminRepository,
    scope: CoroutineScope,
    onFeedback: (String) -> Unit,
    onRequestConfirm: (PendingConfirmation) -> Unit,
) {
    val reportsFlow = remember(repository) { repository.observeReports() }
    val reportsFeed by reportsFlow.collectAsState(initial = AdminFeed(emptyList()))
    val reports = reportsFeed.data
    var onlyFlagged by remember { mutableStateOf(false) }

    val filtered = if (onlyFlagged) reports.filter { it.flagCount > 0 } else reports

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.staff_admin_reports_heading),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
        }

        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = !onlyFlagged,
                    onClick = { onlyFlagged = false },
                    label = { Text(stringResource(R.string.staff_admin_filter_all, reports.size)) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
                FilterChip(
                    selected = onlyFlagged,
                    onClick = { onlyFlagged = true },
                    label = {
                        val flaggedCount = reports.count { it.flagCount > 0 }
                        Text(stringResource(R.string.staff_admin_filter_flagged, flaggedCount))
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }

        reportsFeed.error?.let { errorMsg ->
            item { FeedErrorCard(errorMsg) }
        }

        if (reportsFeed.error == null && filtered.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.staff_admin_reports_empty),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        items(filtered, key = { it.reportId }) { report ->
            ReportModerationCard(
                report = report,
                repository = repository,
                scope = scope,
                onFeedback = onFeedback,
                onRequestConfirm = onRequestConfirm,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportModerationCard(
    report: AdminReportSummary,
    repository: StaffAdminRepository,
    scope: CoroutineScope,
    onFeedback: (String) -> Unit,
    onRequestConfirm: (PendingConfirmation) -> Unit,
) {
    val context = LocalContext.current
    var photos by remember(report.reportId) { mutableStateOf<List<AdminReportPhoto>?>(null) }
    var busyAction by remember(report.reportId) { mutableStateOf<String?>(null) }
    var lightboxPhoto by remember(report.reportId) { mutableStateOf<Pair<String, Bitmap>?>(null) }

    lightboxPhoto?.let { (photoId, bitmap) ->
        PhotoLightboxDialog(
            photoId = photoId,
            zoneId = report.zoneId,
            bitmap = bitmap,
            onDismiss = { lightboxPhoto = null },
        )
    }

    val statusText = when (report.status) {
        "confirmed" -> stringResource(R.string.staff_admin_status_confirmed)
        "fixed" -> stringResource(R.string.staff_admin_status_fixed)
        else -> stringResource(R.string.staff_admin_status_unconfirmed)
    }

    val categoryText = when (report.category.trim().lowercase()) {
        "flood" -> stringResource(R.string.category_flood)
        "fallen_tree", "fallen tree" -> stringResource(R.string.category_fallen_tree)
        "blocked_drain", "blocked drain" -> stringResource(R.string.category_blocked_drain)
        else -> report.category
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "${report.zoneId} · $categoryText · $statusText",
                style = MaterialTheme.typography.titleSmall,
            )
            if (report.note.isNotBlank()) {
                Text(report.note, style = MaterialTheme.typography.bodyMedium)
            }
            val hiddenSuffix = if (report.flagCount >= 3) {
                " ${stringResource(R.string.staff_admin_flags_hidden_suffix)}"
            } else {
                ""
            }
            val displayedPhotoCount = photos?.size ?: report.photoCount
            Text(
                text = stringResource(
                    R.string.staff_admin_report_stats,
                    report.confirmCount,
                    displayedPhotoCount,
                    report.flagCount,
                    hiddenSuffix,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = if (report.flagCount >= 3) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (report.status == "unconfirmed") {
                    Button(
                        onClick = {
                            scope.launch {
                                busyAction = "confirm"
                                val res = repository.confirmReport(report.reportId)
                                busyAction = null
                                onFeedback(
                                    res.fold(
                                        onSuccess = {
                                            context.getString(R.string.staff_admin_confirm_success, report.reportId)
                                        },
                                        onFailure = {
                                            LocalizedReportError.resolve(context, it.message, R.string.staff_admin_confirm_failed)
                                        },
                                    ),
                                )
                            }
                        },
                        enabled = busyAction == null,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        if (busyAction == "confirm") CompactSpinner()
                        Text(stringResource(R.string.staff_admin_confirm_button))
                    }
                }
                if (report.status != "fixed") {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                busyAction = "fix"
                                val res = repository.markReportFixed(report.reportId)
                                busyAction = null
                                onFeedback(
                                    res.fold(
                                        onSuccess = {
                                            context.getString(R.string.staff_admin_mark_fixed_success, report.reportId)
                                        },
                                        onFailure = {
                                            LocalizedReportError.resolve(context, it.message, R.string.staff_admin_mark_fixed_failed)
                                        },
                                    ),
                                )
                            }
                        },
                        enabled = busyAction == null,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        if (busyAction == "fix") CompactSpinner()
                        Text(stringResource(R.string.staff_admin_mark_fixed_button))
                    }
                }
                if (report.flagCount > 0) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                busyAction = "flags"
                                val res = repository.clearFlags(report.reportId)
                                busyAction = null
                                onFeedback(
                                    res.fold(
                                        onSuccess = {
                                            context.getString(R.string.staff_admin_clear_flags_success, report.reportId)
                                        },
                                        onFailure = {
                                            LocalizedReportError.resolve(context, it.message, R.string.staff_admin_clear_flags_failed)
                                        },
                                    ),
                                )
                            }
                        },
                        enabled = busyAction == null,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        if (busyAction == "flags") CompactSpinner()
                        Text(stringResource(R.string.staff_admin_clear_flags_button))
                    }
                }
                TextButton(
                    onClick = {
                        scope.launch {
                            busyAction = "photos"
                            val res = repository.loadReportPhotos(report.reportId)
                            busyAction = null
                            res.onSuccess { photos = it }
                                .onFailure {
                                    onFeedback(
                                        LocalizedReportError.resolve(context, it.message, R.string.staff_admin_load_photos_failed),
                                    )
                                }
                        }
                    },
                    enabled = busyAction == null,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    if (busyAction == "photos") CompactSpinner()
                    Text(stringResource(R.string.staff_admin_view_photos_button))
                }
                TextButton(
                    onClick = {
                        onRequestConfirm(
                            PendingConfirmation(
                                title = context.getString(R.string.staff_admin_delete_report_title),
                                body = context.getString(R.string.staff_admin_delete_report_body, report.reportId),
                                confirmLabel = context.getString(R.string.staff_admin_delete_report_button),
                                onConfirm = {
                                    scope.launch {
                                        busyAction = "delete"
                                        val res = repository.deleteReport(report.reportId)
                                        busyAction = null
                                        onFeedback(
                                            res.fold(
                                                onSuccess = {
                                                    context.getString(R.string.staff_admin_delete_report_success, report.reportId)
                                                },
                                                onFailure = {
                                                    LocalizedReportError.resolve(context, it.message, R.string.staff_admin_delete_report_failed)
                                                },
                                            ),
                                        )
                                    }
                                },
                            ),
                        )
                    },
                    enabled = busyAction == null,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    if (busyAction == "delete") CompactSpinner()
                    Text(stringResource(R.string.staff_admin_delete_report_button))
                }
            }

            photos?.let { list ->
                if (list.isEmpty()) {
                    Text(
                        text = stringResource(R.string.staff_admin_no_photos),
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    list.forEach { photo ->
                        Spacer(Modifier.height(4.dp))
                        ModerationPhotoPreview(
                            photo = photo,
                            zoneId = report.zoneId,
                            onOpenLightbox = { bitmap -> lightboxPhoto = photo.photoId to bitmap },
                        )
                        OutlinedButton(
                            onClick = {
                                onRequestConfirm(
                                    PendingConfirmation(
                                        title = context.getString(R.string.staff_admin_delete_photo_title),
                                        body = context.getString(
                                            R.string.staff_admin_delete_photo_body,
                                            photo.photoId,
                                            report.reportId,
                                        ),
                                        confirmLabel = context.getString(R.string.staff_admin_delete_photo_confirm),
                                        onConfirm = {
                                            scope.launch {
                                                busyAction = "photo:${photo.photoId}"
                                                val res = repository.deletePhoto(report.reportId, photo.photoId)
                                                busyAction = null
                                                res.onSuccess {
                                                    photos = photos?.filterNot { it.photoId == photo.photoId }
                                                    onFeedback(
                                                        context.getString(
                                                            R.string.staff_admin_delete_photo_success,
                                                            photo.photoId,
                                                        ),
                                                    )
                                                }.onFailure {
                                                    onFeedback(
                                                        LocalizedReportError.resolve(context, it.message, R.string.staff_admin_delete_photo_failed),
                                                    )
                                                }
                                            }
                                        },
                                    ),
                                )
                            },
                            enabled = busyAction == null,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            if (busyAction == "photo:${photo.photoId}") CompactSpinner()
                            Text(stringResource(R.string.staff_admin_delete_photo_button, photo.photoId))
                        }
                    }
                }
            }
        }
    }
}

private sealed interface DecodedPhotoState {
    data object Loading : DecodedPhotoState
    data class Ready(val bitmap: Bitmap) : DecodedPhotoState
    data object Failed : DecodedPhotoState
}

@Composable
private fun ModerationPhotoPreview(
    photo: AdminReportPhoto,
    zoneId: String,
    onOpenLightbox: (Bitmap) -> Unit,
) {
    val decodedState by produceState<DecodedPhotoState>(
        initialValue = DecodedPhotoState.Loading,
        key1 = photo.imageBase64,
    ) {
        value = DecodedPhotoState.Loading
        val bitmap = withContext(Dispatchers.Default) {
            runCatching {
                val bytes = Base64.decode(photo.imageBase64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
        }
        value = if (bitmap != null) DecodedPhotoState.Ready(bitmap) else DecodedPhotoState.Failed
    }

    val description = stringResource(R.string.staff_admin_photo_desc, photo.photoId, zoneId)
    val openLabel = stringResource(R.string.staff_admin_photo_open_fullscreen)

    when (val state = decodedState) {
        DecodedPhotoState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                )
            }
        }
        is DecodedPhotoState.Ready -> {
            Image(
                bitmap = state.bitmap.asImageBitmap(),
                contentDescription = description,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = openLabel,
                        onClick = { onOpenLightbox(state.bitmap) },
                    ),
            )
        }
        DecodedPhotoState.Failed -> Unit
    }
}

@Composable
private fun PhotoLightboxDialog(
    photoId: String,
    zoneId: String,
    bitmap: Bitmap,
    onDismiss: () -> Unit,
) {
    // Pre-resolve strings before Dialog creates its own window (preserves live EN/BM).
    val titleText = stringResource(R.string.staff_admin_photo_lightbox_title, photoId, zoneId)
    val closeLabel = stringResource(R.string.close)
    val imageDescription = stringResource(R.string.staff_admin_photo_desc, photoId, zoneId)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black.copy(alpha = 0.94f),
            contentColor = Color.White,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { heading() },
                    )
                    TextButton(
                        onClick = onDismiss,
                        colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(closeLabel)
                    }
                }
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = imageDescription,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }
        }
    }
}

@Composable
private fun CleanupAdminSection(
    repository: StaffAdminRepository,
    scope: CoroutineScope,
    onFeedback: (String) -> Unit,
    onRequestConfirm: (PendingConfirmation) -> Unit,
) {
    val context = LocalContext.current
    var cleaning by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.staff_admin_cleanup_heading),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.staff_admin_cleanup_description),
            style = MaterialTheme.typography.bodyMedium,
        )
        Button(
            onClick = {
                onRequestConfirm(
                    PendingConfirmation(
                        title = context.getString(R.string.staff_admin_cleanup_dialog_title),
                        body = context.getString(R.string.staff_admin_cleanup_dialog_body),
                        confirmLabel = context.getString(R.string.staff_admin_cleanup_button),
                        onConfirm = {
                            scope.launch {
                                cleaning = true
                                val result = repository.runCleanupNow()
                                cleaning = false
                                onFeedback(
                                    result.fold(
                                        onSuccess = { summary ->
                                            context.getString(
                                                R.string.staff_admin_cleanup_success,
                                                summary.photosDeleted,
                                                summary.reportsCleaned,
                                            )
                                        },
                                        onFailure = {
                                            LocalizedReportError.resolve(context, it.message, R.string.staff_admin_cleanup_failed)
                                        },
                                    ),
                                )
                            }
                        },
                    ),
                )
            },
            enabled = !cleaning,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            if (cleaning) CompactSpinner()
            Text(stringResource(R.string.staff_admin_cleanup_button))
        }
    }
}
