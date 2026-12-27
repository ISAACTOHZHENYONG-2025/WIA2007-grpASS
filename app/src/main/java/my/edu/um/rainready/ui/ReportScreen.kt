package my.edu.um.rainready.ui

import android.Manifest
import android.content.Context
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.edu.um.rainready.R
import my.edu.um.rainready.ai.AiCategoryChecker
import my.edu.um.rainready.ai.AiCheckSettings
import my.edu.um.rainready.ai.AiCheckToggle
import my.edu.um.rainready.ai.BlurredPhoto
import my.edu.um.rainready.ai.PhotoCategorySuggester
import my.edu.um.rainready.data.MlKitPhotoBlurProcessor
import my.edu.um.rainready.data.PhotoBlurProcessor
import my.edu.um.rainready.data.PreparedReportPhoto
import my.edu.um.rainready.data.ReportCategory
import my.edu.um.rainready.data.ReportRepository
import my.edu.um.rainready.faceblur.PhotoDecoder
import my.edu.um.rainready.model.LocalizedReportError

/**
 * What the user has filled in so far. A ViewModel, so turning the phone does not empty the form;
 * leaving the form still clears it. Submitting runs in its scope too: cut off halfway by a turn,
 * the report could be saved with the form still full, and be sent a second time.
 */
private class ReportDraft : ViewModel() {
    var location by mutableStateOf<ReportLocation?>(null)
    var category by mutableStateOf(ReportCategory.FLOOD)
    var note by mutableStateOf("")
    val photos = mutableStateListOf<PreparedReportPhoto>()
    var pickedCategoryManually by mutableStateOf(false)
    var blurFailed by mutableStateOf(false)
    var isSubmitting by mutableStateOf(false)
    var statusMessage by mutableStateOf<String?>(null)
    var submittedReportId by mutableStateOf<String?>(null)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportScreen(
    repository: ReportRepository = remember { ReportRepository() },
    photoBlurProcessor: PhotoBlurProcessor = MlKitPhotoBlurProcessor,
    aiCategorySuggester: PhotoCategorySuggester? = null,
    onReportSubmitted: (String) -> Unit = {},
    onBack: () -> Unit = {},
) {
    val context = LocalContext.current
    val aiSettings = remember { AiCheckSettings(context) }
    val defaultSuggester = remember(aiSettings) { AiCategoryChecker(aiSettings) }
    val resolvedSuggester = aiCategorySuggester ?: defaultSuggester
    val privacyPrefs = remember {
        context.getSharedPreferences("rainready_report_prefs", Context.MODE_PRIVATE)
    }
    var showPrivacyNotice by remember {
        mutableStateOf(!privacyPrefs.getBoolean("seen_first_report_privacy_notice", false))
    }
    val scope = rememberCoroutineScope()
    val activity = LocalActivity.current

    val draft = viewModel { ReportDraft() }
    var location by draft::location
    var isLocating by remember { mutableStateOf(false) }
    var locationMessage by remember { mutableStateOf<String?>(null) }
    var selectedCategory by draft::category
    var note by draft::note

    val preparedPhotos = draft.photos
    var isProcessingPhoto by remember { mutableStateOf(false) }
    var isSubmitting by draft::isSubmitting
    var blurFailed by draft::blurFailed
    var statusMessage by draft::statusMessage

    var isCheckingAi by remember { mutableStateOf(false) }
    var aiSuggestedCategory by remember { mutableStateOf<ReportCategory?>(null) }
    var aiUnavailable by remember { mutableStateOf(false) }
    var userPickedCategoryManually by draft::pickedCategoryManually
    var aiCheckJob by remember { mutableStateOf<Job?>(null) }

    fun resetAiState() {
        aiCheckJob?.cancel()
        aiCheckJob = null
        isCheckingAi = false
        aiSuggestedCategory = null
        aiUnavailable = false
    }

    fun runAiCategoryCheck(firstPhoto: PreparedReportPhoto) {
        if (!aiSettings.enabled) return
        aiCheckJob?.cancel()
        isCheckingAi = true
        aiSuggestedCategory = null
        aiUnavailable = false
        aiCheckJob = scope.launch {
            try {
                val suggestion = resolvedSuggester.suggest(
                    BlurredPhoto.fromPreparedPhoto(firstPhoto)
                )
                if (!isActive) return@launch
                if (suggestion != null) {
                    val mapped = suggestion.toReportCategory()
                    aiSuggestedCategory = mapped
                    if (!userPickedCategoryManually) {
                        selectedCategory = mapped
                    }
                } else {
                    aiUnavailable = true
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (isActive) {
                    isCheckingAi = false
                }
            }
        }
    }

    fun captureLocation() {
        if (isLocating || isSubmitting) return

        isLocating = true
        location = null
        locationMessage = null
        scope.launch {
            try {
                location = currentReportLocation(context, repository)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                locationMessage = LocalizedReportError.resolve(
                    context,
                    e.message,
                    R.string.report_location_failed,
                )
            } finally {
                isLocating = false
            }
        }
    }

    val locationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            captureLocation()
        } else {
            locationMessage = context.getString(R.string.report_location_permission_required)
        }
    }

    fun addPhotos(uris: List<Uri>, releasePermission: () -> Unit = {}) {
        if (uris.isEmpty() || isProcessingPhoto || isSubmitting || preparedPhotos.size >= 3) {
            releasePermission()
            return
        }

        isProcessingPhoto = true
        blurFailed = false
        statusMessage = null
        val hadPhotosBefore = preparedPhotos.isNotEmpty()
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                val remaining = 3 - preparedPhotos.size
                for (uri in uris.take(remaining)) {
                    // Upright and at most 1600 px, so faces are found and a big photo fits in memory.
                    val rawBitmap = withContext(Dispatchers.IO) {
                        PhotoDecoder.decode(context, uri)
                    }

                    val blurredBitmap = photoBlurProcessor.blurFaces(rawBitmap).getOrThrow()
                    val (base64, width, height) = withContext(Dispatchers.Default) {
                        repository.encodeCompressedJpegBase64(blurredBitmap).getOrThrow()
                    }
                    preparedPhotos.add(
                        PreparedReportPhoto(
                            id = "p${preparedPhotos.size + 1}",
                            blurredBitmap = blurredBitmap,
                            imageBase64 = base64,
                            widthPx = width,
                            heightPx = height,
                        ),
                    )
                }
                if (uris.size > remaining) {
                    statusMessage = context.getString(R.string.report_max_photos)
                }
                if (!hadPhotosBefore && preparedPhotos.isNotEmpty() && aiSettings.enabled) {
                    runAiCategoryCheck(preparedPhotos.first())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                blurFailed = true
                statusMessage = context.getString(R.string.report_photo_failed)
            } catch (e: OutOfMemoryError) {
                // Not an Exception: without this the app would crash instead of blocking the upload.
                blurFailed = true
                statusMessage = context.getString(R.string.report_photo_failed)
            } finally {
                releasePermission()
                isProcessingPhoto = false
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        uri?.let { addPhotos(listOf(it)) }
    }

    fun receivePhotoDrop(event: DragAndDropEvent): Boolean {
        if (isProcessingPhoto || isSubmitting || preparedPhotos.size >= 3) return false

        val host = activity ?: return false
        val androidEvent = event.toAndroidDragEvent()
        val clip = androidEvent.clipData ?: return false
        val uris = (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
        if (uris.isEmpty()) return false

        val permission = host.requestDragAndDropPermissions(androidEvent)
        addPhotos(uris) { permission?.release() }
        return true
    }

    val receiveDrop by rememberUpdatedState(::receivePhotoDrop)
    val photoDropTarget = remember {
        object : DragAndDropTarget {
            override fun onDrop(event: DragAndDropEvent): Boolean = receiveDrop(event)
        }
    }

    BackHandler(enabled = isSubmitting) {}

    LaunchedEffect(draft.submittedReportId) {
        draft.submittedReportId?.let(onReportSubmitted)
    }

    if (showPrivacyNotice) {
        // Resolve strings before AlertDialog opens its own window so live EN/BM switching holds (FR1.1).
        val privacyTitle = stringResource(R.string.report_privacy_notice_title)
        val privacyBody = stringResource(R.string.report_privacy_notice_body)
        val privacyConfirm = stringResource(R.string.report_privacy_notice_confirm)
        AlertDialog(
            onDismissRequest = {},
            title = {
                Text(
                    text = privacyTitle,
                    modifier = Modifier.semantics { heading() },
                )
            },
            text = { Text(privacyBody) },
            confirmButton = {
                TextButton(
                    onClick = {
                        privacyPrefs.edit().putBoolean("seen_first_report_privacy_notice", true).apply()
                        showPrivacyNotice = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(privacyConfirm)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, enabled = !isSubmitting) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.back),
                )
            }
            Text(
                text = stringResource(R.string.report_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
        }

        Text(stringResource(R.string.report_step_location), style = MaterialTheme.typography.labelLarge)
        OutlinedButton(
            onClick = {
                val precisePermission = Manifest.permission.ACCESS_FINE_LOCATION
                if (ContextCompat.checkSelfPermission(context, precisePermission) ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    captureLocation()
                } else {
                    locationPermission.launch(
                        arrayOf(precisePermission, Manifest.permission.ACCESS_COARSE_LOCATION),
                    )
                }
            },
            enabled = !isLocating && !isSubmitting,
        ) {
            Text(
                when {
                    isLocating -> stringResource(R.string.report_getting_location)
                    location != null -> stringResource(R.string.report_refresh_location)
                    else -> stringResource(R.string.report_use_location)
                },
            )
        }
        if (location != null) {
            Text(stringResource(R.string.report_location_captured), style = MaterialTheme.typography.bodySmall)
        }
        locationMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Text(stringResource(R.string.report_step_category), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReportCategory.entries.forEach { category ->
                val categoryLabel = when (category) {
                    ReportCategory.FLOOD -> stringResource(R.string.category_flood)
                    ReportCategory.FALLEN_TREE -> stringResource(R.string.category_fallen_tree)
                    ReportCategory.BLOCKED_DRAIN -> stringResource(R.string.category_blocked_drain)
                }
                FilterChip(
                    selected = selectedCategory == category,
                    onClick = {
                        userPickedCategoryManually = true
                        selectedCategory = category
                    },
                    enabled = !isSubmitting,
                    label = { Text(categoryLabel) },
                )
            }
        }

        when {
            isCheckingAi -> Text(
                text = stringResource(R.string.report_ai_checking),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            aiSuggestedCategory != null -> {
                val suggestedLabel = when (aiSuggestedCategory) {
                    ReportCategory.FLOOD -> stringResource(R.string.category_flood)
                    ReportCategory.FALLEN_TREE -> stringResource(R.string.category_fallen_tree)
                    ReportCategory.BLOCKED_DRAIN -> stringResource(R.string.category_blocked_drain)
                    null -> ""
                }
                Text(
                    text = stringResource(R.string.report_ai_suggested, suggestedLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            aiUnavailable -> Text(
                text = stringResource(R.string.report_ai_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        AiCheckToggle(
            settings = aiSettings,
            onEnabledChanged = { enabled ->
                if (!enabled) {
                    resetAiState()
                } else if (preparedPhotos.isNotEmpty() && !isCheckingAi && aiSuggestedCategory == null) {
                    runAiCategoryCheck(preparedPhotos.first())
                }
            },
        )

        OutlinedTextField(
            value = note,
            onValueChange = { if (it.length <= 300) note = it },
            enabled = !isSubmitting,
            label = { Text(stringResource(R.string.report_note_label)) },
            supportingText = { Text("${note.length} / 300") },
            modifier = Modifier.fillMaxWidth(),
        )

        Text(
            stringResource(R.string.report_step_photos),
            style = MaterialTheme.typography.labelLarge,
        )
        OutlinedButton(
            onClick = { imagePicker.launch("image/*") },
            enabled = !isProcessingPhoto && !isSubmitting && preparedPhotos.size < 3,
            modifier = Modifier
                .fillMaxWidth()
                .dragAndDropTarget(
                    shouldStartDragAndDrop = { event ->
                        !isProcessingPhoto && !isSubmitting && preparedPhotos.size < 3 &&
                                event.toAndroidDragEvent().clipDescription?.hasMimeType("image/*") == true
                    },
                    target = photoDropTarget,
                ),
        ) {
            Text(
                if (isProcessingPhoto) {
                    stringResource(R.string.report_blurring)
                } else {
                    stringResource(R.string.report_add_photos, preparedPhotos.size)
                },
            )
        }

        if (preparedPhotos.isNotEmpty() || blurFailed) {
            OutlinedButton(
                onClick = {
                    preparedPhotos.clear()
                    blurFailed = false
                    statusMessage = null
                    resetAiState()
                    userPickedCategoryManually = false
                },
                enabled = !isProcessingPhoto && !isSubmitting,
            ) {
                Text(stringResource(R.string.report_clear_photos))
            }
        }

        if (preparedPhotos.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                preparedPhotos.forEach { photo ->
                    Image(
                        bitmap = photo.blurredBitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.report_blurred_preview, photo.id),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(96.dp),
                    )
                }
            }
        }

        statusMessage?.let { message ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                ),
            ) {
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Button(
            onClick = {
                val captured = location ?: return@Button
                isSubmitting = true
                statusMessage = null
                draft.viewModelScope.launch {
                    try {
                        val reportId = repository.submitReport(
                            zoneId = captured.zoneId,
                            category = selectedCategory,
                            note = note,
                            lat = captured.latitude,
                            lng = captured.longitude,
                            photos = preparedPhotos.toList(),
                        ).getOrThrow()

                        preparedPhotos.clear()
                        resetAiState()
                        userPickedCategoryManually = false
                        note = ""
                        location = null
                        draft.submittedReportId = reportId
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        statusMessage = LocalizedReportError.resolve(
                            context,
                            e.message,
                            R.string.report_submit_failed,
                        )
                    } finally {
                        isSubmitting = false
                    }
                }
            },
            enabled = location != null && !isLocating && !isSubmitting &&
                    !isProcessingPhoto && !blurFailed && preparedPhotos.isNotEmpty(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (isSubmitting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Text(stringResource(R.string.report_submit_button))
            }
        }
    }
}