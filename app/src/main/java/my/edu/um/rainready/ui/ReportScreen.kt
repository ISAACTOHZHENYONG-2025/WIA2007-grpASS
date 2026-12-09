package my.edu.um.rainready.ui

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import my.edu.um.rainready.data.FailClosedBlurProcessor
import my.edu.um.rainready.data.LocationHelper
import my.edu.um.rainready.data.PhotoBlurProcessor
import my.edu.um.rainready.data.PreparedReportPhoto
import my.edu.um.rainready.data.ReportCategory
import my.edu.um.rainready.data.ReportRepository

/**
 * FR3.1 Report Screen (zy) with FR5.2 Face-Blur Hook (Chen Xi - PR #7).
 * - Shows a First-Report Privacy Notice before the user's first report.
 * - Captures 1–3 live camera photos (no gallery picker per Plan 6.4).
 * - Runs face blur BEFORE preview/upload, shows blurred preview, and blocks upload if blur fails.
 * - Compresses & strips EXIF metadata (<= 800 px, <= 100 KB JPEG Base64).
 * - Obtains device location ONCE, checks UM campus bounds, and rounds to ~20 m.
 * - Stores photos separately in reports/{id}/photos/{p1..p3}.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportScreen(
    repository: ReportRepository = remember { ReportRepository() },
    photoBlurProcessor: PhotoBlurProcessor = FailClosedBlurProcessor,
    onReportSubmitted: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember {
        context.getSharedPreferences("rainready_report_prefs", Context.MODE_PRIVATE)
    }

    var showPrivacyNotice by remember {
        mutableStateOf(!prefs.getBoolean("seen_first_report_privacy_notice", false))
    }

    var selectedZone by remember { mutableStateOf("Z6") }
    var selectedCategory by remember { mutableStateOf(ReportCategory.FLOOD) }
    var note by remember { mutableStateOf("") }

    var roundedLat by remember { mutableStateOf<Double?>(null) }
    var roundedLng by remember { mutableStateOf<Double?>(null) }
    var isFetchingLocation by remember { mutableStateOf(false) }

    val preparedPhotos = remember { mutableStateListOf<PreparedReportPhoto>() }
    var isProcessingPhoto by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var blurFailed by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    suspend fun fetchLocationOnce() {
        isFetchingLocation = true
        statusMessage = null
        val locRes = LocationHelper.getLocationOnce(context)
        isFetchingLocation = false
        locRes.onSuccess { loc ->
            if (!repository.isInsideUm(loc.lat, loc.lng)) {
                roundedLat = null
                roundedLng = null
                statusMessage = "Outside UM campus (${loc.lat}, ${loc.lng}). Only reports inside UM (+100 m) are allowed."
            } else {
                roundedLat = loc.lat
                roundedLng = loc.lng
            }
        }.onFailure { err ->
            statusMessage = err.message ?: "Could not obtain GPS location."
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            scope.launch { fetchLocationOnce() }
        } else {
            statusMessage = "Location permission is required to verify you are inside UM campus."
        }
    }

    // Obtain location once when the screen opens (if permission already granted)
    LaunchedEffect(Unit) {
        if (LocationHelper.hasLocationPermission(context)) {
            fetchLocationOnce()
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    // Live camera capture only (no gallery uploads per Plan 6.4)
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { rawBitmap: Bitmap? ->
        if (rawBitmap == null || preparedPhotos.size >= 3) return@rememberLauncherForActivityResult
        scope.launch {
            isProcessingPhoto = true
            blurFailed = false
            statusMessage = null
            try {
                // FR5.2: Run face blur BEFORE showing preview or allowing upload
                val blurResult = photoBlurProcessor.blurFaces(rawBitmap)
                blurResult.onSuccess { blurredBitmap ->
                    val encodedResult = repository.encodeCompressedJpegBase64(blurredBitmap)
                    encodedResult.onSuccess { (base64, w, h) ->
                        preparedPhotos.add(
                            PreparedReportPhoto(
                                id = "p${preparedPhotos.size + 1}",
                                blurredBitmap = blurredBitmap,
                                imageBase64 = base64,
                                widthPx = w,
                                heightPx = h
                            )
                        )
                    }.onFailure { compErr ->
                        blurFailed = true
                        statusMessage = compErr.message ?: "Photo compression failed."
                    }
                }.onFailure { err ->
                    blurFailed = true
                    statusMessage = "Upload blocked: ${err.message ?: "face blur failed"}."
                }
            } catch (e: Exception) {
                blurFailed = true
                statusMessage = "Could not process camera photo: ${e.message}"
            } finally {
                isProcessingPhoto = false
            }
        }
    }

    // First-report privacy notice (PLAN Section 6.4)
    if (showPrivacyNotice) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Before Your First Report") },
            text = {
                Text(
                    "To protect your privacy and others on campus:\n" +
                        "• Faces in photos are blurred on your phone before upload (no unblurred photos leave your device).\n" +
                        "• Photo metadata (EXIF) is stripped and your GPS location is rounded to ~20 m.\n" +
                        "• Your UM identity is hidden from other students and photos are auto-deleted after 14 days."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    prefs.edit().putBoolean("seen_first_report_privacy_notice", true).apply()
                    showPrivacyNotice = false
                }) {
                    Text("Got it, continue")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(text = "Report a Campus Hazard", style = MaterialTheme.typography.headlineSmall)

        // Location status card (obtained once, checked inside UM, rounded to ~20 m)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Campus Location (~20 m rounded)", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = when {
                            isFetchingLocation -> "Obtaining GPS location..."
                            roundedLat != null && roundedLng != null -> "Verified inside UM: $roundedLat, $roundedLng"
                            else -> "Location not verified inside UM"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                OutlinedButton(
                    onClick = {
                        if (LocationHelper.hasLocationPermission(context)) {
                            scope.launch { fetchLocationOnce() }
                        } else {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    },
                    enabled = !isFetchingLocation
                ) {
                    Text("Refresh")
                }
            }
        }

        Text(text = "1. Zone (Z1–Z10)", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (1..10).forEach { idx ->
                val zone = "Z$idx"
                FilterChip(
                    selected = selectedZone == zone,
                    onClick = { selectedZone = zone },
                    label = { Text(zone) }
                )
            }
        }

        Text(text = "2. Hazard Category", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReportCategory.entries.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat.label) }
                )
            }
        }

        OutlinedTextField(
            value = note,
            onValueChange = { if (it.length <= 300) note = it },
            label = { Text("Short note (optional, max 300 chars)") },
            modifier = Modifier.fillMaxWidth()
        )

        Text(text = "3. Live Camera Photos (1–3, faces blurred before upload)", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { cameraLauncher.launch(null) },
                enabled = !isProcessingPhoto && preparedPhotos.size < 3
            ) {
                Text(if (isProcessingPhoto) "Blurring..." else "Take Live Photo (${preparedPhotos.size}/3)")
            }
            if (preparedPhotos.isNotEmpty()) {
                OutlinedButton(onClick = {
                    preparedPhotos.clear()
                    blurFailed = false
                }) {
                    Text("Clear Photos")
                }
            }
        }

        // Blurred preview row shown BEFORE upload
        if (preparedPhotos.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                preparedPhotos.forEach { photo ->
                    Image(
                        bitmap = photo.blurredBitmap.asImageBitmap(),
                        contentDescription = "Blurred preview ${photo.id}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(96.dp)
                    )
                }
            }
        }

        statusMessage?.let { msg ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Text(
                    text = msg,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Button(
            onClick = {
                val lat = roundedLat
                val lng = roundedLng
                if (lat == null || lng == null || !repository.isInsideUm(lat, lng)) {
                    statusMessage = "Location must be verified inside UM campus before submitting."
                    return@Button
                }
                scope.launch {
                    isSubmitting = true
                    statusMessage = null
                    val result = repository.submitReport(
                        zoneId = selectedZone,
                        category = selectedCategory,
                        note = note,
                        lat = lat,
                        lng = lng,
                        photos = preparedPhotos.toList()
                    )
                    isSubmitting = false
                    result.onSuccess { reportId ->
                        preparedPhotos.clear()
                        note = ""
                        onReportSubmitted(reportId)
                    }.onFailure { err ->
                        statusMessage = err.message ?: "Failed to submit report."
                    }
                }
            },
            enabled = !isSubmitting &&
                !isProcessingPhoto &&
                !blurFailed &&
                preparedPhotos.isNotEmpty() &&
                roundedLat != null &&
                roundedLng != null,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isSubmitting) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp))
            } else {
                Text("Submit Report")
            }
        }
    }
}
