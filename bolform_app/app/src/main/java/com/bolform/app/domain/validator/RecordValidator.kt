package com.bolform.app.domain.validator

import com.bolform.app.data.model.CanonicalRecord
import com.bolform.app.data.model.ReviewAction
import com.bolform.app.data.model.SlotCandidate
import com.bolform.app.data.model.ValidationIssue
import com.bolform.app.data.model.ValidationResult

/**
 * Validates extracted records against required fields, types, physiological bounds,
 * and phrase-driven ASK_BACK vs CONFIRM intents.
 */
object RecordValidator {

    fun validate(
        record: CanonicalRecord,
        sourceSentenceMap: Map<String, String> = emptyMap(),
        candidates: List<SlotCandidate> = emptyList()
    ): ValidationResult {
        val issues = mutableListOf<ValidationIssue>()

        fun isFieldConfirmed(vararg fieldNames: String): Boolean {
            return candidates.any { it.fieldName in fieldNames && it.wasExplicitlyConfirmed }
        }

        // 1. Required fields (fatal -> ASK_BACK)
        if (record.patientName.isNullOrBlank()) {
            issues.add(
                ValidationIssue(
                    fieldName = "patientName",
                    message = "Patient name is missing. Please ask for the patient's name.",
                    isFatal = true,
                    sourceSentence = sourceSentenceMap["patientName"],
                    action = ReviewAction.ASK_BACK
                )
            )
        }

        if (record.ageYears == null && record.childAgeMonths == null) {
            issues.add(
                ValidationIssue(
                    fieldName = "ageYears",
                    message = "Patient age is missing. Please ask for age in years (or months for infants).",
                    isFatal = true,
                    sourceSentence = sourceSentenceMap["ageYears"],
                    action = ReviewAction.ASK_BACK
                )
            )
        } else if (record.ageYears != null && record.ageYears !in 0..125) {
            issues.add(
                ValidationIssue(
                    fieldName = "ageYears",
                    message = "Age ${record.ageYears} is outside physiological human limit (0-125).",
                    isFatal = true,
                    sourceSentence = sourceSentenceMap["ageYears"],
                    action = ReviewAction.ASK_BACK
                )
            )
        }

        if (record.visitDate.isNullOrBlank()) {
            issues.add(
                ValidationIssue(
                    fieldName = "visitDate",
                    message = "Visit date is required.",
                    isFatal = true,
                    sourceSentence = sourceSentenceMap["visitDate"],
                    action = ReviewAction.ASK_BACK
                )
            )
        }

        // 2. Cross-field Blood Pressure validation
        val sys = record.bpSystolic
        val dia = record.bpDiastolic

        if (sys != null && dia != null) {
            if (sys <= dia) {
                issues.add(
                    ValidationIssue(
                        fieldName = "bpSystolic",
                        message = "Systolic BP ($sys) must be strictly greater than Diastolic BP ($dia). Re-check with patient.",
                        isFatal = true,
                        sourceSentence = sourceSentenceMap["bpSystolic"],
                        action = ReviewAction.ASK_BACK
                    )
                )
            } else {
                if (sys < 70 || sys > 250) {
                    issues.add(
                        ValidationIssue(
                            fieldName = "bpSystolic",
                            message = "Extreme Systolic BP ($sys mmHg) detected. Please re-check reading.",
                            isFatal = false,
                            sourceSentence = sourceSentenceMap["bpSystolic"],
                            action = ReviewAction.ASK_BACK
                        )
                    )
                } else if ((sys >= 140 || dia >= 90) && !isFieldConfirmed("bpSystolic", "bpDiastolic")) {
                    issues.add(
                        ValidationIssue(
                            fieldName = "bpSystolic",
                            message = "High BP ($sys/$dia mmHg). Flagged for hypertension confirmation/follow-up.",
                            isFatal = false,
                            sourceSentence = sourceSentenceMap["bpSystolic"] ?: sourceSentenceMap["bpDiastolic"],
                            action = ReviewAction.CONFIRM
                        )
                    )
                }

                if (dia < 40 || dia > 150) {
                    issues.add(
                        ValidationIssue(
                            fieldName = "bpDiastolic",
                            message = "Extreme Diastolic BP ($dia mmHg) detected. Please re-check reading.",
                            isFatal = false,
                            sourceSentence = sourceSentenceMap["bpDiastolic"],
                            action = ReviewAction.ASK_BACK
                        )
                    )
                }
            }
        } else if (sys != null && dia == null) {
            issues.add(
                ValidationIssue(
                    fieldName = "bpDiastolic",
                    message = "Systolic BP recorded without Diastolic BP. Ask for full BP reading.",
                    isFatal = false,
                    sourceSentence = sourceSentenceMap["bpSystolic"],
                    action = ReviewAction.ASK_BACK
                )
            )
        } else if (sys == null && dia != null) {
            issues.add(
                ValidationIssue(
                    fieldName = "bpSystolic",
                    message = "Diastolic BP recorded without Systolic BP. Ask for full BP reading.",
                    isFatal = false,
                    sourceSentence = sourceSentenceMap["bpDiastolic"],
                    action = ReviewAction.ASK_BACK
                )
            )
        }

        // 3. Temperature validation
        record.tempF?.let { temp ->
            when {
                temp < 94.0 || temp > 108.0 -> {
                    issues.add(
                        ValidationIssue(
                            fieldName = "tempF",
                            message = "Temperature $temp °F is outside survivable range (94-108 °F). Re-measure.",
                            isFatal = true,
                            sourceSentence = sourceSentenceMap["tempF"],
                            action = ReviewAction.ASK_BACK
                        )
                    )
                }
                temp > 100.4 && !isFieldConfirmed("tempF") -> {
                    issues.add(
                        ValidationIssue(
                            fieldName = "tempF",
                            message = "High fever ($temp °F) detected. Confirm antipyretic care.",
                            isFatal = false,
                            sourceSentence = sourceSentenceMap["tempF"],
                            action = ReviewAction.CONFIRM
                        )
                    )
                }
            }
        }

        // 4. Additional vital & demographic validations
        record.mobileNumber?.let { phone ->
            if (!Regex("^[6-9]\\d{9}$").matches(phone)) {
                issues.add(
                    ValidationIssue(
                        fieldName = "mobileNumber",
                        message = "Mobile number '$phone' is not a valid 10-digit Indian mobile number.",
                        isFatal = false,
                        sourceSentence = sourceSentenceMap["mobileNumber"],
                        action = ReviewAction.ASK_BACK
                    )
                )
            }
        }

        record.spO2?.let { spo2 ->
            when {
                spo2 < 50 || spo2 > 100 -> issues.add(
                    ValidationIssue(
                        fieldName = "spO2",
                        message = "SpO2 ($spo2%) is outside valid sensor range (50-100%). Re-check oximeter.",
                        isFatal = true,
                        sourceSentence = sourceSentenceMap["spO2"],
                        action = ReviewAction.ASK_BACK
                    )
                )
                spo2 < 92 && !isFieldConfirmed("spO2") -> issues.add(
                    ValidationIssue(
                        fieldName = "spO2",
                        message = "Low oxygen saturation (SpO2 $spo2%). Confirm urgent referral.",
                        isFatal = false,
                        sourceSentence = sourceSentenceMap["spO2"],
                        action = ReviewAction.CONFIRM
                    )
                )
            }
        }

        record.pulseRate?.let { pulse ->
            when {
                pulse < 30 || pulse > 230 -> issues.add(
                    ValidationIssue(
                        fieldName = "pulseRate",
                        message = "Pulse ($pulse bpm) is outside valid physiological range (30-230).",
                        isFatal = true,
                        sourceSentence = sourceSentenceMap["pulseRate"],
                        action = ReviewAction.ASK_BACK
                    )
                )
                (pulse < 50 || pulse > 110) && !isFieldConfirmed("pulseRate") -> issues.add(
                    ValidationIssue(
                        fieldName = "pulseRate",
                        message = "Unusual pulse rate ($pulse bpm). Please confirm reading.",
                        isFatal = false,
                        sourceSentence = sourceSentenceMap["pulseRate"],
                        action = ReviewAction.CONFIRM
                    )
                )
            }
        }

        record.bloodSugarMgDl?.let { sugar ->
            when {
                sugar < 25 || sugar > 650 -> issues.add(
                    ValidationIssue(
                        fieldName = "bloodSugarMgDl",
                        message = "Blood sugar ($sugar mg/dL) is outside valid glucometer range.",
                        isFatal = true,
                        sourceSentence = sourceSentenceMap["bloodSugarMgDl"],
                        action = ReviewAction.ASK_BACK
                    )
                )
                (sugar < 70 || sugar >= 200) && !isFieldConfirmed("bloodSugarMgDl") -> issues.add(
                    ValidationIssue(
                        fieldName = "bloodSugarMgDl",
                        message = "Abnormal blood sugar ($sugar mg/dL). Confirm diabetes/hypoglycemia care.",
                        isFatal = false,
                        sourceSentence = sourceSentenceMap["bloodSugarMgDl"],
                        action = ReviewAction.CONFIRM
                    )
                )
            }
        }

        // 5. Medicines confirmation (Safety critical - grouped as 1 item, cleared once confirmed)
        if (record.medicines.isNotEmpty() && !isFieldConfirmed("medicine")) {
            issues.add(
                ValidationIssue(
                    fieldName = "medicine",
                    message = "Prescribed medicine(s) '${record.medicines.joinToString(", ")}' require health worker confirmation.",
                    isFatal = false,
                    sourceSentence = sourceSentenceMap["medicine"],
                    action = ReviewAction.CONFIRM
                )
            )
        }

        // 6. Phrase-driven ASK_BACK and CONFIRM intents from Extractor candidates
        for (cand in candidates) {
            if (cand.fieldName == "medicine") continue // already handled above
            val normalizedKey = if (cand.fieldName == "bpDiastolic") "bpSystolic" else cand.fieldName
            val alreadyFlagged = issues.any {
                it.fieldName == cand.fieldName || (normalizedKey == "bpSystolic" && it.fieldName == "bpSystolic")
            }
            if (alreadyFlagged) continue

            when (cand.reviewAction) {
                ReviewAction.ASK_BACK -> {
                    issues.add(
                        ValidationIssue(
                            fieldName = cand.fieldName,
                            message = cand.reasonForConfirmation
                                ?: "Unclear or uncertain value for ${cand.fieldName}. Please ask patient again.",
                            isFatal = false,
                            sourceSentence = cand.sourceClause,
                            action = ReviewAction.ASK_BACK
                        )
                    )
                }
                ReviewAction.CONFIRM -> {
                    issues.add(
                        ValidationIssue(
                            fieldName = cand.fieldName,
                            message = cand.reasonForConfirmation
                                ?: "Value for ${cand.fieldName} needs worker confirmation.",
                            isFatal = false,
                            sourceSentence = cand.sourceClause,
                            action = ReviewAction.CONFIRM
                        )
                    )
                }
                ReviewAction.NONE -> Unit
            }
        }

        val hasFatal = issues.any { it.isFatal }
        return ValidationResult(isValid = !hasFatal, issues = issues)
    }
}
