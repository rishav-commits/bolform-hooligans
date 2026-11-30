package com.bolform.app.ui.screens.review

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bolform.app.data.model.ReviewAction
import com.bolform.app.ui.theme.ErrorRed
import com.bolform.app.ui.theme.PrimaryBlue
import com.bolform.app.ui.theme.SuccessGreen
import com.bolform.app.ui.theme.WarningAmber
import com.bolform.app.ui.viewmodel.BolFormViewModel

/**
 * Screen 2: Review & Validation Screen.
 * - Displays canonical fields grouped clearly (Core, Vitals, Maternal/Clinical)
 * - Differentiates ASK BACK (uncertain/retracted/missing) vs CONFIRM (self-corrected/approx/safety)
 * - Structured TTS read-back (hi-IN / en-IN)
 * - Explicit target forms listing before "Fill and save all" approval
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    viewModel: BolFormViewModel,
    onNavigateToReport: () -> Unit,
    onBack: () -> Unit
) {
    val record by viewModel.canonicalRecord.collectAsState()
    val validationRes by viewModel.validationResult.collectAsState()
    val sourceSentences by viewModel.sourceSentences.collectAsState()
    val allProfiles by viewModel.allProfiles.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    var showAllOptionalFields by remember { mutableStateOf(false) }

    var selectedProfiles by remember(allProfiles) {
        mutableStateOf(
            allProfiles.filter { p ->
                p.targetPackage == context.packageName || try {
                    context.packageManager.getPackageInfo(p.targetPackage, 0)
                    true
                } catch (_: Exception) { false }
            }.map { it.profileId }.toSet()
        )
    }

    val issuesMap = remember(validationRes) {
        validationRes?.issues?.associateBy { it.fieldName } ?: emptyMap()
    }

    val awaitingFinalProceed by viewModel.awaitingFinalProceedConfirmation.collectAsState()
    val voiceFeedback by viewModel.reviewVoiceFeedback.collectAsState()
    val isListening by viewModel.isSttListening.collectAsState()
    val sttPartial by viewModel.sttPartialText.collectAsState()
    var voiceCommandText by remember { mutableStateOf("") }

    LaunchedEffect(selectedProfiles.size) {
        viewModel.setSelectedProfileCount(selectedProfiles.size)
    }

    val askBackCount = remember(validationRes) {
        validationRes?.issues
            ?.filter { it.action == ReviewAction.ASK_BACK }
            ?.map { if (it.fieldName == "bpDiastolic") "bpSystolic" else it.fieldName }
            ?.distinct()
            ?.size ?: 0
    }
    val confirmCount = remember(validationRes) {
        validationRes?.issues
            ?.filter { it.action == ReviewAction.CONFIRM }
            ?.map { if (it.fieldName == "bpDiastolic") "bpSystolic" else it.fieldName }
            ?.distinct()
            ?.size ?: 0
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Review Extracted Record", fontWeight = FontWeight.Bold, fontSize = 18.sp) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = PrimaryBlue,
                    titleContentColor = Color.White
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // TTS Read-back Bar
            Surface(
                color = Color(0xFFEDE7F6),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Audio Read-Back (On-Device TTS)",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = Color(0xFF4A148C)
                        )
                        Text(
                            text = "Fixed structured template (Hindi / English)",
                            fontSize = 11.sp,
                            color = Color(0xFF6A1B9A)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(onClick = { viewModel.speakRecord(useHindi = true) }) {
                            Icon(Icons.Default.VolumeUp, contentDescription = "TTS Hindi", tint = Color(0xFF4A148C))
                        }
                        IconButton(onClick = { viewModel.stopTts() }) {
                            Icon(Icons.Default.Stop, contentDescription = "Stop TTS", tint = Color.Gray)
                        }
                    }
                }
            }

            // Compact Voice Confirm / Edit Bar (Mic + Wispr Flow)
            Surface(
                color = if (awaitingFinalProceed) Color(0xFFE8F5E9) else Color(0xFFE3F2FD),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilledTonalIconButton(
                            onClick = {
                                if (isListening) {
                                    viewModel.stopBuiltInStt()
                                } else {
                                    viewModel.startReviewVoiceListening(selectedProfiles.toList(), onNavigateToReport)
                                }
                            },
                            modifier = Modifier.size(40.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = if (isListening) ErrorRed else PrimaryBlue,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(
                                imageVector = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                                contentDescription = if (isListening) "Stop Listening" else "Voice Confirm",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        OutlinedTextField(
                            value = voiceCommandText,
                            onValueChange = { voiceCommandText = it },
                            placeholder = {
                                Text(
                                    text = if (awaitingFinalProceed) "Say/type 'yes' or 'haan' to fill" else "Say 'yes/haan' or 'BP 120/80'",
                                    fontSize = 12.sp
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    if (voiceCommandText.isNotBlank()) {
                                        viewModel.processReviewVoiceInput(
                                            spokenText = voiceCommandText,
                                            selectedProfileIds = selectedProfiles.toList(),
                                            onProceedToFill = onNavigateToReport
                                        )
                                        voiceCommandText = ""
                                    }
                                }
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalIconButton(
                            onClick = {
                                viewModel.processReviewVoiceInput(
                                    spokenText = voiceCommandText,
                                    selectedProfileIds = selectedProfiles.toList(),
                                    onProceedToFill = onNavigateToReport
                                )
                                voiceCommandText = ""
                            },
                            enabled = voiceCommandText.isNotBlank(),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = "Apply", tint = SuccessGreen)
                        }
                    }

                    if (isListening && sttPartial.isNotBlank()) {
                        Text(
                            text = "Listening: \"$sttPartial\"",
                            fontSize = 11.sp,
                            color = PrimaryBlue,
                            fontWeight = FontWeight.Medium
                        )
                    } else if (!voiceFeedback.isNullOrBlank()) {
                        Text(
                            text = voiceFeedback!!,
                            fontSize = 11.sp,
                            color = Color(0xFF1B5E20),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Summary banner for ASK BACK vs CONFIRM counts (with 1-tap Confirm All)
            if (askBackCount > 0 || confirmCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (askBackCount > 0) {
                        Surface(
                            color = Color(0xFFFFEBEE),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Ask Patient ($askBackCount)",
                                color = ErrorRed,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                    if (confirmCount > 0) {
                        Surface(
                            color = Color(0xFFFFF8E1),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Need Confirm ($confirmCount)",
                                    color = WarningAmber,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                TextButton(
                                    onClick = { viewModel.confirmAllPendingFields() },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    modifier = Modifier.height(26.dp)
                                ) {
                                    Text("Confirm All", fontSize = 11.sp, color = SuccessGreen, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Core Patient Details
            Text(
                text = "Extracted Canonical Fields:",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )

            BacktrackingFieldCard(
                fieldLabel = "Patient Name (Marij ka naam)",
                fieldName = "patientName",
                currentValue = record?.patientName,
                sourceClause = sourceSentences["patientName"],
                isIssue = issuesMap.containsKey("patientName"),
                issueMessage = issuesMap["patientName"]?.message,
                reviewAction = issuesMap["patientName"]?.action ?: ReviewAction.NONE,
                onSaveValue = { viewModel.updateCanonicalField("patientName", it) },
                onConfirmValue = { viewModel.confirmField("patientName") }
            )

            BacktrackingFieldCard(
                fieldLabel = "Age in Years (Umar)",
                fieldName = "ageYears",
                currentValue = record?.ageYears?.toString(),
                sourceClause = sourceSentences["ageYears"],
                isIssue = issuesMap.containsKey("ageYears"),
                issueMessage = issuesMap["ageYears"]?.message,
                reviewAction = issuesMap["ageYears"]?.action ?: ReviewAction.NONE,
                onSaveValue = { viewModel.updateCanonicalField("ageYears", it) },
                onConfirmValue = { viewModel.confirmField("ageYears") }
            )

            if (record?.childAgeMonths != null || showAllOptionalFields || issuesMap.containsKey("childAgeMonths")) {
                BacktrackingFieldCard(
                    fieldLabel = "Child Age (Months / Mahine)",
                    fieldName = "childAgeMonths",
                    currentValue = record?.childAgeMonths?.let { "$it months" },
                    sourceClause = sourceSentences["childAgeMonths"],
                    isIssue = issuesMap.containsKey("childAgeMonths"),
                    issueMessage = issuesMap["childAgeMonths"]?.message,
                    reviewAction = issuesMap["childAgeMonths"]?.action ?: ReviewAction.NONE,
                    onSaveValue = { viewModel.updateCanonicalField("childAgeMonths", it.replace("months", "").trim()) },
                    onConfirmValue = { viewModel.confirmField("childAgeMonths") }
                )
            }

            BacktrackingFieldCard(
                fieldLabel = "Gender (Mahila / Purush)",
                fieldName = "gender",
                currentValue = record?.gender,
                sourceClause = sourceSentences["gender"],
                isIssue = issuesMap.containsKey("gender"),
                issueMessage = issuesMap["gender"]?.message,
                reviewAction = issuesMap["gender"]?.action ?: ReviewAction.NONE,
                onSaveValue = { viewModel.updateCanonicalField("gender", it) },
                onConfirmValue = { viewModel.confirmField("gender") }
            )

            if (record?.mobileNumber != null || showAllOptionalFields || issuesMap.containsKey("mobileNumber")) {
                BacktrackingFieldCard(
                    fieldLabel = "Mobile Number",
                    fieldName = "mobileNumber",
                    currentValue = record?.mobileNumber,
                    sourceClause = sourceSentences["mobileNumber"],
                    isIssue = issuesMap.containsKey("mobileNumber"),
                    issueMessage = issuesMap["mobileNumber"]?.message,
                    reviewAction = issuesMap["mobileNumber"]?.action ?: ReviewAction.NONE,
                    onSaveValue = { viewModel.updateCanonicalField("mobileNumber", it) },
                    onConfirmValue = { viewModel.confirmField("mobileNumber") }
                )
            }

            // Blood Pressure
            val bpDisplay = if (record?.bpSystolic != null && record?.bpDiastolic != null) {
                "${record?.bpSystolic}/${record?.bpDiastolic} mmHg"
            } else null
            val bpIssue = issuesMap["bpSystolic"] ?: issuesMap["bpDiastolic"]

            BacktrackingFieldCard(
                fieldLabel = "Blood Pressure (BP Systolic / Diastolic)",
                fieldName = "bpSystolic",
                currentValue = bpDisplay,
                sourceClause = sourceSentences["bpSystolic"] ?: sourceSentences["bpDiastolic"],
                isIssue = bpIssue != null,
                issueMessage = bpIssue?.message,
                reviewAction = bpIssue?.action ?: ReviewAction.NONE,
                onSaveValue = { input ->
                    val parts = input.replace("mmHg", "").trim().split("/")
                    if (parts.size == 2) {
                        viewModel.updateCanonicalField("bpSystolic", parts[0].trim())
                        viewModel.updateCanonicalField("bpDiastolic", parts[1].trim())
                    }
                },
                onConfirmValue = { viewModel.confirmField("bpSystolic") }
            )

            BacktrackingFieldCard(
                fieldLabel = "Temperature (Bukhar / Tapman)",
                fieldName = "tempF",
                currentValue = record?.tempF?.let { "$it °F" },
                sourceClause = sourceSentences["tempF"],
                isIssue = issuesMap.containsKey("tempF"),
                issueMessage = issuesMap["tempF"]?.message,
                reviewAction = issuesMap["tempF"]?.action ?: ReviewAction.NONE,
                onSaveValue = { input ->
                    val clean = input.replace("°F", "").replace("F", "").trim()
                    viewModel.updateCanonicalField("tempF", clean)
                },
                onConfirmValue = { viewModel.confirmField("tempF") }
            )

            // Newly Configured Vitals & Maternal/Clinical Fields (shown when detected, flagged, or expanded)
            if (record?.pulseRate != null || showAllOptionalFields || issuesMap.containsKey("pulseRate")) {
                BacktrackingFieldCard(
                    fieldLabel = "Pulse Rate (Naadi / bpm)",
                    fieldName = "pulseRate",
                    currentValue = record?.pulseRate?.let { "$it bpm" },
                    sourceClause = sourceSentences["pulseRate"],
                    isIssue = issuesMap.containsKey("pulseRate"),
                    issueMessage = issuesMap["pulseRate"]?.message,
                    reviewAction = issuesMap["pulseRate"]?.action ?: ReviewAction.NONE,
                    onSaveValue = { viewModel.updateCanonicalField("pulseRate", it.replace("bpm", "").trim()) },
                    onConfirmValue = { viewModel.confirmField("pulseRate") }
                )
            }

            if (record?.spO2 != null || showAllOptionalFields || issuesMap.containsKey("spO2")) {
                BacktrackingFieldCard(
                    fieldLabel = "SpO2 Oxygen (%)",
                    fieldName = "spO2",
                    currentValue = record?.spO2?.let { "$it%" },
                    sourceClause = sourceSentences["spO2"],
                    isIssue = issuesMap.containsKey("spO2"),
                    issueMessage = issuesMap["spO2"]?.message,
                    reviewAction = issuesMap["spO2"]?.action ?: ReviewAction.NONE,
                    onSaveValue = { viewModel.updateCanonicalField("spO2", it.replace("%", "").trim()) },
                    onConfirmValue = { viewModel.confirmField("spO2") }
                )
            }

            if (record?.weightKg != null || showAllOptionalFields || issuesMap.containsKey("weightKg")) {
                BacktrackingFieldCard(
                    fieldLabel = "Weight (Wajan kg)",
                    fieldName = "weightKg",
                    currentValue = record?.weightKg?.let { "$it kg" },
                    sourceClause = sourceSentences["weightKg"],
                    isIssue = issuesMap.containsKey("weightKg"),
                    issueMessage = issuesMap["weightKg"]?.message,
                    reviewAction = issuesMap["weightKg"]?.action ?: ReviewAction.NONE,
                    onSaveValue = { viewModel.updateCanonicalField("weightKg", it.replace("kg", "").trim()) },
                    onConfirmValue = { viewModel.confirmField("weightKg") }
                )
            }

            if (record?.heightCm != null || showAllOptionalFields || issuesMap.containsKey("heightCm")) {
                BacktrackingFieldCard(
                    fieldLabel = "Height (Lambai cm)",
                    fieldName = "heightCm",
                    currentValue = record?.heightCm?.let { "$it cm" },
                    sourceClause = sourceSentences["heightCm"],
                    isIssue = issuesMap.containsKey("heightCm"),
                    issueMessage = issuesMap["heightCm"]?.message,
                    reviewAction = issuesMap["heightCm"]?.action ?: ReviewAction.NONE,
                    onSaveValue = { viewModel.updateCanonicalField("heightCm", it.replace("cm", "").trim()) },
                    onConfirmValue = { viewModel.confirmField("heightCm") }
                )
            }

            if (record?.bloodSugarMgDl != null || showAllOptionalFields || issuesMap.containsKey("bloodSugarMgDl")) {
                BacktrackingFieldCard(
                    fieldLabel = "Blood Sugar (mg/dL)",
                    fieldName = "bloodSugarMgDl",
                    currentValue = record?.bloodSugarMgDl?.let { "$it mg/dL" },
                    sourceClause = sourceSentences["bloodSugarMgDl"],
                    isIssue = issuesMap.containsKey("bloodSugarMgDl"),
                    issueMessage = issuesMap["bloodSugarMgDl"]?.message,
                    reviewAction = issuesMap["bloodSugarMgDl"]?.action ?: ReviewAction.NONE,
                    onSaveValue = { viewModel.updateCanonicalField("bloodSugarMgDl", it.replace("mg/dL", "").trim()) },
                    onConfirmValue = { viewModel.confirmField("bloodSugarMgDl") }
                )
            }

            if (record?.pregnancyStatus != null || showAllOptionalFields || issuesMap.containsKey("pregnancyStatus")) {
                BacktrackingFieldCard(
                    fieldLabel = "Pregnancy Status (Garbhavastha)",
                    fieldName = "pregnancyStatus",
                    currentValue = record?.pregnancyStatus,
                    sourceClause = sourceSentences["pregnancyStatus"],
                    isIssue = issuesMap.containsKey("pregnancyStatus"),
                    issueMessage = issuesMap["pregnancyStatus"]?.message,
                    reviewAction = issuesMap["pregnancyStatus"]?.action ?: ReviewAction.NONE,
                    onSaveValue = { viewModel.updateCanonicalField("pregnancyStatus", it) },
                    onConfirmValue = { viewModel.confirmField("pregnancyStatus") }
                )
            }

            if (record?.immunizationStatus != null || showAllOptionalFields || issuesMap.containsKey("immunizationStatus")) {
                BacktrackingFieldCard(
                    fieldLabel = "Immunization Status (Tikakaran)",
                    fieldName = "immunizationStatus",
                    currentValue = record?.immunizationStatus,
                    sourceClause = sourceSentences["immunizationStatus"],
                    isIssue = issuesMap.containsKey("immunizationStatus"),
                    issueMessage = issuesMap["immunizationStatus"]?.message,
                    reviewAction = issuesMap["immunizationStatus"]?.action ?: ReviewAction.NONE,
                    onSaveValue = { viewModel.updateCanonicalField("immunizationStatus", it) },
                    onConfirmValue = { viewModel.confirmField("immunizationStatus") }
                )
            }

            if (record?.referralHospital != null || showAllOptionalFields || issuesMap.containsKey("referralHospital")) {
                BacktrackingFieldCard(
                    fieldLabel = "Referral Facility (PHC / CHC / Hospital)",
                    fieldName = "referralHospital",
                    currentValue = record?.referralHospital,
                    sourceClause = sourceSentences["referralHospital"],
                    isIssue = issuesMap.containsKey("referralHospital"),
                    issueMessage = issuesMap["referralHospital"]?.message,
                    reviewAction = issuesMap["referralHospital"]?.action ?: ReviewAction.NONE,
                    onSaveValue = { viewModel.updateCanonicalField("referralHospital", it) },
                    onConfirmValue = { viewModel.confirmField("referralHospital") }
                )
            }

            if (record?.address != null || showAllOptionalFields) {
                BacktrackingFieldCard(
                    fieldLabel = "Address / Village (Gaon / Pata)",
                    fieldName = "address",
                    currentValue = record?.address,
                    sourceClause = sourceSentences["address"],
                    isIssue = false,
                    issueMessage = null,
                    onSaveValue = { viewModel.updateCanonicalField("address", it) }
                )
            }

            BacktrackingFieldCard(
                fieldLabel = "Visit Date (Tarikh)",
                fieldName = "visitDate",
                currentValue = record?.visitDate,
                sourceClause = sourceSentences["visitDate"],
                isIssue = issuesMap.containsKey("visitDate"),
                issueMessage = issuesMap["visitDate"]?.message,
                reviewAction = issuesMap["visitDate"]?.action ?: ReviewAction.NONE,
                onSaveValue = { viewModel.updateCanonicalField("visitDate", it) },
                onConfirmValue = { viewModel.confirmField("visitDate") }
            )

            if (record?.followUpDate != null || showAllOptionalFields) {
                BacktrackingFieldCard(
                    fieldLabel = "Follow-up Date (Agli Tarikh)",
                    fieldName = "followUpDate",
                    currentValue = record?.followUpDate,
                    sourceClause = sourceSentences["followUpDate"],
                    isIssue = issuesMap.containsKey("followUpDate"),
                    issueMessage = issuesMap["followUpDate"]?.message,
                    reviewAction = issuesMap["followUpDate"]?.action ?: ReviewAction.NONE,
                    onSaveValue = { viewModel.updateCanonicalField("followUpDate", it) },
                    onConfirmValue = { viewModel.confirmField("followUpDate") }
                )
            }

            TextButton(
                onClick = { showAllOptionalFields = !showAllOptionalFields },
                modifier = Modifier.align(Alignment.End)
            ) {
                Text(
                    text = if (showAllOptionalFields) "Hide Empty Optional Fields" else "Show All Additional Form Fields",
                    fontSize = 12.sp,
                    color = PrimaryBlue
                )
            }

            // Symptoms, Medicines & Allergies Card
            val medIssue = issuesMap["medicine"]
            val allergyIssue = issuesMap["allergy"]
            Card(
                shape = RoundedCornerShape(8.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (medIssue != null || allergyIssue != null) Color(0xFFFFF8E1) else Color.White
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Symptoms: ${if (record?.symptoms?.isNotEmpty() == true) record?.symptoms?.joinToString(", ") else "None recorded"}",
                        fontSize = 14.sp
                    )
                    Text(
                        text = "Medicines: ${if (record?.medicines?.isNotEmpty() == true) record?.medicines?.joinToString(", ") else "None recorded"}",
                        fontSize = 14.sp,
                        color = if (record?.medicines?.isNotEmpty() == true) Color(0xFFC2185B) else Color.DarkGray
                    )
                    if (medIssue != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = medIssue.message,
                                fontSize = 11.sp,
                                color = WarningAmber,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { viewModel.confirmField("medicine") }) {
                                Icon(Icons.Default.Check, contentDescription = "Confirm Medicine", tint = SuccessGreen, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Confirm", fontSize = 12.sp, color = SuccessGreen, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (record?.allergies?.isNotEmpty() == true) {
                        Text(
                            text = "Allergies: ${record?.allergies?.joinToString(", ")}",
                            fontSize = 14.sp,
                            color = ErrorRed
                        )
                    }
                    if (allergyIssue != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = allergyIssue.message,
                                fontSize = 11.sp,
                                color = WarningAmber,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { viewModel.confirmField("allergy") }) {
                                Icon(Icons.Default.Check, contentDescription = "Confirm Allergy", tint = SuccessGreen, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Confirm", fontSize = 12.sp, color = SuccessGreen, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (!record?.notes.isNullOrBlank()) {
                        Text(
                            text = "Notes: ${record?.notes}",
                            fontSize = 13.sp,
                            color = Color.DarkGray
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Target Forms to Fill Selection
            Text(
                text = "Target Forms to Fill:",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )

            allProfiles.forEach { profile ->
                val isInstalled = remember(profile.targetPackage) {
                    if (profile.targetPackage == context.packageName) true
                    else try {
                        context.packageManager.getPackageInfo(profile.targetPackage, 0)
                        true
                    } catch (_: Exception) {
                        false
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = profile.formTitle, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(text = "Package: ${profile.targetPackage}", fontSize = 11.sp, color = Color.Gray)
                            if (!isInstalled) {
                                Text(
                                    text = "Not installed on device - install APK to enable",
                                    fontSize = 11.sp,
                                    color = ErrorRed,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        Checkbox(
                            checked = selectedProfiles.contains(profile.profileId),
                            enabled = isInstalled,
                            onCheckedChange = { checked ->
                                selectedProfiles = if (checked) {
                                    selectedProfiles + profile.profileId
                                } else {
                                    selectedProfiles - profile.profileId
                                }
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            val canProceed = validationRes?.isValid == true && selectedProfiles.isNotEmpty()

            Button(
                onClick = {
                    viewModel.confirmAndFillAll(selectedProfiles.toList())
                    onNavigateToReport()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                enabled = canProceed,
                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(Icons.Default.Send, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Fill and save all (${selectedProfiles.size} forms)",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (validationRes?.isValid == false) {
                Text(
                    text = "Please resolve ASK BACK / fatal validation issues above before approving fill.",
                    color = ErrorRed,
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        }
    }
}
