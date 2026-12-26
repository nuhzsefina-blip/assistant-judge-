package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.AiModelOption
import com.example.data.JudicialSettings
import com.example.ui.theme.ChamberInputBg
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.DefendantBlue
import com.example.ui.theme.EmeraldTeal
import com.example.ui.theme.EmeraldTealTint
import com.example.ui.theme.JudicialGold
import com.example.ui.theme.JudicialGoldTint
import com.example.viewmodel.NavTab

@Composable
fun JudicialHeroHeader(
    archiveCount: Int,
    firestoreSyncedCount: Int?,
    firestoreError: String?,
    settings: JudicialSettings,
    isOnline: Boolean,
    notificationsEnabled: Boolean,
    isSyncingDrive: Boolean,
    isApiKeyPanelExpanded: Boolean,
    onToggleApiKeyPanel: () -> Unit,
    onOpenDriveSyncDialog: () -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenSecuritySetup: () -> Unit,
    onLockNow: () -> Unit,
    onToggleTheme: () -> Unit,
    onSelectModel: (AiModelOption) -> Unit,
    onOpenLegalSearchModal: () -> Unit,
    onOpenVoiceCommandModal: () -> Unit,
    pendingRemindersCount: Int = 0,
    onOpenRemindersDialog: () -> Unit = {},
    offlinePendingCount: Int = 0,
    onFlushOfflineSync: () -> Unit = {}
) {
    var modelMenuExpanded by remember { mutableStateOf(false) }
    val selectedModel = AiModelOption.fromModelId(settings.preferredModelId)
    val maskedKeyLabel = if (settings.useCustomApiKey && settings.customApiKey.length >= 8) {
        val k = settings.customApiKey
        "Key: ${k.take(4)}••••${k.takeLast(4)}"
    } else {
        "Firebase AI Logic (ዝግጁ)"
    }

    val isSignedInGoogle = settings.googleEmail.isNotBlank()
    val syncPillLabel = when {
        isSyncingDrive -> "Drive በመመሳሰል ላይ..."
        !isOnline -> "ከመስመር ውጭ (Offline)"
        isSignedInGoogle && settings.lastDriveSyncTime > 0L -> "Drive ተመሳስሏል"
        isSignedInGoogle -> "Google: ${settings.googleEmail.substringBefore("@")}"
        else -> "Google Drive ግባ"
    }
    val firestorePillLabel = when {
        firestoreError != null -> "Firestore ስህተት"
        firestoreSyncedCount != null -> "Firestore: $firestoreSyncedCount መዝገብ"
        else -> "Firestore በመጫን ላይ..."
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Hero Banner Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(106.dp)
            ) {
                val headerContext = LocalContext.current
                val crestRequest = remember(headerContext) {
                    ImageRequest.Builder(headerContext)
                        .data(R.drawable.img_court_crest_1796593385210)
                        .size(960, 420)
                        .crossfade(false)
                        .build()
                }
                val iconRequest = remember(headerContext) {
                    ImageRequest.Builder(headerContext)
                        .data(R.drawable.judicial_icon_foreground_1796593383779)
                        .size(192, 192)
                        .crossfade(false)
                        .build()
                }

                AsyncImage(
                    model = crestRequest,
                    contentDescription = "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት አርማ",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0.35f)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
                                )
                            )
                        )
                )

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = iconRequest,
                        contentDescription = "የዳኝነት አርማ",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, JudicialGold, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "የኑህ ረዳት ዳኛና ወዳጅ",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isSignedInGoogle) {
                                "የሐረሪ ከ/ፍ/ቤት • ${settings.googleEmail}"
                            } else {
                                "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት • $archiveCount ናሙናዎች"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onOpenDriveSyncDialog,
                        modifier = Modifier
                            .size(42.dp)
                            .testTag("header_google_account_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = "Google Account እና Drive Sync",
                            tint = if (isSignedInGoogle) EmeraldTeal else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = onToggleTheme,
                        modifier = Modifier
                            .size(42.dp)
                            .testTag("toggle_theme_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Brightness6,
                            contentDescription = "ገጽታ ቀይር",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = if (settings.lockEnabled) onLockNow else onOpenSecuritySetup,
                        modifier = Modifier
                            .size(42.dp)
                            .testTag("header_lock_button")
                    ) {
                        Icon(
                            imageVector = if (settings.lockEnabled || settings.archiveLockEnabled) {
                                Icons.Default.Lock
                            } else {
                                Icons.Default.LockOpen
                            },
                            contentDescription = "የመቆለፊያ ቅንብር",
                            tint = JudicialGold
                        )
                    }
                }
            }
        }

        // Scrollable Status & Controls Pill Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Firebase Firestore Cloud Sync chip
            StatusPillChip(
                text = firestorePillLabel,
                icon = Icons.Default.CloudDone,
                accentColor = if (firestoreError != null) CoralDanger else EmeraldTeal,
                modifier = Modifier.testTag("firestore_sync_chip"),
                onClick = onOpenDriveSyncDialog
            )

            // Google Account & Drive Sync chip
            StatusPillChip(
                text = syncPillLabel,
                icon = when {
                    isSyncingDrive -> Icons.Default.CloudSync
                    !isOnline -> Icons.Default.CloudOff
                    else -> Icons.Default.CloudDone
                },
                accentColor = when {
                    !isOnline -> JudicialGold
                    isSignedInGoogle -> EmeraldTeal
                    else -> DefendantBlue
                },
                modifier = Modifier.testTag("google_drive_sync_chip"),
                onClick = onOpenDriveSyncDialog
            )

            // Legal, Cassation & Training Records Search Modal chip
            StatusPillChip(
                text = "ሰበር/ሕግ ፍለጋ",
                icon = Icons.Default.Balance,
                accentColor = JudicialGold,
                modifier = Modifier.testTag("header_legal_search_chip"),
                onClick = onOpenLegalSearchModal
            )

            // Voice Command & Dictation Modal chip
            StatusPillChip(
                text = "በድምጽ እዘዝ",
                icon = Icons.Default.Mic,
                accentColor = EmeraldTeal,
                modifier = Modifier.testTag("header_voice_command_chip"),
                onClick = onOpenVoiceCommandModal
            )

            // Court Calendar & Hearing Reminders chip
            StatusPillChip(
                text = if (pendingRemindersCount > 0) "ቀጠሮዎች ($pendingRemindersCount)" else "ቀጠሮዎች",
                icon = Icons.Default.CalendarMonth,
                accentColor = if (pendingRemindersCount > 0) JudicialGold else DefendantBlue,
                modifier = Modifier.testTag("header_reminders_chip"),
                onClick = onOpenRemindersDialog
            )

            // Offline Sync Queue badge (visible when operations are queued)
            if (offlinePendingCount > 0) {
                StatusPillChip(
                    text = "ወረፋ: $offlinePendingCount ላክ",
                    icon = Icons.Default.HourglassEmpty,
                    accentColor = CoralDanger,
                    modifier = Modifier.testTag("header_offline_queue_chip"),
                    onClick = onFlushOfflineSync
                )
            }

            // API Key / Provider toggle chip
            StatusPillChip(
                text = maskedKeyLabel,
                icon = Icons.Default.Key,
                trailingIcon = if (isApiKeyPanelExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                accentColor = EmeraldTeal,
                modifier = Modifier.testTag("api_key_toggle_chip"),
                onClick = onToggleApiKeyPanel
            )

            // Notification Permission & Status chip
            StatusPillChip(
                text = if (notificationsEnabled) "ማሳወቂያ: ንቁ" else "ማሳወቂያ: ፍቀድ",
                icon = if (notificationsEnabled) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                accentColor = if (notificationsEnabled) EmeraldTeal else JudicialGold,
                modifier = Modifier.testTag("notification_permission_chip"),
                onClick = onRequestNotifications
            )

            // Security / Biometrics Lock Settings chip
            StatusPillChip(
                text = if (settings.archiveLockEnabled) "Archive Lock: ንቁ" else "መቆለፊያ: አዘጋጅ",
                icon = Icons.Default.Lock,
                accentColor = if (settings.archiveLockEnabled) JudicialGold else DefendantBlue,
                modifier = Modifier.testTag("security_chip"),
                onClick = onOpenSecuritySetup
            )

            // Model selector chip with dropdown
            Box {
                StatusPillChip(
                    text = selectedModel.modelId,
                    icon = Icons.Default.AutoAwesome,
                    trailingIcon = Icons.Default.ExpandMore,
                    accentColor = DefendantBlue,
                    modifier = Modifier.testTag("model_selector_chip"),
                    onClick = { modelMenuExpanded = true }
                )
                DropdownMenu(
                    expanded = modelMenuExpanded,
                    onDismissRequest = { modelMenuExpanded = false }
                ) {
                    AiModelOption.entries.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = option.displayLabel,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    if (option == selectedModel) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = EmeraldTeal,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            },
                            onClick = {
                                modelMenuExpanded = false
                                onSelectModel(option)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPillChip(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    trailingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = accentColor.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1
            )
            if (trailingIcon != null) {
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun ExpandableApiKeyCard(
    visible: Boolean,
    settings: JudicialSettings,
    isTesting: Boolean,
    testStatus: String?,
    onSaveAndTest: (String, Boolean) -> Unit,
    onResetToFirebase: () -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var apiKeyInput by remember(settings.customApiKey) { mutableStateOf(settings.customApiKey) }
    var showKey by remember { mutableStateOf(false) }

    val maskedHeader = if (apiKeyInput.length >= 8) {
        "${apiKeyInput.take(4)}••••••••${apiKeyInput.takeLast(4)}"
    } else if (settings.useCustomApiKey) {
        "AIza••••••"
    } else {
        "Firebase AI Logic (ነባሪ)"
    }

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, EmeraldTeal.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = null,
                            tint = JudicialGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Gemini API Key (Copy & Paste)",
                            style = MaterialTheme.typography.titleMedium,
                            color = JudicialGold
                        )
                    }
                    Text(
                        text = maskedHeader,
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldTeal
                    )
                }

                Text(
                    text = "Firebase AI Logic ያለ API Key በቀጥታ ይሠራል። የራስዎን Google AI Studio API Key መጠቀም ከፈለጉ እዚህ Paste አድርገው 'አስቀምጥ እና ሞክር' ይጫኑ።",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = { Text("የእርስዎ Gemini API Key (AIza...)") },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        Row {
                            IconButton(
                                onClick = {
                                    clipboard.getText()?.text?.let { pasted ->
                                        apiKeyInput = pasted.trim()
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentPaste,
                                    contentDescription = "ከClipboard ለጥፍ",
                                    tint = EmeraldTeal
                                )
                            }
                            IconButton(onClick = { showKey = !showKey }) {
                                Icon(
                                    imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showKey) "ደብቅ" else "አሳይ",
                                    tint = JudicialGold
                                )
                            }
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmeraldTeal,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("api_key_input_field")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            clipboard.getText()?.text?.let { pasted ->
                                apiKeyInput = pasted.trim()
                            }
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentPaste,
                            contentDescription = null,
                            tint = EmeraldTeal,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ከClipboard ለጥፍ", style = MaterialTheme.typography.labelMedium)
                    }

                    Button(
                        onClick = {
                            onSaveAndTest(apiKeyInput, apiKeyInput.isNotBlank())
                        },
                        enabled = !isTesting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JudicialGold,
                            contentColor = ChamberInputBg
                        ),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.testTag("save_and_test_api_button")
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = ChamberInputBg
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = if (apiKeyInput.isBlank()) "ግንኙነት ሞክር" else "አስቀምጥ እና ሞክር",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    IconButton(
                        onClick = {
                            onDismiss()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "ዝጋ",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (settings.useCustomApiKey || apiKeyInput.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            apiKeyInput = ""
                            onResetToFirebase()
                        },
                        border = BorderStroke(1.dp, EmeraldTeal.copy(alpha = 0.65f)),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reset_to_firebase_ai_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = EmeraldTeal,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "ወደ ነባሪ Firebase AI መልስ (ያለ API Key)",
                            color = EmeraldTeal,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                if (!testStatus.isNullOrBlank()) {
                    Text(
                        text = testStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = if ("ስህተት" in testStatus) CoralDanger else EmeraldTeal
                    )
                }
            }
        }
    }
}

@Composable
fun DualNavigationMenuRow(
    activeTab: NavTab,
    archiveCount: Int,
    archiveLockEnabled: Boolean,
    companionMessageCount: Int = 0,
    onSelectTab: (NavTab) -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val isWide = maxWidth >= 540.dp

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NavMenuCard(
                title = if (isWide) "መዝገብ እና ረቂቅ" else "መዝገብ/ረቂቅ",
                subtitle = if (isWide) "Workspace" else "ረቂቅ ዝግጅት",
                icon = Icons.Default.Gavel,
                selected = activeTab == NavTab.WORKSPACE,
                accentColor = JudicialGold,
                selectedContainer = JudicialGoldTint,
                compactMode = !isWide,
                trailingLock = false,
                testTag = "nav_tab_workspace",
                modifier = Modifier.weight(1f),
                onClick = { onSelectTab(NavTab.WORKSPACE) }
            )

            NavMenuCard(
                title = "ወዳጄ Gemini",
                subtitle = if (companionMessageCount > 0) {
                    "$companionMessageCount የሕግ ውይይት"
                } else {
                    "የሕግና ድምፅ ውይይት"
                },
                icon = Icons.Default.Forum,
                selected = activeTab == NavTab.COMPANION_CHAT,
                accentColor = DefendantBlue,
                selectedContainer = DefendantBlue.copy(alpha = 0.16f),
                compactMode = !isWide,
                trailingLock = false,
                testTag = "nav_tab_companion_chat",
                modifier = Modifier.weight(1f),
                onClick = { onSelectTab(NavTab.COMPANION_CHAT) }
            )

            NavMenuCard(
                title = if (isWide) "ማህደር (Archives)" else "ማህደር",
                subtitle = "$archiveCount መዝገቦች",
                icon = Icons.Default.Archive,
                selected = activeTab == NavTab.ARCHIVES,
                accentColor = EmeraldTeal,
                selectedContainer = EmeraldTealTint,
                compactMode = !isWide,
                trailingLock = archiveLockEnabled,
                testTag = "nav_tab_archives",
                modifier = Modifier.weight(1f),
                onClick = { onSelectTab(NavTab.ARCHIVES) }
            )
        }
    }
}

@Composable
private fun NavMenuCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accentColor: Color,
    selectedContainer: Color,
    compactMode: Boolean,
    trailingLock: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) selectedContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outline
        ),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        if (compactMode) {
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                    if (trailingLock) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Archive በባዮሜትሪክ የተጠበቀ",
                            tint = JudicialGold,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) accentColor else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (selected) accentColor else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (trailingLock) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Archive በባዮሜትሪክ የተጠበቀ",
                                tint = JudicialGold,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
