package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JudicialEmeraldPrimary
import com.example.ui.theme.JudicialGoldSecondary
import com.example.ui.theme.JudicialPlumAccent
import com.example.ui.theme.JudicialSlateTertiary
import com.example.ui.theme.JudicialTealAccent
import com.example.ui.theme.judicialOutlinedTextFieldColors

@Suppress("UNUSED_PARAMETER")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnlineSearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    searchResult: String?,
    isSearching: Boolean,
    onExecuteSearch: () -> Unit,
    onDiscussInChat: () -> Unit,
    onOpenVoiceModal: () -> Unit = {},
    isDualPane: Boolean = false,
    onOpenZFoldSettings: (() -> Unit)? = null,
    isMainScreen: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDarkTheme = isSystemInDarkTheme()
    val emeraldTint = if (isDarkTheme) Color(0xFF34D399) else JudicialEmeraldPrimary
    val goldTint = if (isDarkTheme) Color(0xFFFBBF24) else JudicialGoldSecondary
    val blueTint = if (isDarkTheme) Color(0xFF60A5FA) else JudicialSlateTertiary
    val tealTint = if (isDarkTheme) Color(0xFF2DD4BF) else JudicialTealAccent
    val plumTint = if (isDarkTheme) Color(0xFFA78BFA) else JudicialPlumAccent
    val scrollState = rememberScrollState()

    val sampleQueries = listOf(
        "የይርጋ መቋረጥ ሰበር ውሳኔ",
        "የውል አፈጻጸም እና ማፍረስ",
        "የመጀመሪያ ደረጃ መቃወሚያ ስነ-ስርዓት",
        "የማስረጃ ምዘና የሰበር ትርጉም",
        "የስራ ስንብት ካሳ አሰሪና ሰራተኛ",
        "የፍትሐብሔር ሥነ-ሥርዓት አንቀጽ 244"
    )
    val chipAccents = listOf(
        JudicialSlateTertiary to blueTint,
        JudicialEmeraldPrimary to emeraldTint,
        JudicialGoldSecondary to goldTint,
        JudicialTealAccent to tealTint,
        JudicialPlumAccent to plumTint,
        JudicialSlateTertiary to blueTint
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (onOpenZFoldSettings != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isMainScreen) emeraldTint.copy(alpha = 0.14f) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, emeraldTint.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenZFoldSettings() }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Devices,
                        contentDescription = "Z Fold 7",
                        tint = emeraldTint,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isMainScreen)
                            "Samsung Z Fold 7: ውስጣዊ ስክሪን (Main Screen)"
                        else
                            "Samsung Z Fold 7: ውጫዊ ስክሪን (Cover Screen)",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = emeraldTint
                    )
                }
            }
        }

        val searchCard = @Composable {
            // Search Header Card
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, blueTint.copy(alpha = 0.35f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(JudicialSlateTertiary.copy(alpha = if (isDarkTheme) 0.24f else 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = blueTint,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "የሰበር ውሳኔዎች እና የኢትዮጵያ ህጎች ፍለጋ",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Federal Cassation Decisions & Ethiopian Statutory Laws",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                color = blueTint
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // The Search Bar
                    OutlinedTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        placeholder = { Text("የሰበር መዝገብ ቁጥር፣ አርዕስት ወይም የህግ ድንጋጌ ይፈልጉ...", fontSize = 13.sp) },
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp
                        ),
                        colors = judicialOutlinedTextFieldColors(),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onExecuteSearch() }),
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (query.isNotBlank()) {
                                    IconButton(onClick = { onQueryChange("") }) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "አጽዳ",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(onClick = onOpenVoiceModal) {
                                    Icon(
                                        imageVector = Icons.Default.Mic,
                                        contentDescription = "በድምፅ ፈልግ",
                                        tint = emeraldTint
                                    )
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("online_search_bar"),
                        shape = RoundedCornerShape(14.dp)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Button(
                        onClick = onExecuteSearch,
                        enabled = query.isNotBlank() && !isSearching,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JudicialSlateTertiary,
                            contentColor = Color.White,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("search_action_button")
                    ) {
                        if (isSearching) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("በመፈለግ ላይ...", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(imageVector = Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ፈልግ (Search Precedents & Laws)", fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Quick Search Suggestion Chips
                    Text(
                        text = "ተዘውታሪ የፍለጋ ርዕሶች፡",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        sampleQueries.forEachIndexed { index, sample ->
                            val (solidBase, accentTint) = chipAccents[index % chipAccents.size]
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = solidBase.copy(alpha = if (isDarkTheme) 0.22f else 0.11f),
                                border = BorderStroke(1.dp, accentTint.copy(alpha = 0.55f)),
                                modifier = Modifier.clickable {
                                    onQueryChange(sample)
                                }
                            ) {
                                Text(
                                    text = sample,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        val resultCard = @Composable {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, goldTint.copy(alpha = 0.4f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.AutoAwesome, contentDescription = null, tint = goldTint)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "የፍለጋ ውጤት",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = emeraldTint
                            )
                        }

                        Row {
                            // Copy
                            IconButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val clip = ClipData.newPlainText("የሰበር እና የህግ ፍለጋ", searchResult)
                                    clipboard.setPrimaryClip(clip)
                                    Toast.makeText(context, "ውጤቱ ተቀድቷል", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "ቅዳ",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp)
                                )
                            }

                            // Share
                            IconButton(
                                onClick = {
                                    val intent = Intent().apply {
                                        action = Intent.ACTION_SEND
                                        putExtra(Intent.EXTRA_TEXT, searchResult)
                                        type = "text/plain"
                                    }
                                    context.startActivity(Intent.createChooser(intent, "የህግ ፍለጋ አጋራ"))
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    Icons.Default.Share,
                                    contentDescription = "አጋራ",
                                    tint = blueTint,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    SelectionContainer {
                        Text(
                            text = searchResult ?: "",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                lineHeight = 22.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // "በውይይት መርምር (Discuss in Chat)" Button
                    Button(
                        onClick = onDiscussInChat,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = JudicialGoldSecondary,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("discuss_search_in_chat_btn")
                    ) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("ይህን የህግ ውጤት በውይይት መርምር (ወደ ውይይት ውሰድ)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }

        val emptyResultCard = @Composable {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(28.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(emeraldTint.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = emeraldTint,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "የሰበር እና የህግ ማጣቀሻ ፍለጋ ውጤት እዚህ ይታያል",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "በግራ በኩል የሚፈልጉትን የሰበር ውሳኔ ጭብጥ፣ አዋጅ፣ ደንብ ወይም መመሪያ ጽፈው 'ፈልግ' ሲጫኑ ዝርዝር ህጋዊ ማብራሪያው እዚህ ጎን ለጎን ተዘርግቶ ይታያል።",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        // Unified full-width layout (split screen removed)
        searchCard()
        if (searchResult != null) {
            resultCard()
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}
