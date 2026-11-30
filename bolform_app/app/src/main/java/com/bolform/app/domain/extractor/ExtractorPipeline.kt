package com.bolform.app.domain.extractor

import com.bolform.app.data.model.CanonicalRecord
import com.bolform.app.data.model.SlotCandidate
import com.google.gson.Gson
import java.time.LocalDate

data class ExtractionOutput(
    val canonicalRecord: CanonicalRecord,
    val candidates: List<SlotCandidate>,
    val sourceSentencesJson: String,
    val extractionMs: Long
)

/**
 * Deterministic 5-stage Extractor pipeline:
 * 1. Normalise (Devanagari, Roman, Hinglish numbers 0-100+ to digits, decimals, units)
 * 2. Split & Correct (clauses + offsets + correction/ask-back/confirmation/negation classification)
 * 3. Extract (±N-token window around anchors + name vs clinical/form field disambiguation)
 * 4. Resolve Dates (relative dates against referenceDate into ISO-8601)
 * 5. Match Choices (Levenshtein + Jaro-Winkler + phonetic)
 */
class ExtractorPipeline(private val gson: Gson = Gson()) {

    fun execute(
        transcript: String,
        referenceDate: LocalDate = LocalDate.now(),
        defaultHouseholdId: String? = null
    ): ExtractionOutput {
        val startTime = System.currentTimeMillis()

        // Stage 1 & 2: Normalize and Split into classified clauses
        val clauses = ClauseSplitter.split(transcript)

        // Stage 3: Extract slot candidates
        val extractedCandidates = SlotExtractor.extract(clauses).toMutableList()

        // Stage 4: Resolve dates
        val dateCandidates = DateResolver.resolveDate(clauses, referenceDate)
        for (dc in dateCandidates) {
            extractedCandidates.removeAll { it.fieldName == dc.fieldName }
            extractedCandidates.add(dc)
        }

        // Build sourceSentences mapping for backtracking
        val sourceSentenceMap = mutableMapOf<String, String>()
        for (cand in extractedCandidates) {
            sourceSentenceMap[cand.fieldName] = cand.sourceClause
        }

        // Construct canonical record
        var patientName: String? = null
        var ageYears: Int? = null
        var childAgeMonths: Int? = null
        var gender: String? = null
        var mobileNumber: String? = null
        var bpSystolic: Int? = null
        var bpDiastolic: Int? = null
        var visitDate: String? = null
        var tempF: Double? = null
        var pulseRate: Int? = null
        var spO2: Int? = null
        var weightKg: Double? = null
        var heightCm: Double? = null
        var bloodSugarMgDl: Int? = null
        val symptoms = mutableListOf<String>()
        val medicines = mutableListOf<String>()
        val allergies = mutableListOf<String>()
        var pregnancyStatus: String? = null
        var immunizationStatus: String? = null
        var referralHospital: String? = null
        var householdId: String? = defaultHouseholdId
        var address: String? = null
        var followUpDate: String? = null
        var notes: String? = null

        for (c in extractedCandidates) {
            when (c.fieldName) {
                "patientName" -> patientName = c.normalizedValue as? String
                "ageYears" -> ageYears = c.normalizedValue as? Int
                "childAgeMonths" -> childAgeMonths = c.normalizedValue as? Int
                "gender" -> gender = c.normalizedValue as? String
                "mobileNumber" -> mobileNumber = c.normalizedValue as? String
                "bpSystolic" -> bpSystolic = c.normalizedValue as? Int
                "bpDiastolic" -> bpDiastolic = c.normalizedValue as? Int
                "visitDate" -> visitDate = c.normalizedValue as? String
                "tempF" -> tempF = c.normalizedValue as? Double
                "pulseRate" -> pulseRate = c.normalizedValue as? Int
                "spO2" -> spO2 = c.normalizedValue as? Int
                "weightKg" -> weightKg = c.normalizedValue as? Double
                "heightCm" -> heightCm = c.normalizedValue as? Double
                "bloodSugarMgDl" -> bloodSugarMgDl = c.normalizedValue as? Int
                "symptom" -> (c.normalizedValue as? String)?.let { if (it !in symptoms) symptoms.add(it) }
                "medicine" -> (c.normalizedValue as? String)?.let { if (it !in medicines) medicines.add(it) }
                "allergy" -> (c.normalizedValue as? String)?.let { if (it !in allergies) allergies.add(it) }
                "pregnancyStatus" -> pregnancyStatus = c.normalizedValue as? String
                "immunizationStatus" -> immunizationStatus = c.normalizedValue as? String
                "referralHospital" -> referralHospital = c.normalizedValue as? String
                "householdId" -> (c.normalizedValue as? String)?.let { householdId = it }
                "address" -> address = c.normalizedValue as? String
                "followUpDate" -> followUpDate = c.normalizedValue as? String
                "notes" -> notes = c.normalizedValue as? String
            }
        }

        val canonicalRecord = CanonicalRecord(
            patientName = patientName,
            ageYears = ageYears,
            childAgeMonths = childAgeMonths,
            gender = gender,
            mobileNumber = mobileNumber,
            bpSystolic = bpSystolic,
            bpDiastolic = bpDiastolic,
            visitDate = visitDate ?: referenceDate.toString(),
            tempF = tempF,
            pulseRate = pulseRate,
            spO2 = spO2,
            weightKg = weightKg,
            heightCm = heightCm,
            bloodSugarMgDl = bloodSugarMgDl,
            symptoms = symptoms,
            medicines = medicines,
            allergies = allergies,
            pregnancyStatus = pregnancyStatus,
            immunizationStatus = immunizationStatus,
            referralHospital = referralHospital,
            householdId = householdId ?: "HH-${System.currentTimeMillis() % 10000}",
            address = address,
            followUpDate = followUpDate,
            notes = notes
        )

        val duration = System.currentTimeMillis() - startTime

        return ExtractionOutput(
            canonicalRecord = canonicalRecord,
            candidates = extractedCandidates,
            sourceSentencesJson = gson.toJson(sourceSentenceMap),
            extractionMs = duration
        )
    }
}
