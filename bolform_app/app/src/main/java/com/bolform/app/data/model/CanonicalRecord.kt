package com.bolform.app.data.model

import com.google.gson.annotations.SerializedName

/**
 * Classifies how the UI/worker should act on an extracted candidate or validation issue.
 */
enum class ReviewAction {
    /** High confidence, unambiguous, and within safe physiological limits. */
    NONE,
    /** Extracted with uncertainty/approximation/self-correction/safety flag — needs worker confirmation. */
    CONFIRM,
    /** Missing, retracted without replacement, unknown ("pata nahi"), or impossible — must ask back. */
    ASK_BACK
}

/**
 * Standardized canonical record extracted from worker dictation.
 */
data class CanonicalRecord(
    @SerializedName("patientName") val patientName: String? = null,
    @SerializedName("ageYears") val ageYears: Int? = null,
    @SerializedName("childAgeMonths") val childAgeMonths: Int? = null,
    @SerializedName("gender") val gender: String? = null, // "Female", "Male", "Other"
    @SerializedName("mobileNumber") val mobileNumber: String? = null,
    @SerializedName("bpSystolic") val bpSystolic: Int? = null,
    @SerializedName("bpDiastolic") val bpDiastolic: Int? = null,
    @SerializedName("visitDate") val visitDate: String? = null, // ISO-8601 YYYY-MM-DD
    @SerializedName("tempF") val tempF: Double? = null,
    @SerializedName("pulseRate") val pulseRate: Int? = null,
    @SerializedName("spO2") val spO2: Int? = null,
    @SerializedName("weightKg") val weightKg: Double? = null,
    @SerializedName("heightCm") val heightCm: Double? = null,
    @SerializedName("bloodSugarMgDl") val bloodSugarMgDl: Int? = null,
    @SerializedName("symptoms") val symptoms: List<String> = emptyList(),
    @SerializedName("medicines") val medicines: List<String> = emptyList(),
    @SerializedName("allergies") val allergies: List<String> = emptyList(),
    @SerializedName("pregnancyStatus") val pregnancyStatus: String? = null, // "Pregnant", "Not Pregnant", "Lactating"
    @SerializedName("immunizationStatus") val immunizationStatus: String? = null, // "Up to Date", "Due", "Missed", "Completed"
    @SerializedName("referralHospital") val referralHospital: String? = null,
    @SerializedName("householdId") val householdId: String? = null,
    @SerializedName("address") val address: String? = null,
    @SerializedName("followUpDate") val followUpDate: String? = null,
    @SerializedName("notes") val notes: String? = null
)

/**
 * Extracted candidate with confidence score, action intent (CONFIRM vs ASK_BACK), and clause traceability.
 */
data class SlotCandidate(
    val fieldName: String,
    val rawValue: String,
    val normalizedValue: Any?,
    val sourceClause: String,
    val startIndex: Int,
    val endIndex: Int,
    val confidence: Double = 1.0,
    val needsUserConfirmation: Boolean = false,
    val reasonForConfirmation: String? = null,
    val reviewAction: ReviewAction = if (needsUserConfirmation) ReviewAction.CONFIRM else ReviewAction.NONE,
    val wasCorrected: Boolean = false,
    val wasExplicitlyConfirmed: Boolean = false
)

/**
 * Validation warning/error for health or required fields.
 */
data class ValidationIssue(
    val fieldName: String,
    val message: String,
    val isFatal: Boolean,
    val sourceSentence: String? = null,
    val suggestedValue: Any? = null,
    val action: ReviewAction = if (isFatal) ReviewAction.ASK_BACK else ReviewAction.CONFIRM
)

data class ValidationResult(
    val isValid: Boolean,
    val issues: List<ValidationIssue> = emptyList()
)
