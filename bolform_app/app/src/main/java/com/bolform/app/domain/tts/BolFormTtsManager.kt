package com.bolform.app.domain.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import com.bolform.app.data.model.CanonicalRecord
import com.bolform.app.data.model.ReviewAction
import com.bolform.app.data.model.ValidationResult
import java.util.Locale

/**
 * Manages on-device TextToSpeech read-back using fixed Hindi (hi-IN) or English (en-IN)
 * structured templates. Never reads raw Romanized Hinglish directly.
 */
class BolFormTtsManager(
    context: Context,
    private val onInitComplete: ((Boolean) -> Unit)? = null
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var isReady = false
    private var currentLanguage = Locale("hi", "IN") // Default to Hindi
    private var pendingSpeech: Pair<String, Boolean>? = null

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            setBestAvailableLanguage(currentLanguage)
            isReady = true
            onInitComplete?.invoke(true)
            pendingSpeech?.let { (text, useHindi) ->
                pendingSpeech = null
                speakInternal(text, useHindi)
            }
        } else {
            isReady = false
            onInitComplete?.invoke(false)
        }
    }

    private fun setBestAvailableLanguage(preferred: Locale) {
        val result = tts?.setLanguage(preferred)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            val fallback = Locale("en", "IN")
            currentLanguage = fallback
            tts?.setLanguage(fallback)
        }
    }

    fun speakRecord(record: CanonicalRecord, useHindi: Boolean = true) {
        val textToSpeak = if (useHindi) {
            buildHindiTemplate(record)
        } else {
            buildEnglishTemplate(record)
        }
        speakInternal(textToSpeak, useHindi)
    }

    /**
     * Automatically spoken when "Extract & Review" is pressed:
     * asks for confirmation and highlights any ASK_BACK / missing fields.
     */
    fun speakConfirmationPrompt(
        record: CanonicalRecord,
        validationResult: ValidationResult,
        useHindi: Boolean = true
    ) {
        val askBackFields = validationResult.issues
            .filter { it.action == ReviewAction.ASK_BACK || it.isFatal }
            .map { it.fieldName }
            .distinct()

        val confirmFields = validationResult.issues
            .filter { it.action == ReviewAction.CONFIRM && !it.isFatal }
            .map { it.fieldName }
            .distinct()

        val text = if (useHindi) {
            val quick = buildHindiQuickSummary(record)
            when {
                askBackFields.isNotEmpty() ->
                    "$quick कृपया ${askBackFields.joinToString(", ")} की जांच करें।"
                confirmFields.isNotEmpty() ->
                    "$quick कृपया ${confirmFields.size} आइटम कन्फर्म करें। क्या यह सही है?"
                else ->
                    "$quick क्या मैं फॉर्म भर दूं?"
            }
        } else {
            val quick = buildEnglishQuickSummary(record)
            when {
                askBackFields.isNotEmpty() ->
                    "$quick Please check ${askBackFields.joinToString(", ")}."
                confirmFields.isNotEmpty() ->
                    "$quick Please confirm ${confirmFields.size} item(s). Is this right?"
                else ->
                    "$quick Should I fill the forms?"
            }
        }
        speakInternal(text, useHindi)
    }

    /**
     * Automatically spoken once all ASK_BACK / CONFIRM items are resolved:
     * short re-read of key details and asks for confirmation to proceed.
     */
    fun speakFinalProceedPrompt(
        record: CanonicalRecord,
        formCount: Int,
        useHindi: Boolean = true
    ) {
        val text = if (useHindi) {
            "सब कन्फर्म हो गया। ${buildHindiQuickSummary(record)} क्या अब $formCount फॉर्म भर दूं? हाँ बोलें या दबाएं।"
        } else {
            "All confirmed. ${buildEnglishQuickSummary(record)} Fill $formCount forms now? Say yes or tap fill."
        }
        speakInternal(text, useHindi)
    }

    private fun buildHindiQuickSummary(record: CanonicalRecord): String {
        val parts = mutableListOf<String>()
        record.patientName?.let { parts.add("नाम $it") }
        record.ageYears?.let { parts.add("उम्र $it") }
        if (record.bpSystolic != null && record.bpDiastolic != null) {
            parts.add("बीपी ${record.bpSystolic} बटा ${record.bpDiastolic}")
        }
        record.tempF?.let { parts.add("बुखार $it") }
        if (record.medicines.isNotEmpty()) {
            parts.add("दवा ${record.medicines.joinToString(", ")}")
        }
        return if (parts.isEmpty()) "" else parts.joinToString(", ") + "।"
    }

    private fun buildEnglishQuickSummary(record: CanonicalRecord): String {
        val parts = mutableListOf<String>()
        record.patientName?.let { parts.add("Name $it") }
        record.ageYears?.let { parts.add("age $it") }
        if (record.bpSystolic != null && record.bpDiastolic != null) {
            parts.add("BP ${record.bpSystolic} over ${record.bpDiastolic}")
        }
        record.tempF?.let { parts.add("temp $it") }
        if (record.medicines.isNotEmpty()) {
            parts.add("medicines ${record.medicines.joinToString(", ")}")
        }
        return if (parts.isEmpty()) "" else parts.joinToString(", ") + "."
    }

    /**
     * Automatically spoken once all forms are filled, saved, and confirmed:
     * reads out the entire confirmed record details.
     */
    fun speakFullSavedReport(
        record: CanonicalRecord,
        savedFormsCount: Int,
        useHindi: Boolean = true
    ) {
        val text = if (useHindi) {
            val parts = mutableListOf(
                "सभी $savedFormsCount फॉर्म सफलतापूर्वक भरकर सेव और कन्फर्म कर दिए गए हैं। पूरा विवरण इस प्रकार है:"
            )
            parts.addAll(buildHindiFullParts(record))
            parts.joinToString(" ")
        } else {
            val parts = mutableListOf(
                "All $savedFormsCount forms have been filled, saved, and confirmed. Here are the complete details:"
            )
            parts.addAll(buildEnglishFullParts(record))
            parts.joinToString(" ")
        }
        speakInternal(text, useHindi)
    }

    private fun speakInternal(text: String, useHindi: Boolean) {
        val targetLocale = if (useHindi) Locale("hi", "IN") else Locale("en", "IN")
        if (!isReady || tts == null) {
            pendingSpeech = text to useHindi
            return
        }
        currentLanguage = targetLocale
        setBestAvailableLanguage(targetLocale)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "bolform_tts_${System.currentTimeMillis()}")
    }

    fun stop() {
        pendingSpeech = null
        tts?.stop()
    }

    fun shutdown() {
        pendingSpeech = null
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    private fun buildHindiTemplate(record: CanonicalRecord): String {
        val parts = buildHindiSummaryParts(record).toMutableList()
        parts.add("कृपया पुष्टि करें।")
        return parts.joinToString(" ")
    }

    private fun buildEnglishTemplate(record: CanonicalRecord): String {
        val parts = buildEnglishSummaryParts(record).toMutableList()
        parts.add("Please confirm to proceed.")
        return parts.joinToString(" ")
    }

    private fun buildHindiSummaryParts(record: CanonicalRecord): List<String> {
        val parts = mutableListOf<String>()
        record.patientName?.let { parts.add("मरीज का नाम $it है।") }
        record.ageYears?.let { parts.add("उम्र $it वर्ष है।") }
        record.childAgeMonths?.let { parts.add("शिशु की उम्र $it महीने है।") }
        if (record.bpSystolic != null && record.bpDiastolic != null) {
            parts.add("रक्तचाप ${record.bpSystolic} बटा ${record.bpDiastolic} है।")
        }
        record.tempF?.let { parts.add("तापमान $it डिग्री फेरनहाइट है।") }
        record.pulseRate?.let { parts.add("नाड़ी दर $it प्रति मिनट है।") }
        record.spO2?.let { parts.add("ऑक्सीजन स्तर $it प्रतिशत है।") }
        record.weightKg?.let { parts.add("वजन $it किलो है।") }
        record.bloodSugarMgDl?.let { parts.add("शुगर $it है।") }
        record.pregnancyStatus?.let { parts.add("गर्भावस्था स्थिति: $it।") }
        if (record.symptoms.isNotEmpty()) {
            parts.add("लक्षण हैं: ${record.symptoms.joinToString(", ")}।")
        }
        if (record.medicines.isNotEmpty()) {
            parts.add("दवाइयाँ: ${record.medicines.joinToString(", ")}।")
        }
        record.referralHospital?.let { parts.add("रेफर केंद्र: $it।") }
        return parts
    }

    private fun buildHindiFullParts(record: CanonicalRecord): List<String> {
        val parts = buildHindiSummaryParts(record).toMutableList()
        record.gender?.let { parts.add("लिंग: $it।") }
        record.mobileNumber?.let { parts.add("मोबाइल नंबर: $it।") }
        record.heightCm?.let { parts.add("लंबाई $it सेंटीमीटर।") }
        record.immunizationStatus?.let { parts.add("टीकाकरण स्थिति: $it।") }
        if (record.allergies.isNotEmpty()) {
            parts.add("एलर्जी: ${record.allergies.joinToString(", ")}।")
        }
        record.householdId?.let { parts.add("परिवार आईडी: $it।") }
        record.address?.let { parts.add("पता: $it।") }
        record.visitDate?.let { parts.add("विजिट की तारीख: $it।") }
        record.followUpDate?.let { parts.add("अगली फॉलोअप तारीख: $it।") }
        record.notes?.let { parts.add("टिप्पणी: $it।") }
        return parts
    }

    private fun buildEnglishSummaryParts(record: CanonicalRecord): List<String> {
        val parts = mutableListOf<String>()
        record.patientName?.let { parts.add("Patient name is $it.") }
        record.ageYears?.let { parts.add("Age is $it years.") }
        record.childAgeMonths?.let { parts.add("Child age is $it months.") }
        if (record.bpSystolic != null && record.bpDiastolic != null) {
            parts.add("Blood pressure is ${record.bpSystolic} over ${record.bpDiastolic}.")
        }
        record.tempF?.let { parts.add("Temperature is $it degrees Fahrenheit.") }
        record.pulseRate?.let { parts.add("Pulse rate is $it per minute.") }
        record.spO2?.let { parts.add("Oxygen saturation is $it percent.") }
        record.weightKg?.let { parts.add("Weight is $it kilograms.") }
        record.bloodSugarMgDl?.let { parts.add("Blood sugar is $it milligrams per deciliter.") }
        record.pregnancyStatus?.let { parts.add("Pregnancy status is $it.") }
        if (record.symptoms.isNotEmpty()) {
            parts.add("Symptoms include: ${record.symptoms.joinToString(", ")}.")
        }
        if (record.medicines.isNotEmpty()) {
            parts.add("Medicines: ${record.medicines.joinToString(", ")}.")
        }
        record.referralHospital?.let { parts.add("Referred to $it.") }
        return parts
    }

    private fun buildEnglishFullParts(record: CanonicalRecord): List<String> {
        val parts = buildEnglishSummaryParts(record).toMutableList()
        record.gender?.let { parts.add("Gender: $it.") }
        record.mobileNumber?.let { parts.add("Mobile number: $it.") }
        record.heightCm?.let { parts.add("Height: $it centimeters.") }
        record.immunizationStatus?.let { parts.add("Immunization status: $it.") }
        if (record.allergies.isNotEmpty()) {
            parts.add("Allergies: ${record.allergies.joinToString(", ")}.")
        }
        record.householdId?.let { parts.add("Household ID: $it.") }
        record.address?.let { parts.add("Address: $it.") }
        record.visitDate?.let { parts.add("Visit date: $it.") }
        record.followUpDate?.let { parts.add("Follow-up date: $it.") }
        record.notes?.let { parts.add("Notes: $it.") }
        return parts
    }
}
