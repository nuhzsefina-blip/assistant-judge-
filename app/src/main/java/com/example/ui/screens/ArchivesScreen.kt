package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.drive.GoogleAccountProfile
import com.example.data.local.ArchivedCaseEntity
import com.example.data.local.QualityReward
import com.example.data.model.ImportedArchiveCandidate
import com.example.data.model.JudgmentType
import com.example.ui.components.ArchivedCaseDetailDialog
import com.example.ui.components.BulkImportTaggingDialog
import com.example.ui.components.DeleteArchiveConfirmDialog
import com.example.ui.components.PastePastJudgmentDialog
import com.example.ui.theme.JudicialEmeraldPrimary
import com.example.ui.theme.JudicialGoldSecondary
import com.example.ui.theme.JudicialPlumAccent
import com.example.ui.theme.JudicialSlateTertiary
import com.example.ui.theme.JudicialTealAccent
import com.example.ui.theme.judicialOutlinedTextFieldColors
import com.example.util.BiometricAvailability
import com.example.util.BiometricLockHelper
import com.example.util.JudicialDocumentLayoutHelper

private val GoogleBlue = Color(0xFF4285F4)
private val GoogleGreen = Color(0xFF34A853)

@Composable
fun ArchivesScreen(
    archivedCases: List<ArchivedCaseEntity>,
    searchFilter: String,
    archiveTypeFilter: String,
    archiveSourceTab: Int = 0,
    onArchiveSourceTabChange: (Int) -> Unit = {},
    styleLearningCount: Int,
    isImportingFiles: Boolean,
    pendingImportCandidates: List<ImportedArchiveCandidate>,
    googleProfile: GoogleAccountProfile,
    isSyncing: Boolean,
    onSearchFilterChange: (String) -> Unit,
    onTypeFilterChange: (String) -> Unit,
    onImportMultipleFiles: (List<Uri>) -> Unit,
    onUpdateImportCandidateType: (id: String, newType: JudgmentType) -> Unit,
    onUpdateImportCandidateCaseNumber: (id: String, caseNumber: String) -> Unit,
    onRemoveImportCandidate: (id: String) -> Unit,
    onConfirmImportCandidates: () -> Unit,
    onDismissImportCandidates: () -> Unit,
    onDeleteCase: (Long) -> Unit,
    onManualSaveCase: (caseNumber: String, title: String, text: String, category: String) -> Unit,
    onDiscussInChat: (ArchivedCaseEntity) -> Unit,
    onOpenDriveSyncDialog: () -> Unit,
    onSyncAllToDrive: () -> Unit,
    onSyncCaseToDrive: (ArchivedCaseEntity) -> Unit,
    onShareToDrive: (ArchivedCaseEntity) -> Unit,
    onUpdateQualityReward: (caseId: Long, reward: QualityReward) -> Unit = { _, _ -> },
    onExportCasePdf: (caseEntity: ArchivedCaseEntity, andShare: Boolean) -> Unit = { _, _ -> },
    isBiometricLockEnabled: Boolean = true,
    isUnlocked: Boolean = true,
    biometricErrorMessage: String? = null,
    onRequestBiometricUnlock: () -> Unit = {},
    onToggleBiometricLock: (Boolean) -> Unit = {},
    onLockArchivesNow: () -> Unit = {},
    onFallbackUnlockWhenNoHardware: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDarkTheme = isSystemInDarkTheme()
    val emeraldTint = if (isDarkTheme) Color(0xFF34D399) else JudicialEmeraldPrimary
    val goldTint = if (isDarkTheme) Color(0xFFFBBF24) else JudicialGoldSecondary
    val blueTint = if (isDarkTheme) Color(0xFF60A5FA) else JudicialSlateTertiary
    val tealTint = if (isDarkTheme) Color(0xFF2DD4BF) else JudicialTealAccent
    val plumTint = if (isDarkTheme) Color(0xFFA78BFA) else JudicialPlumAccent
    val googleBlueTint = if (isDarkTheme) Color(0xFF60A5FA) else GoogleBlue
    val googleGreenTint = if (isDarkTheme) Color(0xFF4ADE80) else GoogleGreen

    var selectedViewingCase by remember { mutableStateOf<ArchivedCaseEntity?>(null) }
    var caseToDelete by remember { mutableStateOf<ArchivedCaseEntity?>(null) }
    var showPasteDialog by remember { mutableStateOf(false) }

    var localArchiveTab by remember(archiveSourceTab) { mutableStateOf(archiveSourceTab.coerceIn(0, 1)) }
    val selectArchiveTab: (Int) -> Unit = { tab ->
        val clamped = tab.coerceIn(0, 1)
        localArchiveTab = clamped
        onArchiveSourceTabChange(clamped)
    }
    val newWorkedCases = remember(archivedCases) { archivedCases.filter { !it.isStyleReference } }
    val trainingSamples = remember(archivedCases) { archivedCases.filter { it.isStyleReference } }
    val displayedCases = if (localArchiveTab == 1) trainingSamples else newWorkedCases

    val bulkFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            onImportMultipleFiles(uris)
        }
    }

    if (isBiometricLockEnabled && !isUnlocked) {
        ArchivesBiometricLockGate(
            errorMessage = biometricErrorMessage,
            onRequestUnlock = onRequestBiometricUnlock,
            onFallbackUnlock = onFallbackUnlockWhenNoHardware,
            modifier = modifier
        )
        return
    }

    // Unified single LazyColumn so the ENTIRE screen (Biometric control, Bulk Upload, Style Learning, Filters, Case list) scrolls freely!
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .testTag("archives_lazy_list"),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 0. Biometric Lock Control Card
        item(key = "biometric_lock_control") {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    if (isBiometricLockEnabled) emeraldTint.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isBiometricLockEnabled) emeraldTint.copy(alpha = 0.16f)
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Fingerprint,
                                    contentDescription = "የArchives ባዮሜትሪክ መቆለፊያ",
                                    tint = if (isBiometricLockEnabled) emeraldTint else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "የArchives ባዮሜትሪክ መቆለፊያ",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isBiometricLockEnabled) {
                                        "ነቅቷል • ከመተግበሪያው ሲወጡ በራስ-ሰር ይቆለፋል"
                                    } else {
                                        "ጠፍቷል • ያለ ጣት አሻራ ይከፈታል"
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = if (isBiometricLockEnabled) emeraldTint else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Switch(
                            checked = isBiometricLockEnabled,
                            onCheckedChange = onToggleBiometricLock,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = JudicialEmeraldPrimary
                            ),
                            modifier = Modifier.testTag("archives_biometric_switch")
                        )
                    }

                    if (isBiometricLockEnabled) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onLockArchivesNow,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = JudicialEmeraldPrimary.copy(alpha = if (isDarkTheme) 0.20f else 0.08f),
                                contentColor = emeraldTint
                            ),
                            border = BorderStroke(1.2.dp, emeraldTint.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("lock_archives_now_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = emeraldTint,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "አሁኑኑ ቆልፍ",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = emeraldTint
                            )
                        }
                    }
                }
            }
        }

        // 1. Bulk Upload of Historical Cases (የቀድሞ ውሳኔዎችና ብይኖች መጫኛ)
        item(key = "bulk_upload_card") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, emeraldTint.copy(alpha = 0.35f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(emeraldTint.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.UploadFile,
                                contentDescription = null,
                                tint = emeraldTint,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "የቀድሞ ውሳኔዎችና ብይኖች መጫኛ",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = ".txt, .docx (Word), እና .pdf ፋይሎችን አንድ ላይ በመጫን የዳኛ ኑህን ስልት ያስተምሩ",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (isImportingFiles) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp)
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.5.dp,
                                color = emeraldTint,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "የተመረጡ ፋይሎችን በማንበብና ጽሑፍ በማውጣት ላይ...",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = emeraldTint
                            )
                        }
                    } else {
                        Button(
                            onClick = {
                                bulkFilePicker.launch(
                                    arrayOf(
                                        "text/plain",
                                        "application/pdf",
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                        "*/*"
                                    )
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = JudicialEmeraldPrimary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("upload_past_decisions_btn")
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "የቀድሞ ውሳኔዎችን/ብይኖችን ጫን (Multiple)",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedButton(
                            onClick = { showPasteDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = JudicialGoldSecondary.copy(alpha = if (isDarkTheme) 0.20f else 0.09f),
                                contentColor = goldTint
                            ),
                            border = BorderStroke(1.2.dp, goldTint.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("paste_past_judgment_btn")
                        ) {
                            Icon(Icons.Default.ContentPaste, contentDescription = null, tint = goldTint, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "በጽሁፍ ለጥፍ (Paste Past Judgment)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = goldTint
                            )
                        }
                    }
                }
            }
        }

        // 2. Dynamic Style Learning Live Status Card
        item(key = "style_learning_status") {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = JudicialGoldSecondary.copy(alpha = if (isDarkTheme) 0.20f else 0.13f),
                border = BorderStroke(1.2.dp, goldTint.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("style_learning_indicator")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(goldTint.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Psychology,
                            contentDescription = null,
                            tint = goldTint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "አፑ ከ $styleLearningCount የተጫኑ እና ከፍተኛ ደረጃ የተሰጣቸው መዝገቦች የአጻጻፍ ስልት እየተማረ ነው",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 17.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // 3. Google Drive & Gmail Sync Banner
        item(key = "drive_sync_banner") {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, googleBlueTint.copy(alpha = 0.35f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenDriveSyncDialog() }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(googleBlueTint.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudSync,
                                contentDescription = "Google Drive",
                                tint = googleBlueTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = googleProfile.email,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 12.sp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = (if (googleProfile.isOAuthAuthorized) googleGreenTint else googleBlueTint).copy(alpha = 0.18f)
                                ) {
                                    Text(
                                        text = if (googleProfile.isOAuthAuthorized) "Drive Connected" else "Drive Share",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (googleProfile.isOAuthAuthorized) googleGreenTint else googleBlueTint,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (isSyncing) "ወደ Google Drive በማመሳከር ላይ..." else "Google Drive / Docs ማጋሪያን ለማስተዳደር ይንኩ",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                color = if (isSyncing) googleBlueTint else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (isSyncing) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = googleBlueTint,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        OutlinedButton(
                            onClick = onSyncAllToDrive,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = googleBlueTint.copy(alpha = if (isDarkTheme) 0.18f else 0.08f),
                                contentColor = googleBlueTint
                            ),
                            border = BorderStroke(1.dp, googleBlueTint.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(14.dp), tint = googleBlueTint)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("አመሳክር", fontSize = 11.sp, color = googleBlueTint, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 3.5 Strict Folder Separation Tabs (አዲስ የተዘጋጁ መዝገቦች vs ለመማሪያ የተጫኑ ናሙናዎች)
        item(key = "archive_source_folder_tabs") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.2.dp, emeraldTint.copy(alpha = 0.42f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                ) {
                    Text(
                        text = "የማህደር ክፍፍል (ያልተቀላቀሉ ማህደሮች)",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "ለመማሪያ የተጫኑ ናሙናዎች እና ከአፑ ጋር አዲስ የተዘጋጁ መዝገቦች ለየብቻ ይቀመጣሉ።",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val isNewSelected = localArchiveTab == 0
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isNewSelected) JudicialEmeraldPrimary else JudicialEmeraldPrimary.copy(alpha = if (isDarkTheme) 0.18f else 0.09f),
                            border = if (isNewSelected) null else BorderStroke(1.dp, emeraldTint.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .clickable { selectArchiveTab(0) }
                                .testTag("archive_tab_new_cases")
                        ) {
                            Column(
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Gavel,
                                        contentDescription = null,
                                        tint = if (isNewSelected) Color.White else emeraldTint,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "አዲስ የተዘጋጁ",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isNewSelected) Color.White else emeraldTint,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${newWorkedCases.size} መዝገቦች",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isNewSelected) Color.White.copy(alpha = 0.92f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        val isTrainingSelected = localArchiveTab == 1
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isTrainingSelected) JudicialGoldSecondary else JudicialGoldSecondary.copy(alpha = if (isDarkTheme) 0.18f else 0.10f),
                            border = if (isTrainingSelected) null else BorderStroke(1.dp, goldTint.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .clickable { selectArchiveTab(1) }
                                .testTag("archive_tab_training_samples")
                        ) {
                            Column(
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = if (isTrainingSelected) Color.White else goldTint,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "የመማሪያ ናሙናዎች",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isTrainingSelected) Color.White else goldTint,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${trainingSamples.size} ናሙናዎች",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isTrainingSelected) Color.White.copy(alpha = 0.92f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Archives Search & Case Type Filter Header
        item(key = "archives_search_and_filter") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    if (localArchiveTab == 1) goldTint.copy(alpha = 0.4f) else emeraldTint.copy(alpha = 0.35f)
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background((if (localArchiveTab == 1) goldTint else emeraldTint).copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (localArchiveTab == 1) Icons.Default.AutoAwesome else Icons.Default.Archive,
                                contentDescription = null,
                                tint = if (localArchiveTab == 1) goldTint else emeraldTint,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (localArchiveTab == 1) {
                                    "ለመማሪያ የተጫኑ ናሙናዎች (Training Sources)"
                                } else {
                                    "አዲስ የተዘጋጁ መዝገቦች (New Worked Cases)"
                                },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = emeraldTint,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "በዚህ ክፍል ${displayedCases.size} መዝገቦች • Offline-First ተቀምጧል",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                    color = emeraldTint
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = searchFilter,
                        onValueChange = onSearchFilterChange,
                        placeholder = { Text("በመዝገብ ቁጥር ወይም በፍሬ ነገር ፈልግ...", fontSize = 12.5.sp) },
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.5.sp
                        ),
                        colors = judicialOutlinedTextFieldColors(),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = emeraldTint,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            if (searchFilter.isNotBlank()) {
                                IconButton(onClick = { onSearchFilterChange("") }) {
                                    Icon(imageVector = Icons.Default.Close, contentDescription = "አጽዳ", modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("archive_search_field"),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Vibrant Colorful Case Type Filter Row (categories inside active folder)
                    val filters = listOf(
                        Triple("ALL", "ሁሉም", JudicialTealAccent to tealTint),
                        Triple(JudgmentType.APPEAL.labelAmharic, JudgmentType.APPEAL.labelAmharic, JudicialSlateTertiary to blueTint),
                        Triple(JudgmentType.DIRECT_SUIT.labelAmharic, JudgmentType.DIRECT_SUIT.labelAmharic, JudicialEmeraldPrimary to emeraldTint),
                        Triple(JudgmentType.RULING.labelAmharic, JudgmentType.RULING.labelAmharic, JudicialPlumAccent to plumTint)
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        filters.forEach { (code, label, colorsPair) ->
                            val (solidColor, borderTint) = colorsPair
                            val selected = archiveTypeFilter == code
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) solidColor else solidColor.copy(alpha = if (isDarkTheme) 0.24f else 0.13f),
                                border = if (selected) null else BorderStroke(1.2.dp, borderTint.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .height(42.dp)
                                    .clickable { onTypeFilterChange(code) }
                                    .testTag("archive_filter_$code")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 13.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) Color.White else borderTint)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = label,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Case Cards or Empty State (Strictly Separated per Active Folder Tab)
        if (displayedCases.isEmpty()) {
            item(key = "empty_archives_state") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp, horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(52.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = when {
                                searchFilter.isNotBlank() -> "በዚህ ፍለጋ የተገኘ መዝገብ የለም"
                                localArchiveTab == 1 -> "እስካሁን ለመማሪያ የተጫነ ናሙና የለም"
                                else -> "እስካሁን ከአፑ ጋር የተዘጋጀ አዲስ መዝገብ የለም"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (localArchiveTab == 1) {
                                "የቀድሞ ውሳኔዎችንና ብይኖችን (.docx / .pdf / .txt) ከላይ ሲጭኑ ለመማሪያ ብቻ ተለይተው እዚህ ይቀመጣሉ።"
                            } else {
                                "ከአፑ ጋር በ 'መዝገብ እና ውይይት' የሰሩዋቸው አዲስ ውሳኔዎችና ማጠቃለያዎች ከናሙናዎቹ ሳይቀላቀሉ እዚህ ለብቻቸው ይቀመጣሉ።"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(displayedCases, key = { it.id }) { caseEntity ->
                ArchivedCaseCard(
                    caseEntity = caseEntity,
                    onView = { selectedViewingCase = caseEntity },
                    onDelete = { caseToDelete = caseEntity },
                    onDiscuss = { onDiscussInChat(caseEntity) },
                    onSyncToDrive = { onSyncCaseToDrive(caseEntity) },
                    onShareToDrive = { onShareToDrive(caseEntity) },
                    onExportPdf = { onExportCasePdf(caseEntity, false) },
                    onCopy = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val cleanText = JudicialDocumentLayoutHelper.toPlainText(caseEntity.judgmentText)
                        val clip = ClipData.newPlainText("የፍርድ ቤት ውሳኔ", cleanText)
                        clipboard.setPrimaryClip(clip)
                        Toast.makeText(context, "የመዝገብ ቁጥር ${caseEntity.caseNumber} ውሳኔ ተቀድቷል", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }

    // Dialogs
    if (pendingImportCandidates.isNotEmpty()) {
        BulkImportTaggingDialog(
            candidates = pendingImportCandidates,
            onUpdateType = onUpdateImportCandidateType,
            onUpdateCaseNumber = onUpdateImportCandidateCaseNumber,
            onRemoveCandidate = onRemoveImportCandidate,
            onConfirmAll = onConfirmImportCandidates,
            onDismiss = onDismissImportCandidates
        )
    }

    if (showPasteDialog) {
        PastePastJudgmentDialog(
            onSave = { cNo, title, text, cat ->
                onManualSaveCase(cNo, title, text, cat)
            },
            onDismiss = { showPasteDialog = false }
        )
    }

    selectedViewingCase?.let { c ->
        ArchivedCaseDetailDialog(
            caseEntity = c,
            onDismiss = { selectedViewingCase = null },
            onUpdateQualityReward = { id, reward ->
                onUpdateQualityReward(id, reward)
                selectedViewingCase = c.copy(qualityReward = reward.code)
            },
            onExportCasePdf = onExportCasePdf,
            onDiscussInChat = onDiscussInChat,
            onSyncCaseToDrive = onSyncCaseToDrive
        )
    }

    caseToDelete?.let { toDelete ->
        DeleteArchiveConfirmDialog(
            caseEntity = toDelete,
            onConfirm = {
                onDeleteCase(toDelete.id)
                caseToDelete = null
            },
            onDismiss = { caseToDelete = null }
        )
    }
}

@Composable
fun ArchivedCaseCard(
    caseEntity: ArchivedCaseEntity,
    onView: () -> Unit,
    onDelete: () -> Unit,
    onDiscuss: () -> Unit,
    onSyncToDrive: () -> Unit,
    onShareToDrive: () -> Unit,
    onExportPdf: () -> Unit,
    onCopy: () -> Unit
) {
    val isDarkTheme = isSystemInDarkTheme()
    val emeraldTint = if (isDarkTheme) Color(0xFF34D399) else JudicialEmeraldPrimary
    val goldTint = if (isDarkTheme) Color(0xFFFBBF24) else JudicialGoldSecondary
    val blueTint = if (isDarkTheme) Color(0xFF60A5FA) else JudicialSlateTertiary
    val plumTint = if (isDarkTheme) Color(0xFFA78BFA) else JudicialPlumAccent
    val googleBlueTint = if (isDarkTheme) Color(0xFF60A5FA) else GoogleBlue
    val googleGreenTint = if (isDarkTheme) Color(0xFF4ADE80) else GoogleGreen

    val (catBgSolid, catFgTint) = when (caseEntity.category) {
        JudgmentType.APPEAL.labelAmharic -> JudicialSlateTertiary to blueTint
        JudgmentType.DIRECT_SUIT.labelAmharic -> JudicialEmeraldPrimary to emeraldTint
        JudgmentType.RULING.labelAmharic -> JudicialPlumAccent to plumTint
        else -> JudicialGoldSecondary to goldTint
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, catFgTint.copy(alpha = 0.28f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onView() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Gavel,
                        contentDescription = null,
                        tint = emeraldTint,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "መ/ቁ፡ ${caseEntity.caseNumber}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = catBgSolid.copy(alpha = if (isDarkTheme) 0.25f else 0.14f),
                        border = BorderStroke(0.8.dp, catFgTint.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = caseEntity.category,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = catFgTint,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (caseEntity.isSyncedWithDrive) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = googleGreenTint.copy(alpha = 0.18f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Default.CloudDone, contentDescription = null, tint = googleGreenTint, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("Synced", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = googleGreenTint)
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = googleBlueTint.copy(alpha = if (isDarkTheme) 0.20f else 0.12f),
                            border = BorderStroke(0.8.dp, googleBlueTint.copy(alpha = 0.45f)),
                            modifier = Modifier.clickable { onSyncToDrive() }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Default.CloudUpload, contentDescription = null, tint = googleBlueTint, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("Drive ጫን", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = googleBlueTint)
                            }
                        }
                    }
                }
            }

            // Style Reference & Quality Badges Row
            if (caseEntity.isStyleReference || caseEntity.qualityReward != QualityReward.UNRATED.code) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (caseEntity.isStyleReference) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = JudicialGoldSecondary.copy(alpha = if (isDarkTheme) 0.24f else 0.15f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = goldTint, modifier = Modifier.size(11.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "የአጻጻፍ ስልት ናሙና (Style Reference)",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = goldTint
                                )
                            }
                        }
                    }

                    if (caseEntity.qualityReward != QualityReward.UNRATED.code) {
                        val (badgeText, badgeBg, badgeFg) = when (caseEntity.qualityReward) {
                            QualityReward.EXCELLENT.code -> Triple(
                                "⭐ እጅግ በጣም ጥሩ",
                                if (isDarkTheme) Color(0xFF78350F) else Color(0xFFFEF3C7),
                                if (isDarkTheme) Color(0xFFFDE68A) else Color(0xFFB45309)
                            )
                            QualityReward.GOOD.code -> Triple(
                                "👍 ጥሩ",
                                JudicialEmeraldPrimary.copy(alpha = if (isDarkTheme) 0.26f else 0.15f),
                                emeraldTint
                            )
                            QualityReward.BAD.code -> Triple(
                                "👎 ዝቅተኛ",
                                if (isDarkTheme) Color(0xFF7F1D1D) else Color(0xFFFEE2E2),
                                if (isDarkTheme) Color(0xFFFCA5A5) else Color(0xFFB91C1C)
                            )
                            else -> Triple("", Color.Transparent, Color.Transparent)
                        }
                        if (badgeText.isNotBlank()) {
                            Surface(shape = RoundedCornerShape(6.dp), color = badgeBg) {
                                Text(
                                    text = badgeText,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeFg,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = JudicialDocumentLayoutHelper.toPlainText(caseEntity.judgmentText),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onView,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JudicialEmeraldPrimary,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Text("ክፈት", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = onDiscuss,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JudicialGoldSecondary,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("በውይይት", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onExportPdf, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Default.PictureAsPdf,
                            contentDescription = "PDF ክፈት",
                            tint = emeraldTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onShareToDrive, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Drive አጋራ",
                            tint = googleBlueTint,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(onClick = onCopy, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = "ቅዳ",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "ሰርዝ",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArchivesBiometricLockGate(
    errorMessage: String?,
    onRequestUnlock: () -> Unit,
    onFallbackUnlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDarkTheme = isSystemInDarkTheme()
    val emeraldTint = if (isDarkTheme) Color(0xFF34D399) else JudicialEmeraldPrimary
    val goldTint = if (isDarkTheme) Color(0xFFFBBF24) else JudicialGoldSecondary
    val availability = remember { BiometricLockHelper.checkAvailability(context) }

    LaunchedEffect(Unit) {
        if (availability == BiometricAvailability.AVAILABLE) {
            onRequestUnlock()
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp)
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.2.dp, emeraldTint.copy(alpha = 0.45f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 28.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(emeraldTint.copy(alpha = 0.16f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Fingerprint,
                        contentDescription = "የArchives መቆለፊያ",
                        tint = emeraldTint,
                        modifier = Modifier.size(40.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "የArchives መዝገብ ማህደር ተቆልፏል",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "የተቀመጡ የፍርድ ቤት መዝገቦችንና የዳኛ ኑህ የአጻጻፍ ስልት ናሙናዎችን ለመጠበቅ ማንነትዎን በጣት አሻራ፣ በፊት (Face ID) ወይም በስልኩ መቆለፊያ ያረጋግጡ።",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.5.sp,
                        lineHeight = 19.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = onRequestUnlock,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = JudicialEmeraldPrimary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("biometric_unlock_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Fingerprint,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "በጣት አሻራ / Face ID ክፈት",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (availability != BiometricAvailability.AVAILABLE) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                Intent(Settings.ACTION_BIOMETRIC_ENROLL)
                            } else {
                                Intent(Settings.ACTION_SECURITY_SETTINGS)
                            }
                            try {
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                try {
                                    context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                                } catch (_: Exception) {
                                    Toast.makeText(context, "የስልክ መቆለፊያ ቅንብር መክፈት አልተቻለም", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = blueTintColor(isDarkTheme).copy(alpha = if (isDarkTheme) 0.18f else 0.08f),
                            contentColor = blueTintColor(isDarkTheme)
                        ),
                        border = BorderStroke(1.dp, blueTintColor(isDarkTheme).copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("biometric_open_settings_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "የስልክ መቆለፊያ አዋቅር (Settings)",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = onFallbackUnlock,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = JudicialGoldSecondary.copy(alpha = if (isDarkTheme) 0.20f else 0.09f),
                            contentColor = goldTint
                        ),
                        border = BorderStroke(1.2.dp, goldTint.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("biometric_fallback_unlock_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.LockOpen,
                            contentDescription = null,
                            tint = goldTint,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "ያለ ባዮሜትሪክ ክፈት (Fallback)",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = goldTint
                        )
                    }
                }
            }
        }
    }
}

private fun blueTintColor(isDarkTheme: Boolean): Color =
    if (isDarkTheme) Color(0xFF60A5FA) else JudicialSlateTertiary

