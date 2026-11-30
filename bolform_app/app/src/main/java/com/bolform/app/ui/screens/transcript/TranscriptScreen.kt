package com.bolform.app.ui.screens.transcript

import android.Manifest
import android.content.pm.PackageManager
import android.text.Editable
import android.text.TextWatcher
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.AppCompatEditText
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.bolform.app.ui.theme.PrimaryBlue
import com.bolform.app.ui.viewmodel.BolFormViewModel

/**
 * Screen 1: Visit & Dictation Screen with Wispr Flow integration.
 * Supports dual editor modes (Compose OutlinedTextField or AndroidView AppCompatEditText)
 * to handle any voice injection IME state desync cleanly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranscriptScreen(
    viewModel: BolFormViewModel,
    onNavigateToReview: () -> Unit
) {
    val transcriptText by viewModel.transcript.collectAsState()
    val useAppCompat by viewModel.useAppCompatEditor.collectAsState()
    val householdId by viewModel.householdId.collectAsState()
    val dictationMs by viewModel.dictationMs.collectAsState()

    val builtInSttEnabled by viewModel.builtInSttEnabled.collectAsState()
    val sttLanguage by viewModel.sttLanguage.collectAsState()
    val isSttListening by viewModel.isSttListening.collectAsState()
    val sttPartialText by viewModel.sttPartialText.collectAsState()
    val sttError by viewModel.sttError.collectAsState()
    val isOnDeviceSttSupported by viewModel.isOnDeviceSttSupported.collectAsState()

    val context = LocalContext.current
    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startBuiltInStt()
        }
    }

    val sampleDictations = listOf(
        "Marij Sunita Devi, umar 45 saal, BP 140/90 nahi actually 120/80 hai, bukhar 101.4 F, sar dard aur khasi hai, paracetamol 500mg diya.",
        "Ramesh Kumar, aayu chalis saal, purush, mobile 9876543210, BP 130/85, pulse 78, wajan 68 kilo, koi taklif nahi hai.",
        "Anita Sharma, umar 28 saal, mahila, garbhvati hai, BP lagbhag 118/76, kal se ulti aur dast ho raha hai, ORS diya.",
        "Mohammad Rafiq, umar 62 saal, BP 160/95 pakka hai, sugar 220, chakkar aa raha hai, amlodipine diya, CHC refer kiya.",
        "रोगी का नाम: गीता देवी। उम्र: 34 साल। वजन 54 किलो, ऑक्सीजन 97%, खांसी नहीं है, बुखार शायद 100.5 F।",
        "Household ID HH-789, marij Sunita Devi, umar 28 saal, mahila, mobile 9876543210, address Rampur Ward 4, BP 120/80, bukhar 101.2 F, pulse 84 bpm, oxygen 98%, wajan 54 kg, lambai 156 cm, sugar 105, garbhvati hai, tika lag gaya, sar dard aur khasi hai, paracetamol diya, allergy penicillin, PHC refer kiya, 5 din baad follow up, notes: patient stable hai.",
        "मरीज का नाम रवीश कुमार उमर 60 साल जेंडर ट्रांस बीपी 120 बात 80 टेंपरेचर 101 फारेनहाइट विजिट डेट 28/11/2026"
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("BolForm: ASHA Visit", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("Household: $householdId", style = MaterialTheme.typography.labelMedium)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = PrimaryBlue,
                    titleContentColor = Color.White
                ),
                actions = {
                    // Built-in STT Quick Toggle in Top Bar
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(end = 4.dp)
                    ) {
                        Icon(
                            imageVector = if (builtInSttEnabled) Icons.Default.Mic else Icons.Default.MicOff,
                            contentDescription = "STT",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (builtInSttEnabled) "STT ON" else "STT OFF",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Switch(
                            checked = builtInSttEnabled,
                            onCheckedChange = { viewModel.toggleBuiltInStt(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Color(0xFF00E676),
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = Color(0x80FFFFFF)
                            )
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Instructions banner
            Surface(
                color = Color(0xFFE3F2FD),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Mic,
                        contentDescription = "Wispr Flow Dictation",
                        tint = PrimaryBlue,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Tap text box and dictate via Wispr Flow in Hindi or Hinglish. 100% on-device processing.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF0D47A1)
                    )
                }
            }

            // Built-in In-App STT Card (Default OFF; works alongside Wispr Flow)
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, if (builtInSttEnabled) PrimaryBlue else Color(0xFFE0E0E0)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Built-in STT (Hindi / English)",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = if (builtInSttEnabled) {
                                    if (isOnDeviceSttSupported) "Active alongside Wispr Flow (On-device ready)"
                                    else "Active alongside Wispr Flow (System speech recognizer)"
                                } else {
                                    "Off by default — toggle ON to dictate directly in-app"
                                },
                                fontSize = 11.sp,
                                color = Color.Gray
                            )
                        }
                        Switch(
                            checked = builtInSttEnabled,
                            onCheckedChange = { viewModel.toggleBuiltInStt(it) }
                        )
                    }

                    if (builtInSttEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = sttLanguage == "hi-IN",
                                    onClick = { viewModel.setSttLanguage("hi-IN") },
                                    label = { Text("Hindi (hi-IN)", fontSize = 12.sp) }
                                )
                                FilterChip(
                                    selected = sttLanguage == "en-IN",
                                    onClick = { viewModel.setSttLanguage("en-IN") },
                                    label = { Text("English (en-IN)", fontSize = 12.sp) }
                                )
                            }

                            Button(
                                onClick = {
                                    if (isSttListening) {
                                        viewModel.stopBuiltInStt()
                                    } else {
                                        val hasPerm = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (hasPerm) {
                                            viewModel.startBuiltInStt()
                                        } else {
                                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSttListening) Color(0xFFD32F2F) else PrimaryBlue
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    if (isSttListening) Icons.Default.Stop else Icons.Default.Mic,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isSttListening) "Stop" else "Speak",
                                    fontSize = 12.sp
                                )
                            }
                        }

                        if (isSttListening) {
                            Text(
                                text = if (sttPartialText.isNotBlank()) "Listening: \"$sttPartialText\"" else "Listening (${if (sttLanguage == "hi-IN") "Hindi" else "English"})...",
                                fontSize = 12.sp,
                                color = PrimaryBlue,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        sttError?.let { err ->
                            Text(
                                text = err,
                                fontSize = 12.sp,
                                color = Color(0xFFD32F2F)
                            )
                        }
                    }
                }
            }

            // Dictation Input Area
            Text(
                text = "Visit Transcript (Dictation / Manual Edit):",
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleMedium
            )

            if (!useAppCompat) {
                // Jetpack Compose OutlinedTextField
                OutlinedTextField(
                    value = transcriptText,
                    onValueChange = { viewModel.onTranscriptChanged(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    placeholder = {
                        Text("Bolkar likhein ya type karein (e.g. Marij Sunita Devi, umar 45 saal, BP 120/80...)")
                    },
                    shape = RoundedCornerShape(8.dp)
                )
            } else {
                // AndroidView AppCompatEditText wrapper for robust IME text injection
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                ) {
                    AndroidView<AppCompatEditText>(
                        factory = { ctx ->
                            AppCompatEditText(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                hint = "Native IME Editor: Dictate via Wispr Flow..."
                                gravity = android.view.Gravity.TOP or android.view.Gravity.START
                                setPadding(24, 24, 24, 24)
                                setText(viewModel.transcript.value)
                                addTextChangedListener(object : TextWatcher {
                                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                                        viewModel.onTranscriptChanged(s?.toString() ?: "")
                                    }
                                    override fun afterTextChanged(s: Editable?) {}
                                })
                            }
                        },
                        update = { view: AppCompatEditText ->
                            if (view.text?.toString() != transcriptText) {
                                view.setText(transcriptText)
                                view.setSelection(transcriptText.length)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Quick Samples Chips
            Text(
                text = "Quick Hindi/Hinglish Samples:",
                style = MaterialTheme.typography.labelMedium,
                color = Color.Gray
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                sampleDictations.forEachIndexed { index, sample ->
                    AssistChip(
                        onClick = { viewModel.onTranscriptChanged(sample) },
                        label = { Text("Sample ${index + 1}: ${sample.take(48)}...", fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
            }

            if (dictationMs > 0) {
                Text(
                    text = "Dictation active: ${dictationMs / 1000}s",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF2E7D32)
                )
            }

            Spacer(modifier = Modifier.weight(1f, fill = false))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Next Person (Same Household)
                OutlinedButton(
                    onClick = { viewModel.startNextPersonSameHousehold() },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Next Person (HH)", fontSize = 13.sp)
                }

                // Review & Validate Button
                Button(
                    onClick = {
                        viewModel.extractAndValidate()
                        onNavigateToReview()
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    enabled = transcriptText.isNotBlank()
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Extract & Review", fontSize = 13.sp)
                }
            }
        }
    }
}
