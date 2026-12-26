package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.ChamberInputBg
import com.example.ui.theme.ChamberMidnight
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.DefendantBlue
import com.example.ui.theme.DefendantBlueTint
import com.example.ui.theme.EmeraldTeal
import com.example.ui.theme.EmeraldTealTint
import com.example.ui.theme.JudicialGold
import com.example.ui.theme.JudicialGoldTint
import com.example.util.DocumentScannerUtil
import com.example.util.ScanFilterMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocumentScannerDialog(
    targetLabel: String,
    filePrefix: String,
    onScannedImageSaved: (String) -> Unit,
    onDismiss: () -> Unit,
    onNotify: (String) -> Unit
) {
    BackHandler { onDismiss() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var rotationDeg by remember { mutableIntStateOf(0) }
    var filterMode by remember { mutableStateOf(ScanFilterMode.CRISP_BW) }
    var isProcessing by remember { mutableStateOf(false) }
    var pendingCaptureFile by remember { mutableStateOf<File?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val captured = pendingCaptureFile
        pendingCaptureFile = null
        if (success && captured != null && captured.exists()) {
            scope.launch {
                isProcessing = true
                val loaded = DocumentScannerUtil.loadForScanner(context, Uri.fromFile(captured))
                runCatching { captured.delete() }
                if (loaded != null) {
                    sourceBitmap?.recycle()
                    sourceBitmap = loaded
                    rotationDeg = 0
                } else {
                    onNotify("ፎቶውን ማንበብ አልተቻለም።")
                }
                isProcessing = false
            }
        } else {
            captured?.let { runCatching { it.delete() } }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isProcessing = true
                val loaded = DocumentScannerUtil.loadForScanner(context, uri)
                if (loaded != null) {
                    sourceBitmap?.recycle()
                    sourceBitmap = loaded
                    rotationDeg = 0
                } else {
                    onNotify("ፎቶውን መጫን አልተቻለም።")
                }
                isProcessing = false
            }
        }
    }

    LaunchedEffect(sourceBitmap, rotationDeg, filterMode) {
        val base = sourceBitmap ?: return@LaunchedEffect
        isProcessing = true
        val transformed = withContext(Dispatchers.Default) {
            DocumentScannerUtil.applyScanTransform(base, rotationDeg, filterMode)
        }
        val old = previewBitmap
        previewBitmap = transformed
        if (old != null && old !== base && old !== transformed) {
            old.recycle()
        }
        isProcessing = false
    }

    DisposableEffect(Unit) {
        onDispose {
            val s = sourceBitmap
            val p = previewBitmap
            if (p != null && p !== s) p.recycle()
            s?.recycle()
            pendingCaptureFile?.let { runCatching { it.delete() } }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.2.dp, JudicialGold.copy(alpha = 0.65f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(16.dp)
                .testTag("document_scanner_dialog")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.DocumentScanner, contentDescription = null, tint = JudicialGold)
                        Column {
                            Text(
                                text = "የሰነድ ቃኝ (Document Scanner)",
                                style = MaterialTheme.typography.titleMedium,
                                color = JudicialGold
                            )
                            Text(
                                text = targetLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "ዝጋ", tint = CoralDanger)
                    }
                }

                // Capture / Pick controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            runCatching {
                                val (file, uri) = DocumentScannerUtil.createTempCaptureUri(context)
                                pendingCaptureFile = file
                                takePictureLauncher.launch(uri)
                            }.onFailure {
                                onNotify("ካሜራ መክፈት አልተቻለም፤ ከጋለሪ ፎቶ ይምረጡ።")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JudicialGoldTint,
                            contentColor = JudicialGold
                        ),
                        border = BorderStroke(1.dp, JudicialGold.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("scanner_camera_button")
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ካሜራ ክፈት")
                    }

                    OutlinedButton(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        border = BorderStroke(1.dp, DefendantBlue.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("scanner_gallery_button")
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = DefendantBlue, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ከጋለሪ ምረጥ", color = DefendantBlue)
                    }
                }

                // Live enhanced document preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 200.dp, max = 360.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ChamberInputBg),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = previewBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "የተቃኘ ሰነድ ቅድመ እይታ",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp)
                                .padding(8.dp)
                        )
                    } else if (!isProcessing) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DocumentScanner,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "ሰነድ ለማጥራት ካሜራ ይክፈቱ ወይም ከጋለሪ ፎቶ ይምረጡ።",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (isProcessing) {
                        CircularProgressIndicator(color = JudicialGold, modifier = Modifier.size(32.dp))
                    }
                }

                if (sourceBitmap != null) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ScanFilterMode.entries.forEach { mode ->
                            val selected = filterMode == mode
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) EmeraldTealTint else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, if (selected) EmeraldTeal else MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { filterMode = mode }
                            ) {
                                Text(
                                    text = mode.amharicLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) EmeraldTeal else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(onClick = { rotationDeg = (rotationDeg + 270) % 360 }) {
                                Icon(Icons.AutoMirrored.Filled.RotateLeft, contentDescription = "ወደ ግራ አዙር", tint = DefendantBlue)
                            }
                            IconButton(onClick = { rotationDeg = (rotationDeg + 90) % 360 }) {
                                Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "ወደ ቀኝ አዙር", tint = DefendantBlue)
                            }
                        }

                        Button(
                            onClick = {
                                val bmp = previewBitmap ?: return@Button
                                scope.launch {
                                    isProcessing = true
                                    DocumentScannerUtil.saveScannedBitmap(context, bmp, filePrefix).fold(
                                        onSuccess = { path ->
                                            onScannedImageSaved(path)
                                            onNotify("የተጠራው ሰነድ ተጨምሯል!")
                                            onDismiss()
                                        },
                                        onFailure = { err ->
                                            onNotify("ሰነዱን ማስቀመጥ አልተቻለም፡ ${err.message}")
                                        }
                                    )
                                    isProcessing = false
                                }
                            },
                            enabled = !isProcessing && previewBitmap != null,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldTeal,
                                contentColor = ChamberMidnight
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("scanner_save_button")
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("አጥርተህ አክል", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
