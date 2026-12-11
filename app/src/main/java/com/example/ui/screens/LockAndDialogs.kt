package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import coil.compose.AsyncImage
import com.example.data.CaseType
import com.example.data.JudicialSettings
import com.example.ui.theme.ChamberMidnight
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.DefendantBlue
import com.example.ui.theme.EmeraldTeal
import com.example.ui.theme.EmeraldTealTint
import com.example.ui.theme.JudicialGold
import com.example.util.EthiopianCalendarHelper
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun Context.findFragmentActivity(): FragmentActivity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is FragmentActivity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

private fun launchBiometricPrompt(
    context: Context,
    title: String,
    subtitle: String,
    onSuccess: () -> Unit,
    onError: (String) -> Unit
) {
    val activity = context.findFragmentActivity()
    if (activity == null) {
        onError("Biometric UI አልተገኘም፤ PIN ይጠቀሙ።")
        return
    }
    val executor = ContextCompat.getMainExecutor(context)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                onError("ባዮሜትሪክ አልተሳካም ($errString)፤ PIN ወይም መልሶ መክፈቻ ይጠቀሙ።")
            }
        }
    )

    val builder = BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setSubtitle(subtitle)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        builder.setAllowedAuthenticators(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
    } else {
        builder.setNegativeButtonText("PIN ተጠቀም")
    }
    prompt.authenticate(builder.build())
}

private fun canAuthenticateBiometric(context: Context): Boolean {
    val bm = BiometricManager.from(context)
    val authenticators = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
    } else {
        BiometricManager.Authenticators.BIOMETRIC_WEAK
    }
    return bm.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
}

@Composable
fun ArchiveBiometricGate(
    hasPasscodeConfigured: Boolean,
    onVerifyPasscode: (String) -> Boolean,
    onBiometricSuccess: () -> Unit,
    onDisableArchiveLockFallback: () -> Unit
) {
    val context = LocalContext.current
    var enteredPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val biometricAvailable = remember(context) { canAuthenticateBiometric(context) }

    LaunchedEffect(biometricAvailable) {
        if (biometricAvailable) {
            launchBiometricPrompt(
                context = context,
                title = "ማህደር (Archives) ጥበቃ",
                subtitle = "የተዘጉ የፍርድ ቤት መዝገቦችን ለመክፈት የጣት አሻራ ወይም ፊት ይጠቀሙ",
                onSuccess = onBiometricSuccess,
                onError = { errorMsg = it }
            )
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, JudicialGold.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("archive_biometric_gate")
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = JudicialGold.copy(alpha = 0.14f),
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Fingerprint,
                        contentDescription = "የArchive ባዮሜትሪክ መቆለፊያ",
                        tint = JudicialGold,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            Text(
                text = "ማህደር (Archives) በባዮሜትሪክ ተቆልፏል",
                style = MaterialTheme.typography.headlineSmall,
                color = JudicialGold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "ሚስጥራዊ የተዘጉ የፍርድ ቤት መዝገቦችንና የአጻጻፍ ስልት ናሙናዎችን ለመክፈት በጣት አሻራ / ፊት ወይም PIN ያረጋግጡ።",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            if (biometricAvailable) {
                Button(
                    onClick = {
                        launchBiometricPrompt(
                            context = context,
                            title = "ማህደር (Archives) ጥበቃ",
                            subtitle = "የጣት አሻራ ወይም የፊት መለያ ይጠቀሙ",
                            onSuccess = onBiometricSuccess,
                            onError = { errorMsg = it }
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldTeal,
                        contentColor = ChamberMidnight
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("archive_biometric_unlock_button")
                ) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("በባዮሜትሪክ ክፈት (Unlock Biometrics)", fontWeight = FontWeight.Bold)
                }
            }

            if (hasPasscodeConfigured) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(6) { idx ->
                        val filled = idx < enteredPin.length
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(
                                    if (filled) JudicialGold else MaterialTheme.colorScheme.outline
                                )
                        )
                    }
                }

                PinKeypad(
                    enteredPin = enteredPin,
                    biometricAvailable = biometricAvailable,
                    onDigit = { digit ->
                        if (enteredPin.length < 6) {
                            enteredPin += digit
                            errorMsg = null
                        }
                    },
                    onBackspace = {
                        if (enteredPin.isNotEmpty()) {
                            enteredPin = enteredPin.dropLast(1)
                            errorMsg = null
                        }
                    },
                    onBiometric = {
                        launchBiometricPrompt(
                            context = context,
                            title = "ማህደር (Archives) ጥበቃ",
                            subtitle = "የጣት አሻራ ወይም ፊት ይጠቀሙ",
                            onSuccess = onBiometricSuccess,
                            onError = { errorMsg = it }
                        )
                    }
                )

                Button(
                    onClick = {
                        if (enteredPin.length < 4) {
                            errorMsg = "ቢያንስ 4 አሃዝ PIN ያስገቡ"
                        } else if (!onVerifyPasscode(enteredPin)) {
                            errorMsg = "የተሳሳተ PIN ነው"
                            enteredPin = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = JudicialGold,
                        contentColor = ChamberMidnight
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("በPIN ክፈት", fontWeight = FontWeight.Bold)
                }
            } else if (!biometricAvailable) {
                // Emulator / device without biometric or PIN enrolled yet: clean unlock fallback
                Button(
                    onClick = onBiometricSuccess,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = JudicialGold,
                        contentColor = ChamberMidnight
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("ማህደር ክፈት (በመሣሪያው ላይ Biometric አልተመዘገበም)", fontWeight = FontWeight.Bold)
                }
            }

            if (!errorMsg.isNullOrBlank()) {
                Text(
                    text = errorMsg.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = CoralDanger,
                    textAlign = TextAlign.Center
                )
            }

            TextButton(onClick = onDisableArchiveLockFallback) {
                Text(
                    text = "የማህደር መቆለፊያን አንሳ (Disable Archive Lock)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun JudicialLockOverlay(
    onVerifyPasscode: (String) -> Boolean,
    onBiometricSuccess: () -> Unit,
    onDisableLockFallback: () -> Unit
) {
    val context = LocalContext.current
    var enteredPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val biometricAvailable = remember(context) { canAuthenticateBiometric(context) }

    BackHandler {
        // Prevent dismissing the security lock overlay with system Back gesture
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ChamberMidnight.copy(alpha = 0.98f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, JudicialGold.copy(alpha = 0.5f)),
            modifier = Modifier.widthIn(max = 420.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = JudicialGold.copy(alpha = 0.14f),
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "የመዝገብ ጥበቃ መቆለፊያ",
                            tint = JudicialGold,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Text(
                    text = "የዳኝነት መዝገብ ጥበቃ",
                    style = MaterialTheme.typography.headlineSmall,
                    color = JudicialGold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "ሚስጥራዊ የፍርድ ቤት ሰነዶችን ለመጠበቅ PIN ወይም ባዮሜትሪክ ያስገቡ",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(6) { idx ->
                        val filled = idx < enteredPin.length
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(
                                    if (filled) JudicialGold else MaterialTheme.colorScheme.outline
                                )
                        )
                    }
                }

                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = CoralDanger
                    )
                }

                PinKeypad(
                    enteredPin = enteredPin,
                    biometricAvailable = biometricAvailable,
                    onDigit = { digit ->
                        if (enteredPin.length < 6) {
                            enteredPin += digit
                            errorMsg = null
                        }
                    },
                    onBackspace = {
                        if (enteredPin.isNotEmpty()) {
                            enteredPin = enteredPin.dropLast(1)
                            errorMsg = null
                        }
                    },
                    onBiometric = {
                        launchBiometricPrompt(
                            context = context,
                            title = "የኑህ ረዳት ዳኛና ወዳጅ",
                            subtitle = "የፍርድ ቤት መዝገቦችን ለመክፈት የጣት አሻራ ወይም ፊት ይጠቀሙ",
                            onSuccess = onBiometricSuccess,
                            onError = { errorMsg = it }
                        )
                    }
                )

                Button(
                    onClick = {
                        if (enteredPin.length < 4) {
                            errorMsg = "ቢያንስ 4 አሃዝ PIN ያስገቡ"
                        } else if (!onVerifyPasscode(enteredPin)) {
                            errorMsg = "የተሳሳተ PIN ነው፤ እንደገና ይሞክሩ"
                            enteredPin = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = JudicialGold,
                        contentColor = ChamberMidnight
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("ክፈት (Unlock)", fontWeight = FontWeight.Bold)
                }

                TextButton(onClick = onDisableLockFallback) {
                    Text(
                        text = "PIN ከረሱ መቆለፊያውን አንሳ (Recovery Reset)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PinKeypad(
    enteredPin: String,
    biometricAvailable: Boolean,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onBiometric: () -> Unit
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("BIO", "0", "DEL")
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                row.forEach { key ->
                    when (key) {
                        "BIO" -> {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = biometricAvailable, onClick = onBiometric)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Fingerprint,
                                        contentDescription = "ባዮሜትሪክ",
                                        tint = if (biometricAvailable) EmeraldTeal else MaterialTheme.colorScheme.outline
                                    )
                                }
                            }
                        }

                        "DEL" -> {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = enteredPin.isNotEmpty(), onClick = onBackspace)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Backspace,
                                        contentDescription = "አጥፋ",
                                        tint = CoralDanger
                                    )
                                }
                            }
                        }

                        else -> {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .clickable { onDigit(key) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = key,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SecuritySetupDialog(
    isAppLockEnabled: Boolean,
    isArchiveLockEnabled: Boolean,
    hasExistingPin: Boolean,
    onSaveSecurity: (appLock: Boolean, archiveLock: Boolean, newPin: String?) -> Unit,
    onDisableAllLocks: () -> Unit,
    onDismiss: () -> Unit
) {
    var appLock by remember { mutableStateOf(isAppLockEnabled) }
    var archiveLock by remember { mutableStateOf(isArchiveLockEnabled) }
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "የባዮሜትሪክ እና የPIN መቆለፊያ ቅንብር",
                style = MaterialTheme.typography.titleLarge,
                color = JudicialGold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("የማህደር (Archive) ባዮሜትሪክ መቆለፊያ", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "ማህደር (Archives) ሲከፈት የጣት አሻራ/ፊት ወይም PIN ይጠይቃል",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = archiveLock, onCheckedChange = { archiveLock = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ሙሉ መተግበሪያ መቆለፊያ", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "መተግበሪያው ሲከፈት PIN / ባዮሜትሪክ ይጠይቃል",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = appLock, onCheckedChange = { appLock = it })
                }

                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin = it },
                    label = {
                        Text(if (hasExistingPin) "አዲስ PIN (ለመቀየር ብቻ - አማራጭ)" else "PIN ያዘጋጁ (4–6 አሃዝ)")
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) confirmPin = it },
                    label = { Text("PIN ደግመው ያረጋግጡ") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!error.isNullOrBlank()) {
                    Text(error.orEmpty(), color = CoralDanger, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val enteringNewPin = pin.isNotEmpty() || confirmPin.isNotEmpty()
                    when {
                        enteringNewPin && pin.length < 4 -> error = "PIN ቢያንስ 4 አሃዝ መሆን አለበት"
                        enteringNewPin && pin != confirmPin -> error = "ሁለቱ PIN አይመሳሰሉም"
                        else -> {
                            onSaveSecurity(appLock, archiveLock, if (enteringNewPin) pin else null)
                            onDismiss()
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = JudicialGold,
                    contentColor = ChamberMidnight
                )
            ) {
                Text("አስቀምጥ")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (isAppLockEnabled || isArchiveLockEnabled) {
                    TextButton(
                        onClick = {
                            onDisableAllLocks()
                            onDismiss()
                        }
                    ) {
                        Text("ሁሉንም አጥፋ", color = CoralDanger)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("ዝጋ")
                }
            }
        }
    )
}

@Composable
fun GoogleDriveSyncDialog(
    settings: JudicialSettings,
    isSigningIn: Boolean,
    isSyncing: Boolean,
    isSyncingFirestore: Boolean,
    firestoreSyncedCount: Int?,
    firestoreError: String?,
    firestoreStatus: String?,
    syncStatus: String?,
    onSignInClick: (Activity) -> Unit,
    onSyncNowClick: (Activity) -> Unit,
    onSyncFirestoreNow: () -> Unit,
    onSignOutClick: () -> Unit,
    onToggleAutoSync: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = context.findFragmentActivity()
    val isSignedIn = settings.googleEmail.isNotBlank()
    val lastSyncFormatted = remember(settings.lastDriveSyncTime) {
        if (settings.lastDriveSyncTime <= 0L) {
            "ገና አልተመሳሰለም"
        } else {
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                .format(Date(settings.lastDriveSyncTime))
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.CloudSync, contentDescription = null, tint = EmeraldTeal)
                Text(
                    text = "Firebase & Google Drive Sync",
                    style = MaterialTheme.typography.titleLarge,
                    color = JudicialGold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSignedIn) EmeraldTealTint else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (isSignedIn) EmeraldTeal.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = null,
                            tint = if (isSignedIn) EmeraldTeal else DefendantBlue,
                            modifier = Modifier.size(32.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isSignedIn) settings.googleDisplayName.ifBlank { "Google መለያ" } else "አልገቡም",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (isSignedIn) settings.googleEmail else "መዝገቦችንና ማህደርን ለማስቀመጥ በGoogle ይግቡ",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Firestore Cloud Sync status & action
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Firebase Firestore Cloud",
                            style = MaterialTheme.typography.titleSmall,
                            color = JudicialGold
                        )
                        Text(
                            text = when {
                                firestoreError != null -> "ሁኔታ: ስህተት — $firestoreError"
                                firestoreSyncedCount != null -> "ሁኔታ: ንቁ • $firestoreSyncedCount መዝገብ(ቦች) ተመሳስለዋል"
                                else -> "ሁኔታ: ከFirebase Firestore ጋር በመገናኘት ላይ..."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (firestoreError != null) CoralDanger else EmeraldTeal
                        )
                        if (!firestoreStatus.isNullOrBlank()) {
                            Text(
                                text = firestoreStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = if ("ስህተት" in firestoreStatus || "አልተሳካም" in firestoreStatus) CoralDanger else EmeraldTeal
                            )
                        }
                        Button(
                            onClick = onSyncFirestoreNow,
                            enabled = !isSyncingFirestore,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = JudicialGold,
                                contentColor = ChamberMidnight
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sync_firestore_now_button")
                        ) {
                            if (isSyncingFirestore) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = ChamberMidnight
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text("ሁሉንም ወደ Firestore አመሳስል", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (!isSignedIn) {
                    Button(
                        onClick = { activity?.let(onSignInClick) },
                        enabled = !isSigningIn && activity != null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JudicialGold,
                            contentColor = ChamberMidnight
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("google_sign_in_button")
                    ) {
                        if (isSigningIn) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = ChamberMidnight
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text("በGoogle መለያ ግባ (Sign in with Google)", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = { activity?.let(onSyncNowClick) },
                        enabled = !isSyncing && activity != null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldTeal,
                            contentColor = ChamberMidnight
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sync_drive_now_button")
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = ChamberMidnight
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        } else {
                            Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text("አሁን ከGoogle Drive ጋር አመሳስል", fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ራስ-ሰር Drive Sync",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Switch(
                            checked = settings.autoDriveSync,
                            onCheckedChange = onToggleAutoSync
                        )
                    }

                    Text(
                        text = "የመጨረሻ ማመሳሰል: $lastSyncFormatted",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedButton(
                        onClick = onSignOutClick,
                        border = BorderStroke(1.dp, CoralDanger.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("google_sign_out_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Logout,
                            contentDescription = null,
                            tint = CoralDanger,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ከGoogle መለያ ውጣ", color = CoralDanger)
                    }
                }

                if (!syncStatus.isNullOrBlank()) {
                    Text(
                        text = syncStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = if ("ስህተት" in syncStatus || "አልተሳካም" in syncStatus) CoralDanger else EmeraldTeal
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("ዝጋ")
            }
        }
    )
}

@Composable
fun PasteArchiveDialog(
    initialCaseType: CaseType,
    onSave: (fileNum: String, judges: String, date: String, type: CaseType, content: String, isStyleRef: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var fileNum by remember { mutableStateOf("") }
    var judges by remember { mutableStateOf(initialCaseType.defaultJudges) }
    var date by remember { mutableStateOf(EthiopianCalendarHelper.todayNumeric()) }
    var selectedType by remember { mutableStateOf(initialCaseType) }
    var content by remember { mutableStateOf("") }
    var isStyleRef by remember { mutableStateOf(true) }

    BackHandler(onBack = onDismiss)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 580.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "የቀድሞ ውሳኔ / ብይን በጽሁፍ ለጥፍ",
                        style = MaterialTheme.typography.titleLarge,
                        color = JudicialGold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "ዝጋ")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CaseType.entries.forEach { type ->
                        val active = selectedType == type
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) JudicialGold.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (active) JudicialGold else MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedType = type }
                        ) {
                            Text(
                                text = type.shortLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) JudicialGold else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = fileNum,
                        onValueChange = { fileNum = it },
                        label = { Text("የመ/ቁ") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = date,
                        onValueChange = { date = it },
                        label = { Text("ቀን") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = judges,
                    onValueChange = { judges = it },
                    label = { Text("ዳኛ / ዳኞች") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("የውሳኔው ወይም የብይኑ ሙሉ ጽሁፍ...") },
                    minLines = 7,
                    maxLines = 14,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paste_archive_content_field")
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { isStyleRef = !isStyleRef }
                ) {
                    Checkbox(checked = isStyleRef, onCheckedChange = { isStyleRef = it })
                    Text(
                        text = "የአጻጻፍ ስልት ናሙና (Style Reference) አድርግ",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(onClick = onDismiss) {
                        Text("ይቅር")
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Button(
                        onClick = {
                            if (content.isNotBlank()) {
                                onSave(fileNum, judges, date, selectedType, content, isStyleRef)
                                onDismiss()
                            }
                        },
                        enabled = content.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldTeal,
                            contentColor = ChamberMidnight
                        )
                    ) {
                        Text("በማህደር አስቀምጥ", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun ImagePreviewDialog(
    imagePath: String,
    title: String,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = ChamberMidnight,
            border = BorderStroke(1.dp, JudicialGold.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .padding(12.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = JudicialGold)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "ዝጋ", tint = CoralDanger)
                    }
                }
                AsyncImage(
                    model = File(imagePath),
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(480.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            }
        }
    }
}
