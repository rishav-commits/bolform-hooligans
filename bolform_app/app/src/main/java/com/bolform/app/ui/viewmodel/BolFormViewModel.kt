package com.bolform.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bolform.app.BolFormApp
import com.bolform.app.data.entity.FieldDefinition
import com.bolform.app.data.entity.FillJob
import com.bolform.app.data.entity.FillJobStatus
import com.bolform.app.data.entity.FormProfile
import com.bolform.app.data.entity.Visit
import com.bolform.app.data.entity.WidgetType
import com.bolform.app.data.model.CanonicalRecord
import com.bolform.app.data.model.ReviewAction
import com.bolform.app.data.model.SlotCandidate
import com.bolform.app.data.model.ValidationResult
import com.bolform.app.domain.extractor.ExtractorPipeline
import com.bolform.app.domain.stt.BuiltInSttManager
import com.bolform.app.domain.tts.BolFormTtsManager
import com.bolform.app.domain.validator.RecordValidator
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

class BolFormViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as BolFormApp
    private val db = app.database
    private val queueManager = app.queueManager
    private val visitDao = db.visitDao()
    private val formProfileDao = db.formProfileDao()
    private val fillJobDao = db.fillJobDao()

    private val extractorPipeline = ExtractorPipeline()
    private val ttsManager = BolFormTtsManager(application)
    private var reviewVoiceCallback: ((String) -> Unit)? = null

    // Segmented field map emitted by FSM after user stops speaking
    private val _segmentedFieldMap = MutableStateFlow<Map<String, String>>(emptyMap())
    val segmentedFieldMap: StateFlow<Map<String, String>> = _segmentedFieldMap

    private val sttManager = BuiltInSttManager(
        context = application,
        onFinalTranscript = { spokenText ->
            val reviewCb = reviewVoiceCallback
            if (reviewCb != null) {
                reviewVoiceCallback = null
                reviewCb(spokenText)
            } else {
                val existing = transcript.value.trimEnd()
                val combined = if (existing.isEmpty()) spokenText else "$existing $spokenText"
                onTranscriptChanged(combined)
            }
        },
        onSegmentedFields = { fieldMap ->
            _segmentedFieldMap.value = fieldMap
        }
    )
    private val gson = Gson()

    // Editor mode: true for AppCompatEditText (via AndroidView), false for Compose OutlinedTextField
    val useAppCompatEditor = MutableStateFlow(false)

    // Built-in STT model state (default OFF; works alongside Wispr Flow)
    val builtInSttEnabled = MutableStateFlow(false)
    val sttLanguage = MutableStateFlow("hi-IN") // Supports "hi-IN" (Hindi) and "en-IN" (English)
    val isSttListening: StateFlow<Boolean> = sttManager.isListening
    val sttPartialText: StateFlow<String> = sttManager.partialText
    val sttError: StateFlow<String?> = sttManager.errorMessage
    val isOnDeviceSttSupported: StateFlow<Boolean> = sttManager.isOnDeviceSupported

    // Current Visit ID and draft state
    private val _currentVisitId = MutableStateFlow(UUID.randomUUID().toString())
    val currentVisitId: StateFlow<String> = _currentVisitId

    private val _householdId = MutableStateFlow("HH-401")
    val householdId: StateFlow<String> = _householdId

    val transcript = MutableStateFlow("")

    private val _canonicalRecord = MutableStateFlow<CanonicalRecord?>(null)
    val canonicalRecord: StateFlow<CanonicalRecord?> = _canonicalRecord

    private val _extractedCandidates = MutableStateFlow<List<SlotCandidate>>(emptyList())
    val extractedCandidates: StateFlow<List<SlotCandidate>> = _extractedCandidates

    private val _sourceSentences = MutableStateFlow<Map<String, String>>(emptyMap())
    val sourceSentences: StateFlow<Map<String, String>> = _sourceSentences

    private val _validationResult = MutableStateFlow<ValidationResult?>(null)
    val validationResult: StateFlow<ValidationResult?> = _validationResult

    private val _awaitingFinalProceedConfirmation = MutableStateFlow(false)
    val awaitingFinalProceedConfirmation: StateFlow<Boolean> = _awaitingFinalProceedConfirmation

    private val _reviewVoiceFeedback = MutableStateFlow<String?>(null)
    val reviewVoiceFeedback: StateFlow<String?> = _reviewVoiceFeedback

    private var activeSelectedProfileCount: Int = 2

    // Telemetry timings
    val dictationMs = MutableStateFlow(0L)
    val editMs = MutableStateFlow(0L)
    val validationMs = MutableStateFlow(0L)

    private var dictationStartTime: Long = 0L
    private var autoSaveJob: Job? = null

    // Room Flows
    val allProfiles: StateFlow<List<FormProfile>> = formProfileDao.getAllProfiles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allJobs: StateFlow<List<FillJob>> = fillJobDao.getAllJobs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allVisits: StateFlow<List<Visit>> = visitDao.getAllVisits()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var lastSpokenBatchTimestamp: Long = 0L

    init {
        viewModelScope.launch {
            queueManager.lastCompletedBatch.collect { batch ->
                if (batch != null && batch.second > lastSpokenBatchTimestamp) {
                    lastSpokenBatchTimestamp = batch.second
                    val visitId = batch.first
                    val visit = visitDao.getVisitById(visitId)
                    val record = visit?.canonicalValuesJson?.let {
                        try { gson.fromJson(it, CanonicalRecord::class.java) } catch (_: Exception) { null }
                    } ?: _canonicalRecord.value
                    val savedCount = allJobs.value.count { it.visitId == visitId && it.status == FillJobStatus.SAVED }
                    if (record != null && savedCount > 0) {
                        val useHindi = sttLanguage.value == "hi-IN"
                        ttsManager.speakFullSavedReport(record, savedCount, useHindi)
                    }
                }
            }
        }
    }

    fun onTranscriptChanged(newText: String) {
        if (dictationStartTime == 0L) {
            dictationStartTime = System.currentTimeMillis()
        }
        transcript.value = newText

        // Auto-save draft debounced (500ms)
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(500)
            val currentMs = System.currentTimeMillis() - dictationStartTime
            dictationMs.value = currentMs
            saveDraftVisit()
        }
    }

    private suspend fun saveDraftVisit() {
        val visit = Visit(
            visitId = _currentVisitId.value,
            householdId = _canonicalRecord.value?.householdId ?: _householdId.value,
            transcript = transcript.value,
            canonicalValuesJson = gson.toJson(_canonicalRecord.value ?: CanonicalRecord()),
            sourceSentencesJson = gson.toJson(_sourceSentences.value),
            dictationMs = dictationMs.value,
            editMs = editMs.value,
            validationMs = validationMs.value
        )
        visitDao.insertOrUpdate(visit)
    }

    fun extractAndValidate() {
        viewModelScope.launch {
            val vStartTime = System.currentTimeMillis()

            val output = extractorPipeline.execute(
                transcript = transcript.value,
                defaultHouseholdId = _householdId.value
            )

            _canonicalRecord.value = output.canonicalRecord
            _extractedCandidates.value = output.candidates
            output.canonicalRecord.householdId?.let { _householdId.value = it }

            val sourceMap: Map<String, String> = try {
                val mapType = object : TypeToken<Map<String, String>>() {}.type
                gson.fromJson(output.sourceSentencesJson, mapType) ?: emptyMap()
            } catch (_: Exception) {
                emptyMap()
            }
            _sourceSentences.value = sourceMap

            val valRes = RecordValidator.validate(output.canonicalRecord, sourceMap, output.candidates)
            _validationResult.value = valRes
            _reviewVoiceFeedback.value = null

            val hasPending = !valRes.isValid || valRes.issues.any {
                it.action == ReviewAction.ASK_BACK || it.action == ReviewAction.CONFIRM
            }
            _awaitingFinalProceedConfirmation.value = !hasPending

            validationMs.value = System.currentTimeMillis() - vStartTime
            saveDraftVisit()

            // Automatically ask for confirmation via on-device TTS when Extract & Review is pressed
            val useHindi = sttLanguage.value == "hi-IN"
            if (hasPending) {
                ttsManager.speakConfirmationPrompt(output.canonicalRecord, valRes, useHindi)
            } else {
                ttsManager.speakFinalProceedPrompt(output.canonicalRecord, activeSelectedProfileCount, useHindi)
            }
        }
    }

    /**
     * Backtracking field update: Health worker edits or re-enters a field after review.
     */
    fun updateCanonicalField(fieldName: String, newValue: Any?) {
        val current = _canonicalRecord.value ?: CanonicalRecord()
        val strVal = (newValue as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val updated = when (fieldName) {
            "patientName" -> current.copy(patientName = strVal)
            "ageYears" -> current.copy(ageYears = strVal?.toIntOrNull() ?: (newValue as? Int))
            "childAgeMonths" -> current.copy(childAgeMonths = strVal?.toIntOrNull() ?: (newValue as? Int))
            "gender" -> current.copy(gender = strVal)
            "mobileNumber" -> current.copy(mobileNumber = strVal)
            "bpSystolic" -> current.copy(bpSystolic = strVal?.toIntOrNull() ?: (newValue as? Int))
            "bpDiastolic" -> current.copy(bpDiastolic = strVal?.toIntOrNull() ?: (newValue as? Int))
            "tempF" -> current.copy(tempF = strVal?.toDoubleOrNull() ?: (newValue as? Double))
            "pulseRate" -> current.copy(pulseRate = strVal?.toIntOrNull() ?: (newValue as? Int))
            "spO2" -> current.copy(spO2 = strVal?.toIntOrNull() ?: (newValue as? Int))
            "weightKg" -> current.copy(weightKg = strVal?.toDoubleOrNull() ?: (newValue as? Double))
            "heightCm" -> current.copy(heightCm = strVal?.toDoubleOrNull() ?: (newValue as? Double))
            "bloodSugarMgDl" -> current.copy(bloodSugarMgDl = strVal?.toIntOrNull() ?: (newValue as? Int))
            "pregnancyStatus" -> current.copy(pregnancyStatus = strVal)
            "immunizationStatus" -> current.copy(immunizationStatus = strVal)
            "referralHospital" -> current.copy(referralHospital = strVal)
            "householdId" -> current.copy(householdId = strVal)
            "address" -> current.copy(address = strVal)
            "visitDate" -> current.copy(visitDate = strVal)
            "followUpDate" -> current.copy(followUpDate = strVal)
            "notes" -> current.copy(notes = strVal)
            else -> current
        }
        _canonicalRecord.value = updated

        // Mark field candidate as worker-confirmed after manual edit
        markFieldConfirmedInCandidates(fieldName)

        val valRes = RecordValidator.validate(updated, _sourceSentences.value, _extractedCandidates.value)
        _validationResult.value = valRes
        checkAndTriggerFinalProceedReadback(updated, valRes)
        viewModelScope.launch {
            saveDraftVisit()
        }
    }

    fun setSelectedProfileCount(count: Int) {
        if (count > 0) activeSelectedProfileCount = count
    }

    /**
     * One-tap worker confirmation for a field flagged with ReviewAction.CONFIRM.
     */
    fun confirmField(fieldName: String) {
        markFieldConfirmedInCandidates(fieldName)
        val record = _canonicalRecord.value ?: return
        val valRes = RecordValidator.validate(record, _sourceSentences.value, _extractedCandidates.value)
        _validationResult.value = valRes
        checkAndTriggerFinalProceedReadback(record, valRes)
        viewModelScope.launch {
            saveDraftVisit()
        }
    }

    /**
     * Confirms all pending CONFIRM-level issues (e.g. via voice "haan sahi hai").
     */
    fun confirmAllPendingFields() {
        val currentIssues = _validationResult.value?.issues.orEmpty()
        val confirmFields = currentIssues
            .filter { it.action == ReviewAction.CONFIRM && !it.isFatal }
            .map { it.fieldName }
            .distinct()
        for (f in confirmFields) {
            markFieldConfirmedInCandidates(f)
        }
        val record = _canonicalRecord.value ?: return
        val valRes = RecordValidator.validate(record, _sourceSentences.value, _extractedCandidates.value)
        _validationResult.value = valRes
        checkAndTriggerFinalProceedReadback(record, valRes)
        viewModelScope.launch {
            saveDraftVisit()
        }
    }

    private fun checkAndTriggerFinalProceedReadback(record: CanonicalRecord, valRes: ValidationResult) {
        val hasPending = !valRes.isValid || valRes.issues.any {
            it.action == ReviewAction.ASK_BACK || it.action == ReviewAction.CONFIRM
        }
        if (!hasPending && !_awaitingFinalProceedConfirmation.value) {
            _awaitingFinalProceedConfirmation.value = true
            val useHindi = sttLanguage.value == "hi-IN"
            ttsManager.speakFinalProceedPrompt(record, activeSelectedProfileCount, useHindi)
        } else if (hasPending) {
            _awaitingFinalProceedConfirmation.value = false
        }
    }

    fun startReviewVoiceListening(
        selectedProfileIds: List<String>,
        onProceedToFill: () -> Unit
    ) {
        ttsManager.stop()
        reviewVoiceCallback = { spoken ->
            processReviewVoiceInput(spoken, selectedProfileIds, onProceedToFill)
        }
        sttManager.startListening(languageTag = sttLanguage.value, preferOnDevice = true, continuous = false)
    }

    fun processReviewVoiceInput(
        spokenText: String,
        selectedProfileIds: List<String>,
        onProceedToFill: () -> Unit
    ) {
        val trimmed = spokenText.trim()
        if (trimmed.isEmpty()) return
        val lower = trimmed.lowercase()

        val negativeWords = listOf(
            "nahi", "nahin", "no", "nope", "not", "mat", "ruko", "wait", "stop", "cancel",
            "galat", "wrong", "नहीं", "मत", "रुको", "गलत"
        )
        val hasNegative = negativeWords.any { w ->
            Regex("(?i)(?:^|\\s|[,.;:!?])${Regex.escape(w)}(?=$|\\s|[,.;:!?])").containsMatchIn(lower)
        }

        val proceedWords = listOf(
            "fill", "save", "proceed", "submit", "bhar do", "bhardo", "bharo", "save karo",
            "kar do", "kardo", "aage badho", "chalo", "go ahead", "done",
            "फॉर्म भरो", "सेव करो", "आगे बढ़ो", "भर दो", "कर दो", "चलो"
        )
        val confirmWords = listOf(
            "haan", "ha", "han", "ji haan", "ji ha", "ji", "yes", "yeah", "yea", "yep", "yup", "ya",
            "ok", "okay", "kk", "k", "sure", "alright", "fine", "good", "right", "correct",
            "sahi", "theek", "thik", "pakka", "bilkul", "confirm", "confirmed", "achha", "accha",
            "hmm", "hm", "sab sahi",
            "हाँ", "हां", "जी हाँ", "जी", "ठीक", "सही", "पक्का", "कन्फर्म", "अच्छा", "बिल्कुल"
        )

        val wantsProceed = !hasNegative && proceedWords.any { w ->
            Regex("(?i)(?:^|\\s|[,.;:!?])${Regex.escape(w)}(?=$|\\s|[,.;:!?])").containsMatchIn(lower)
        }
        val wantsConfirm = !hasNegative && confirmWords.any { w ->
            Regex("(?i)(?:^|\\s|[,.;:!?])${Regex.escape(w)}(?=$|\\s|[,.;:!?])").containsMatchIn(lower)
        }

        val currentVal = _validationResult.value
        val hasAskBack = currentVal?.issues?.any { it.action == ReviewAction.ASK_BACK || it.isFatal } == true
        val hasConfirmOnly = currentVal?.issues?.any { it.action == ReviewAction.CONFIRM } == true

        // 1. If explicit proceed command and record is valid & confirmed (or confirming now)
        if (wantsProceed && !hasAskBack && selectedProfileIds.isNotEmpty()) {
            if (hasConfirmOnly) confirmAllPendingFields()
            _reviewVoiceFeedback.value = "Confirmed via voice: \"$trimmed\". Starting form fill..."
            _awaitingFinalProceedConfirmation.value = false
            confirmAndFillAll(selectedProfileIds)
            onProceedToFill()
            return
        }

        // 2. If awaiting final proceed confirmation and user says "haan" / "yes" / "confirm"
        if (_awaitingFinalProceedConfirmation.value && wantsConfirm && !hasAskBack && !hasConfirmOnly && selectedProfileIds.isNotEmpty()) {
            _reviewVoiceFeedback.value = "Final confirmation received: \"$trimmed\". Filling forms..."
            _awaitingFinalProceedConfirmation.value = false
            confirmAndFillAll(selectedProfileIds)
            onProceedToFill()
            return
        }

        // 3. Try extracting field updates from the spoken text (e.g. "BP 120/80", "umar 45")
        val extracted = extractorPipeline.execute(trimmed, defaultHouseholdId = _householdId.value)
        val updatedFields = mutableListOf<String>()
        var record = _canonicalRecord.value ?: CanonicalRecord()

        for (cand in extracted.candidates) {
            if (cand.fieldName == "visitDate") continue
            when (cand.fieldName) {
                "patientName" -> (cand.normalizedValue as? String)?.let { record = record.copy(patientName = it); updatedFields.add("patientName") }
                "ageYears" -> (cand.normalizedValue as? Int)?.let { record = record.copy(ageYears = it); updatedFields.add("ageYears") }
                "childAgeMonths" -> (cand.normalizedValue as? Int)?.let { record = record.copy(childAgeMonths = it); updatedFields.add("childAgeMonths") }
                "gender" -> (cand.normalizedValue as? String)?.let { record = record.copy(gender = it); updatedFields.add("gender") }
                "mobileNumber" -> (cand.normalizedValue as? String)?.let { record = record.copy(mobileNumber = it); updatedFields.add("mobileNumber") }
                "bpSystolic" -> (cand.normalizedValue as? Int)?.let { record = record.copy(bpSystolic = it); updatedFields.add("bpSystolic") }
                "bpDiastolic" -> (cand.normalizedValue as? Int)?.let { record = record.copy(bpDiastolic = it); updatedFields.add("bpDiastolic") }
                "tempF" -> (cand.normalizedValue as? Double)?.let { record = record.copy(tempF = it); updatedFields.add("tempF") }
                "pulseRate" -> (cand.normalizedValue as? Int)?.let { record = record.copy(pulseRate = it); updatedFields.add("pulseRate") }
                "spO2" -> (cand.normalizedValue as? Int)?.let { record = record.copy(spO2 = it); updatedFields.add("spO2") }
                "weightKg" -> (cand.normalizedValue as? Double)?.let { record = record.copy(weightKg = it); updatedFields.add("weightKg") }
                "heightCm" -> (cand.normalizedValue as? Double)?.let { record = record.copy(heightCm = it); updatedFields.add("heightCm") }
                "bloodSugarMgDl" -> (cand.normalizedValue as? Int)?.let { record = record.copy(bloodSugarMgDl = it); updatedFields.add("bloodSugarMgDl") }
                "pregnancyStatus" -> (cand.normalizedValue as? String)?.let { record = record.copy(pregnancyStatus = it); updatedFields.add("pregnancyStatus") }
                "immunizationStatus" -> (cand.normalizedValue as? String)?.let { record = record.copy(immunizationStatus = it); updatedFields.add("immunizationStatus") }
                "referralHospital" -> (cand.normalizedValue as? String)?.let { record = record.copy(referralHospital = it); updatedFields.add("referralHospital") }
                "medicine" -> (cand.normalizedValue as? String)?.let {
                    if (it !in record.medicines) record = record.copy(medicines = record.medicines + it)
                    updatedFields.add("medicine")
                }
            }
        }

        if (updatedFields.isNotEmpty()) {
            _canonicalRecord.value = record
            for (f in updatedFields.distinct()) {
                markFieldConfirmedInCandidates(f)
            }
            val newVal = RecordValidator.validate(record, _sourceSentences.value, _extractedCandidates.value)
            _validationResult.value = newVal
            _reviewVoiceFeedback.value = "Updated ${updatedFields.distinct().joinToString(", ")} from voice: \"$trimmed\""
            checkAndTriggerFinalProceedReadback(record, newVal)
            viewModelScope.launch { saveDraftVisit() }
            return
        }

        // 4. Otherwise, if user said a confirmation phrase ("haan", "theek hai", "confirm"), confirm all pending CONFIRM items
        if (wantsConfirm) {
            if (hasConfirmOnly) {
                confirmAllPendingFields()
                _reviewVoiceFeedback.value = "Confirmed flagged fields via voice: \"$trimmed\""
            } else if (hasAskBack) {
                _reviewVoiceFeedback.value = "Missing/unclear fields still need values before proceeding."
            }
        } else {
            _reviewVoiceFeedback.value = "Heard \"$trimmed\" — say 'haan' to confirm, speak a field (e.g. 'BP 120/80'), or say 'proceed'."
        }
    }

    private fun markFieldConfirmedInCandidates(fieldName: String) {
        val targetFields = if (fieldName == "bpSystolic" || fieldName == "bpDiastolic") {
            setOf("bpSystolic", "bpDiastolic")
        } else {
            setOf(fieldName)
        }
        val current = _extractedCandidates.value.toMutableList()
        var foundAny = false
        for (i in current.indices) {
            if (current[i].fieldName in targetFields) {
                foundAny = true
                current[i] = current[i].copy(
                    reviewAction = ReviewAction.NONE,
                    needsUserConfirmation = false,
                    wasExplicitlyConfirmed = true,
                    reasonForConfirmation = null
                )
            }
        }
        if (!foundAny) {
            current.add(
                SlotCandidate(
                    fieldName = fieldName,
                    rawValue = "confirmed",
                    normalizedValue = "confirmed",
                    sourceClause = "Worker confirmed",
                    startIndex = 0,
                    endIndex = 0,
                    confidence = 1.0,
                    needsUserConfirmation = false,
                    reviewAction = ReviewAction.NONE,
                    wasExplicitlyConfirmed = true
                )
            )
        }
        _extractedCandidates.value = current
    }

    /**
     * Next Person (Same Household) action:
     * Starts a new Visit carrying over household-level fields (householdId, address, visitDate)
     * while clearing person-level fields.
     */
    fun startNextPersonSameHousehold() {
        viewModelScope.launch {
            val previousDate = _canonicalRecord.value?.visitDate
            val previousAddress = _canonicalRecord.value?.address
            val currentHh = _canonicalRecord.value?.householdId ?: _householdId.value
            _householdId.value = currentHh
            _currentVisitId.value = UUID.randomUUID().toString()
            transcript.value = ""
            _canonicalRecord.value = CanonicalRecord(
                householdId = currentHh,
                address = previousAddress,
                visitDate = previousDate
            )
            _extractedCandidates.value = emptyList()
            _sourceSentences.value = emptyMap()
            _validationResult.value = null
            dictationStartTime = 0L
            dictationMs.value = 0L
            editMs.value = 0L
            validationMs.value = 0L

            saveDraftVisit()
        }
    }

    fun speakRecord(useHindi: Boolean = true) {
        val record = _canonicalRecord.value ?: return
        ttsManager.speakRecord(record, useHindi)
    }

    fun speakFullSavedReport(useHindi: Boolean = sttLanguage.value == "hi-IN") {
        val record = _canonicalRecord.value ?: return
        val savedCount = allJobs.value.count { it.visitId == _currentVisitId.value && it.status == FillJobStatus.SAVED }
            .coerceAtLeast(1)
        ttsManager.speakFullSavedReport(record, savedCount, useHindi)
    }

    fun stopTts() {
        ttsManager.stop()
    }

    fun confirmAndFillAll(selectedProfileIds: List<String>) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val visit = visitDao.getVisitById(_currentVisitId.value)?.copy(
                confirmedAt = now,
                canonicalValuesJson = gson.toJson(_canonicalRecord.value ?: CanonicalRecord())
            ) ?: Visit(
                visitId = _currentVisitId.value,
                householdId = _canonicalRecord.value?.householdId ?: _householdId.value,
                transcript = transcript.value,
                canonicalValuesJson = gson.toJson(_canonicalRecord.value ?: CanonicalRecord()),
                sourceSentencesJson = gson.toJson(_sourceSentences.value),
                confirmedAt = now
            )
            visitDao.insertOrUpdate(visit)

            // Supersede any old pending jobs from previous visits so ONLY fresh current-form data is filled
            fillJobDao.supersedeOldPendingJobs(visit.visitId, now)

            val jobsToInsert = selectedProfileIds.map { profileId ->
                FillJob(
                    jobId = UUID.randomUUID().toString(),
                    visitId = visit.visitId,
                    profileId = profileId,
                    status = FillJobStatus.CONFIRMED,
                    updatedAt = now
                )
            }
            fillJobDao.insertAll(jobsToInsert)

            // Pass the FSM-segmented field map (if any) to QueueManager before starting
            if (_segmentedFieldMap.value.isNotEmpty()) {
                queueManager.setSegmentedFieldMap(_segmentedFieldMap.value)
            }
            queueManager.startProcessingQueue()
        }
    }

    fun toggleBuiltInStt(enabled: Boolean) {
        builtInSttEnabled.value = enabled
        if (!enabled) {
            sttManager.stopListening()
            sttManager.clearError()
        }
    }

    fun setSttLanguage(languageTag: String) {
        sttLanguage.value = languageTag
        sttManager.clearError()
    }

    fun startBuiltInStt() {
        if (!builtInSttEnabled.value) return
        sttManager.startListening(languageTag = sttLanguage.value, preferOnDevice = true)
    }

    fun stopBuiltInStt() {
        sttManager.stopListening()
    }

    fun linkPortal(targetPackage: String, formTitle: String, versionCode: Long) {
        val pkg = targetPackage.trim()
        val title = formTitle.trim().ifEmpty { pkg }
        if (pkg.isEmpty()) return

        val defaultFields = listOf(
            FieldDefinition("fld_hh", "Household ID", "householdId", WidgetType.TEXT, required = false),
            FieldDefinition("fld_name", "Patient Name", "patientName", WidgetType.TEXT, required = true),
            FieldDefinition("fld_age", "Age (Years)", "ageYears", WidgetType.NUMBER, required = true),
            FieldDefinition("fld_gender", "Gender", "gender", WidgetType.DROPDOWN, required = false, options = listOf("Female", "Male", "Other")),
            FieldDefinition("fld_mobile", "Mobile Number", "mobileNumber", WidgetType.NUMBER, required = false),
            FieldDefinition("fld_bp_sys", "BP Systolic", "bpSystolic", WidgetType.NUMBER, required = false),
            FieldDefinition("fld_bp_dia", "BP Diastolic", "bpDiastolic", WidgetType.NUMBER, required = false),
            FieldDefinition("fld_temp", "Temperature (F)", "tempF", WidgetType.NUMBER, required = false),
            FieldDefinition("fld_pulse", "Pulse Rate (bpm)", "pulseRate", WidgetType.NUMBER, required = false),
            FieldDefinition("fld_spo2", "SpO2 (%)", "spO2", WidgetType.NUMBER, required = false),
            FieldDefinition("fld_symptoms", "Symptoms", "symptoms", WidgetType.TEXT, required = false),
            FieldDefinition("fld_medicines", "Medicines Given", "medicines", WidgetType.TEXT, required = false),
            FieldDefinition("fld_date", "Visit Date", "visitDate", WidgetType.TEXT, required = true)
        )
        viewModelScope.launch {
            val existing = formProfileDao.getProfileByPackage(pkg)
            val profile = if (existing != null) {
                existing.copy(
                    testedVersionCode = versionCode.coerceAtLeast(1L),
                    formTitle = title
                )
            } else {
                FormProfile(
                    profileId = "custom_${pkg.replace('.', '_')}_${System.currentTimeMillis() % 10000}",
                    targetPackage = pkg,
                    testedVersionCode = versionCode.coerceAtLeast(1L),
                    formTitle = title,
                    fieldsJson = gson.toJson(defaultFields)
                )
            }
            formProfileDao.insertOrUpdate(profile)
        }
    }

    fun unlinkPortal(profileId: String) {
        viewModelScope.launch {
            formProfileDao.deleteById(profileId)
        }
    }

    override fun onCleared() {
        super.onCleared()
        ttsManager.shutdown()
        sttManager.destroy()
    }
}
