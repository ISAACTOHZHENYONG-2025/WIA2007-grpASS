package my.edu.um.rainready.ui

import android.graphics.BitmapFactory
import android.text.format.DateFormat
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import my.edu.um.rainready.R
import my.edu.um.rainready.data.AdminFeed
import my.edu.um.rainready.data.AdminReportPhoto
import my.edu.um.rainready.data.AdminReportSummary
import my.edu.um.rainready.data.CampusData
import my.edu.um.rainready.data.OfficialNotice
import my.edu.um.rainready.data.StaffAdminRepository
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
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var checkingAccess by remember { mutableStateOf(true) }
    var isStaff by remember { mutableStateOf(false) }
    var section by remember { mutableStateOf(AdminSection.NOTICES) }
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

    pendingConfirm?.let { dialog ->
        AlertDialog(
            onDismissRequest = { pendingConfirm = null },
            title = { Text(dialog.title) },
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
                    Text(if (isMalay) "Batal" else "Cancel")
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
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.back),
                    )
                }
                Text(
                    text = if (isMalay) "Admin Kakitangan" else "Staff Admin",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() },
                )
            }

            if (checkingAccess) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                return@Scaffold
            }

            if (!isStaff) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                ) {
                    Text(
                        text = if (isMalay) {
                            "Akses ditolak. Halaman ini hanya untuk kakitangan UM yang tersenarai dalam senarai admin."
                        } else {
                            "Access denied. This screen is only available to verified UM staff on the admin list."
                        },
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
                        AdminSection.NOTICES -> if (isMalay) "Notis" else "Notices"
                        AdminSection.ZONES -> if (isMalay) "Zon" else "Zones"
                        AdminSection.REPORTS -> if (isMalay) "Laporan" else "Reports"
                        AdminSection.CLEANUP -> if (isMalay) "Bersih" else "Clean"
                    }
                    Tab(
                        selected = section == tab,
                        onClick = { section = tab },
                        text = { Text(label) },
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
                        isMalay = isMalay,
                        onFeedback = ::showFeedback,
                        onRequestConfirm = { pendingConfirm = it },
                    )
                    AdminSection.ZONES -> ZoneOverrideAdminSection(
                        repository = repository,
                        zoneLabels = zoneLabels,
                        isMalay = isMalay,
                        onFeedback = ::showFeedback,
                    )
                    AdminSection.REPORTS -> ReportsModerationSection(
                        repository = repository,
                        isMalay = isMalay,
                        onFeedback = ::showFeedback,
                        onRequestConfirm = { pendingConfirm = it },
                    )
                    AdminSection.CLEANUP -> CleanupAdminSection(
                        repository = repository,
                        isMalay = isMalay,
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
    isMalay: Boolean,
    onFeedback: (String) -> Unit,
    onRequestConfirm: (PendingConfirmation) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val noticesFlow = remember(repository) { repository.observeNotices() }
    val noticesFeed by noticesFlow.collectAsState(initial = AdminFeed(emptyList()))
    val notices = noticesFeed.data
    var textEn by remember { mutableStateOf("") }
    var textMs by remember { mutableStateOf("") }
    var busyKey by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = if (isMalay) "Siarkan notis rasmi (FR4.2)" else "Post official notice (FR4.2)",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )

        OutlinedTextField(
            value = textEn,
            onValueChange = { textEn = it },
            label = { Text(if (isMalay) "Mesej Bahasa Inggeris (wajib)" else "English message (required)") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )

        OutlinedTextField(
            value = textMs,
            onValueChange = { textMs = it },
            label = { Text(if (isMalay) "Mesej Bahasa Melayu (pilihan)" else "Malay message (optional)") },
            supportingText = {
                Text(
                    if (isMalay) {
                        "Jika dibiarkan kosong, teks Bahasa Inggeris akan dipaparkan."
                    } else {
                        "If left blank, English is shown."
                    },
                )
            },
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
                        onFeedback(if (isMalay) "Notis rasmi disiarkan." else "Official notice posted.")
                    }.onFailure {
                        onFeedback(
                            it.message ?: if (isMalay) "Gagal menyiarkan notis." else "Failed to post notice.",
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
            Text(if (isMalay) "Siarkan notis" else "Post notice")
        }

        HorizontalDivider()

        Text(
            text = if (isMalay) "Notis terkini (${notices.size})" else "Recent notices (${notices.size})",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )

        noticesFeed.error?.let { FeedErrorCard(it) }

        notices.forEach { notice ->
            NoticeAdminCard(
                notice = notice,
                isMalay = isMalay,
                isDeleting = busyKey == "del:${notice.noticeId}",
                enabled = busyKey == null,
                onDelete = {
                    onRequestConfirm(
                        PendingConfirmation(
                            title = if (isMalay) "Padam notis?" else "Delete notice?",
                            body = if (isMalay) {
                                "Notis ini akan dipadamkan daripada tab Notis semua pengguna."
                            } else {
                                "This notice will be removed from the Notices tab for all users."
                            },
                            confirmLabel = if (isMalay) "Padam" else "Delete",
                            onConfirm = {
                                scope.launch {
                                    busyKey = "del:${notice.noticeId}"
                                    val res = repository.deleteNotice(notice.noticeId)
                                    busyKey = null
                                    onFeedback(
                                        res.fold(
                                            onSuccess = { if (isMalay) "Notis dipadam." else "Notice deleted." },
                                            onFailure = {
                                                it.message ?: if (isMalay) "Gagal memadam notis." else "Failed to delete notice."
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
    isMalay: Boolean,
    isDeleting: Boolean,
    enabled: Boolean,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(notice.textEn, style = MaterialTheme.typography.bodyLarge)
            if (notice.textMs.isNotBlank()) {
                Text(
                    "BM: ${notice.textMs}",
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
                    Text(if (isMalay) "Padam" else "Delete")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ZoneOverrideAdminSection(
    repository: StaffAdminRepository,
    zoneLabels: Map<String, String>,
    isMalay: Boolean,
    onFeedback: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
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
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = if (isMalay) "Tindih status zon kakitangan (FR2.2)" else "Staff zone override (FR2.2)",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = if (isMalay) {
                "Mengatasi warna peta dan semakan laluan serta-merta (maksimum 12 jam)."
            } else {
                "Overrides the live map and route-check colour immediately (max 12 hours)."
            },
            style = MaterialTheme.typography.bodyMedium,
        )

        overridesFeed.error?.let { FeedErrorCard(it) }

        val zoneTitle = zoneLabels[selectedZone]?.let {
            "$selectedZone — ${LocalizedZoneText.zoneLabel(selectedZone, it, isMalay)}"
        } ?: selectedZone
        val activeOverride = overrides[selectedZone]
        val activeStatus = activeOverride
            ?.takeIf { it.staffOverride.isNotBlank() && (it.staffOverrideUntilMillis == null || it.staffOverrideUntilMillis > System.currentTimeMillis()) }
            ?.let { zoneStatusOf(it.staffOverride) }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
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
                                if (isMalay) "Aktif sehingga $untilStr" else "Active until $untilStr"
                            } else {
                                if (isMalay) "Tindihan aktif" else "Override active"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Text(
                        text = if (isMalay) "Tiada tindihan kakitangan aktif." else "No active staff override.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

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

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val statusChoices = listOf(
                Triple("red", ZoneStatus.FLOODED, if (isMalay) "Banjir" else "Flooded"),
                Triple("yellow", ZoneStatus.CAUTION, if (isMalay) "Berhati-hati" else "Caution"),
                Triple("green", ZoneStatus.CLEAR, if (isMalay) "Selamat" else "Clear"),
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

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(2, 6, 12).forEach { hrs ->
                FilterChip(
                    selected = durationHours == hrs,
                    onClick = { durationHours = hrs },
                    label = { Text(if (isMalay) "$hrs jam" else "${hrs}h") },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }

        val selectedLabelMs = when (selectedColour) {
            "red" -> "Banjir"
            "yellow" -> "Berhati-hati"
            else -> "Selamat"
        }
        val selectedLabelEn = when (selectedColour) {
            "red" -> "Flooded"
            "yellow" -> "Caution"
            else -> "Clear"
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
                                    if (isMalay) {
                                        "$selectedZone ditetapkan kepada $selectedLabelMs selama $durationHours jam."
                                    } else {
                                        "$selectedZone set to $selectedLabelEn for ${durationHours}h."
                                    }
                                },
                                onFailure = {
                                    it.message ?: if (isMalay) "Tindihan gagal." else "Override failed."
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
                Text(if (isMalay) "Tetapkan" else "Set override")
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
                                    if (isMalay) {
                                        "Tindihan $selectedZone dikosongkan."
                                    } else {
                                        "$selectedZone override cleared."
                                    }
                                },
                                onFailure = {
                                    it.message ?: if (isMalay) "Gagal mengosongkan." else "Clear failed."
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
                Text(if (isMalay) "Kosongkan" else "Clear override")
            }
        }
    }
}

@Composable
private fun ReportsModerationSection(
    repository: StaffAdminRepository,
    isMalay: Boolean,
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
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = if (isMalay) "Semakan laporan & foto (FR3.2, FR3.3)" else "Reports & flagged photos (FR3.2, FR3.3)",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !onlyFlagged,
                    onClick = { onlyFlagged = false },
                    label = { Text(if (isMalay) "Semua (${reports.size})" else "All (${reports.size})") },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
                FilterChip(
                    selected = onlyFlagged,
                    onClick = { onlyFlagged = true },
                    label = {
                        val flaggedCount = reports.count { it.flagCount > 0 }
                        Text(if (isMalay) "Dibenderakan ($flaggedCount)" else "Flagged ($flaggedCount)")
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
                    text = if (isMalay) "Tiada laporan untuk disemak." else "No reports to review.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        items(filtered, key = { it.reportId }) { report ->
            ReportModerationCard(
                report = report,
                repository = repository,
                isMalay = isMalay,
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
    isMalay: Boolean,
    onFeedback: (String) -> Unit,
    onRequestConfirm: (PendingConfirmation) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var photos by remember(report.reportId) { mutableStateOf<List<AdminReportPhoto>?>(null) }
    var busyAction by remember(report.reportId) { mutableStateOf<String?>(null) }

    val statusText = when (report.status) {
        "confirmed" -> if (isMalay) "Disahkan" else "confirmed"
        "fixed" -> if (isMalay) "Selesai" else "fixed"
        else -> if (isMalay) "Belum disahkan" else "unconfirmed"
    }

    val categoryText = when (report.category.trim().lowercase()) {
        "flood" -> if (isMalay) "Banjir" else "Flood"
        "fallen_tree", "fallen tree" -> if (isMalay) "Pokok tumbang" else "Fallen tree"
        "blocked_drain", "blocked drain" -> if (isMalay) "Longkang tersumbat" else "Blocked drain"
        else -> report.category
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "${report.zoneId} · $categoryText · $statusText",
                style = MaterialTheme.typography.titleSmall,
            )
            if (report.note.isNotBlank()) {
                Text(report.note, style = MaterialTheme.typography.bodyMedium)
            }
            val hiddenSuffix = if (report.flagCount >= 3) {
                if (isMalay) " (DISEMBUNYIKAN)" else " (HIDDEN)"
            } else {
                ""
            }
            val displayedPhotoCount = photos?.size ?: report.photoCount
            Text(
                text = if (isMalay) {
                    "Pengesahan: ${report.confirmCount} · Foto: $displayedPhotoCount · Bendera: ${report.flagCount}$hiddenSuffix"
                } else {
                    "Confirmations: ${report.confirmCount} · Photos: $displayedPhotoCount · Flags: ${report.flagCount}$hiddenSuffix"
                },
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
                                            if (isMalay) "Laporan ${report.reportId} disahkan." else "Confirmed ${report.reportId}."
                                        },
                                        onFailure = {
                                            it.message ?: if (isMalay) "Pengesahan gagal." else "Confirm failed."
                                        },
                                    ),
                                )
                            }
                        },
                        enabled = busyAction == null,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        if (busyAction == "confirm") CompactSpinner()
                        Text(if (isMalay) "Sahkan" else "Confirm")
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
                                            if (isMalay) "Laporan ${report.reportId} ditanda selesai." else "Marked ${report.reportId} fixed."
                                        },
                                        onFailure = {
                                            it.message ?: if (isMalay) "Gagal menanda selesai." else "Mark fixed failed."
                                        },
                                    ),
                                )
                            }
                        },
                        enabled = busyAction == null,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        if (busyAction == "fix") CompactSpinner()
                        Text(if (isMalay) "Tanda selesai" else "Mark fixed")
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
                                            if (isMalay) "Bendera ${report.reportId} dipadam." else "Cleared flags on ${report.reportId}."
                                        },
                                        onFailure = {
                                            it.message ?: if (isMalay) "Gagal memadam bendera." else "Clear flags failed."
                                        },
                                    ),
                                )
                            }
                        },
                        enabled = busyAction == null,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        if (busyAction == "flags") CompactSpinner()
                        Text(if (isMalay) "Padam bendera" else "Clear flags")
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
                                        it.message ?: if (isMalay) "Gagal memuat foto." else "Could not load photos.",
                                    )
                                }
                        }
                    },
                    enabled = busyAction == null,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    if (busyAction == "photos") CompactSpinner()
                    Text(if (isMalay) "Lihat foto" else "View photos")
                }
                TextButton(
                    onClick = {
                        onRequestConfirm(
                            PendingConfirmation(
                                title = if (isMalay) "Padam laporan?" else "Delete report?",
                                body = if (isMalay) {
                                    "Laporan ${report.reportId} beserta semua foto dan pengesahan akan dipadamkan secara kekal."
                                } else {
                                    "Report ${report.reportId} and all of its photos and confirmations will be permanently deleted."
                                },
                                confirmLabel = if (isMalay) "Padam laporan" else "Delete report",
                                onConfirm = {
                                    scope.launch {
                                        busyAction = "delete"
                                        val res = repository.deleteReport(report.reportId)
                                        busyAction = null
                                        onFeedback(
                                            res.fold(
                                                onSuccess = {
                                                    if (isMalay) "Laporan ${report.reportId} dipadam." else "Deleted report ${report.reportId}."
                                                },
                                                onFailure = {
                                                    it.message ?: if (isMalay) "Gagal memadam laporan." else "Delete failed."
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
                    Text(if (isMalay) "Padam laporan" else "Delete report")
                }
            }

            photos?.let { list ->
                if (list.isEmpty()) {
                    Text(
                        text = if (isMalay) "Tiada foto disimpan." else "No photos stored.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    list.forEach { photo ->
                        val bitmap = remember(photo.imageBase64) {
                            runCatching {
                                val bytes = Base64.decode(photo.imageBase64, Base64.DEFAULT)
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            }.getOrNull()
                        }
                        Spacer(Modifier.height(4.dp))
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = if (isMalay) {
                                    "Foto laporan ${photo.photoId} untuk ${report.zoneId}"
                                } else {
                                    "Report photo ${photo.photoId} for ${report.zoneId}"
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp),
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                onRequestConfirm(
                                    PendingConfirmation(
                                        title = if (isMalay) "Padam foto?" else "Delete photo?",
                                        body = if (isMalay) {
                                            "Foto ${photo.photoId} daripada laporan ${report.reportId} akan dipadamkan secara kekal."
                                        } else {
                                            "Photo ${photo.photoId} on report ${report.reportId} will be permanently deleted."
                                        },
                                        confirmLabel = if (isMalay) "Padam foto" else "Delete photo",
                                        onConfirm = {
                                            scope.launch {
                                                busyAction = "photo:${photo.photoId}"
                                                val res = repository.deletePhoto(report.reportId, photo.photoId)
                                                busyAction = null
                                                res.onSuccess {
                                                    photos = photos?.filterNot { it.photoId == photo.photoId }
                                                    onFeedback(
                                                        if (isMalay) "Foto ${photo.photoId} dipadam." else "Deleted photo ${photo.photoId}.",
                                                    )
                                                }.onFailure {
                                                    onFeedback(
                                                        it.message ?: if (isMalay) "Gagal memadam foto." else "Delete photo failed.",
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
                            Text(if (isMalay) "Padam foto ${photo.photoId}" else "Delete photo ${photo.photoId}")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CleanupAdminSection(
    repository: StaffAdminRepository,
    isMalay: Boolean,
    onFeedback: (String) -> Unit,
    onRequestConfirm: (PendingConfirmation) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var cleaning by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = if (isMalay) "Pembersihan foto 14 hari (FR3.3)" else "14-day photo cleanup (FR3.3)",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = if (isMalay) {
                "Memadam foto daripada laporan yang selesai lebih 14 hari lalu (atau dicipta > 14 hari lalu) dan menyimpan rekod tanpa nama dalam stats."
            } else {
                "Removes photos from reports fixed over 14 days ago (or created over 14 days ago if never fixed) and keeps an anonymous summary in stats."
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        Button(
            onClick = {
                onRequestConfirm(
                    PendingConfirmation(
                        title = if (isMalay) "Jalankan pembersihan foto?" else "Run 14-day photo cleanup?",
                        body = if (isMalay) {
                            "Semua foto laporan yang melebihi 14 hari akan dipadamkan secara kekal dan diringkaskan dalam stats."
                        } else {
                            "All photos older than 14 days will be permanently deleted and summarised in stats."
                        },
                        confirmLabel = if (isMalay) "Bersihkan sekarang" else "Clean now",
                        onConfirm = {
                            scope.launch {
                                cleaning = true
                                val result = repository.runCleanupNow()
                                cleaning = false
                                onFeedback(
                                    result.fold(
                                        onSuccess = { summary ->
                                            if (isMalay) {
                                                "Pembersihan selesai: ${summary.photosDeleted} foto dipadam daripada ${summary.reportsCleaned} laporan lama."
                                            } else {
                                                "Cleanup complete: deleted ${summary.photosDeleted} photo(s) from ${summary.reportsCleaned} old report(s)."
                                            }
                                        },
                                        onFailure = {
                                            it.message ?: if (isMalay) "Pembersihan gagal." else "Cleanup failed."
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
            Text(if (isMalay) "Bersihkan sekarang" else "Clean now")
        }
    }
}
