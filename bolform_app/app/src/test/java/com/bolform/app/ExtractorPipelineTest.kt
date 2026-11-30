package com.bolform.app

import com.bolform.app.data.model.ReviewAction
import com.bolform.app.domain.extractor.ChoiceMatcher
import com.bolform.app.domain.extractor.ClauseIntent
import com.bolform.app.domain.extractor.ClauseSplitter
import com.bolform.app.domain.extractor.ExtractorPipeline
import com.bolform.app.domain.extractor.HinglishNormalizer
import com.bolform.app.domain.validator.RecordValidator
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class ExtractorPipelineTest {

    private lateinit var pipeline: ExtractorPipeline
    private val fixedDate = LocalDate.of(2026, 11, 26)

    @Before
    fun setUp() {
        pipeline = ExtractorPipeline()
    }

    // 1. Standard visit dictation
    @Test
    fun test01_standardHinglishVisit() {
        val transcript = "Marij Sunita Devi, umar 45 saal, BP 120/80, bukhar 101.4 F, sar dard aur khasi hai."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Sunita Devi", r.patientName)
        assertEquals(45, r.ageYears)
        assertEquals(120, r.bpSystolic)
        assertEquals(80, r.bpDiastolic)
        assertEquals(101.4, r.tempF ?: 0.0, 0.01)
        assertTrue(r.symptoms.contains("Headache"))
        assertTrue(r.symptoms.contains("Cough"))
    }

    // 2. Self-correction on BP ("140/90 nahi actually 120/80")
    @Test
    fun test02_bpSelfCorrection() {
        val transcript = "Marij Rajesh Kumar, BP 140/90 nahi actually 120/80 hai."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals(120, r.bpSystolic)
        assertEquals(80, r.bpDiastolic)
        val sysCand = output.candidates.find { it.fieldName == "bpSystolic" }
        assertNotNull(sysCand)
        assertTrue(sysCand?.wasCorrected == true)
        assertEquals(ReviewAction.CONFIRM, sysCand?.reviewAction)
    }

    // 3. Self-correction on Age ("umar 45 saal nahi sorry 52 saal")
    @Test
    fun test03_ageSelfCorrection() {
        val transcript = "Patient Anita, umar 45 saal nahi sorry 52 saal hai, mahila."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Anita", r.patientName)
        assertEquals(52, r.ageYears)
        assertEquals("Female", r.gender)
    }

    // 4. Number words in Devanagari script
    @Test
    fun test04_devanagariNumberWords() {
        val transcript = "marij ka naam Ramu, umar पच्चीस saal, bukhar सौ F."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Ramu", r.patientName)
        assertEquals(25, r.ageYears)
        assertEquals(100.0, r.tempF ?: 0.0, 0.01)
    }

    // 5. Number words in Hinglish ("ek sau bees bata assi")
    @Test
    fun test05_hinglishNumberWordsForBp() {
        val transcript = "Marij Suresh, BP ek sau bees bata assi, umar chalis saal."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals(120, r.bpSystolic)
        assertEquals(80, r.bpDiastolic)
        assertEquals(40, r.ageYears)
    }

    // 6. Relative date "aaj"
    @Test
    fun test06_relativeDateAaj() {
        val transcript = "Marij Gita, aaj check kiya BP 110/70."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("2026-11-26", r.visitDate)
    }

    // 7. Relative date "kal" past context keeps visitDate fixed to today and records symptomStartDate
    @Test
    fun test07_relativeDateKalPast() {
        val transcript = "Marij Manoj, umar 30 saal, kal se ulti aur dast ho raha hai."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("2026-11-26", r.visitDate)
        val startCand = output.candidates.find { it.fieldName == "symptomStartDate" }
        assertEquals("2026-11-25", startCand?.normalizedValue)
        assertTrue(r.symptoms.contains("Vomiting"))
        assertTrue(r.symptoms.contains("Diarrhea"))
    }

    // 8. Relative date "kal" future follow up
    @Test
    fun test08_relativeDateKalFuture() {
        val transcript = "Marij Rekha, BP 130/80, kal follow up ke liye aana."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("2026-11-27", r.followUpDate)
    }

    // 9. N din pehle date resolution ("teen din pehle")
    @Test
    fun test09_relativeDateDaysAgo() {
        val transcript = "Marij Priyanka, umar 22 saal, teen din pehle se bukhar hai."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val cands = output.candidates

        val startDateCand = cands.find { it.fieldName == "symptomStartDate" }
        assertNotNull(startDateCand)
        assertEquals("2026-11-23", startDateCand?.normalizedValue)
    }

    // 10. Fuzzy choice matching (Levenshtein + phonetic)
    @Test
    fun test10_choiceMatcher() {
        val options = listOf("Female", "Male", "Other")
        val match1 = ChoiceMatcher.matchChoice("mahila", options)
        val match2 = ChoiceMatcher.matchChoice("Femal", options)
        assertTrue(match2.score > 0.8)
        assertEquals("Female", match2.matchedOption)
    }

    // 11. Cross-field physiological error: Systolic <= Diastolic
    @Test
    fun test11_systolicLessThanDiastolicValidation() {
        val transcript = "Marij Mohan, BP 80/120 hai, umar 40."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val valResult = RecordValidator.validate(output.canonicalRecord, candidates = output.candidates)

        assertFalse("Systolic <= Diastolic must be invalid", valResult.isValid)
        assertTrue(valResult.issues.any { it.fieldName == "bpSystolic" && it.isFatal })
    }

    // 12. Physiological warning: High blood pressure
    @Test
    fun test12_highBpWarning() {
        val transcript = "Marij Sohan, umar 60 saal, BP 175/105 hai."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val valResult = RecordValidator.validate(output.canonicalRecord, candidates = output.candidates)

        assertTrue("Valid format but has warnings", valResult.isValid)
        assertTrue(valResult.issues.any { it.fieldName == "bpSystolic" && !it.isFatal })
    }

    // 13. Extreme temperature error (> 108 F)
    @Test
    fun test13_extremeTemperatureError() {
        val transcript = "Marij Vikram, umar 35, bukhar 112 F."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val valResult = RecordValidator.validate(output.canonicalRecord, candidates = output.candidates)

        assertFalse("Extreme temperature must be invalid", valResult.isValid)
        assertTrue(valResult.issues.any { it.fieldName == "tempF" && it.isFatal })
    }

    // 14. Medicine safety confirmation
    @Test
    fun test14_medicineConfirmationRequired() {
        val transcript = "Marij Pooja, umar 28, paracetamol aur metformin diya."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertTrue(r.medicines.contains("Paracetamol"))
        assertTrue(r.medicines.contains("Metformin"))

        val medCands = output.candidates.filter { it.fieldName == "medicine" }
        assertTrue(medCands.all { it.needsUserConfirmation })
    }

    // 15. Compound hundred numbers ("ek sau assi")
    @Test
    fun test15_compoundHundred() {
        val normalized = HinglishNormalizer.normalize("BP ek sau assi / nabbe")
        assertTrue(normalized.contains("180/90"))
    }

    // 16. "Parso" relative date keeps visitDate fixed to today and records symptomStartDate
    @Test
    fun test16_relativeDateParso() {
        val transcript = "Marij Deepak, umar 42, parso se chakkar aa raha hai."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("2026-11-26", r.visitDate)
        val startCand = output.candidates.find { it.fieldName == "symptomStartDate" }
        assertEquals("2026-11-24", startCand?.normalizedValue)
        assertTrue(r.symptoms.contains("Dizziness"))
    }

    // 17. Devanagari numerals (२८ वर्ष)
    @Test
    fun test17_devanagariNumerals() {
        val transcript = "marij Suman, umar २८ saal, BP 120/80."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals(28, r.ageYears)
        assertEquals(120, r.bpSystolic)
    }

    // 18. Missing required patientName
    @Test
    fun test18_missingRequiredField() {
        val transcript = "Umar 50 saal, BP 130/80, bukhar 99 F."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val valResult = RecordValidator.validate(output.canonicalRecord, candidates = output.candidates)

        assertFalse("Missing name must be invalid", valResult.isValid)
        assertTrue(valResult.issues.any { it.fieldName == "patientName" && it.isFatal })
    }

    // 19. Multiple symptoms extraction
    @Test
    fun test19_multipleSymptoms() {
        val transcript = "Marij Neha, umar 19 saal, sardi, khasi, bukhar aur sir dard hai."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertTrue(r.symptoms.contains("Cold"))
        assertTrue(r.symptoms.contains("Cough"))
        assertTrue(r.symptoms.contains("Fever"))
        assertTrue(r.symptoms.contains("Headache"))
    }

    // 20. Household ID extraction
    @Test
    fun test20_householdIdExtraction() {
        val transcript = "Ghar no HH-502, marij Vinod, umar 48 saal, BP 120/80."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("HH-502", r.householdId)
        assertEquals("Vinod", r.patientName)
        assertEquals(48, r.ageYears)
    }

    // 21. Real Wispr Flow Devanagari Hindi dictation
    @Test
    fun test21_realWisprFlowDevanagariDictation() {
        val transcript = "रोगी का नाम: अंशिका शर्मा। BP: 140/80। समस्या: दिल की। दवाई: paracetamol।"
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("अंशिका शर्मा", r.patientName)
        assertEquals(140, r.bpSystolic)
        assertEquals(80, r.bpDiastolic)
        assertTrue(r.symptoms.isNotEmpty())
        assertTrue(r.medicines.contains("Paracetamol"))
    }

    // 22. Name disambiguation: Ensure medical terms and numbers are NEVER extracted as patient names
    @Test
    fun test22_nameDisambiguationAgainstMedicalTerms() {
        val transcript = "Marij ka naam Sunita Devi. Paracetamol 500mg diya, bukhar 100 F, BP 120/80."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Sunita Devi", r.patientName)
        assertNotEquals("Paracetamol", r.patientName)
        assertNotEquals("Bukhar", r.patientName)
    }

    // 23. STT mishearing "Manish ka naam Sunita Devi" (User image test case)
    @Test
    fun test23_misheardPrefixKaNaam() {
        val transcript = "Manish ka naam Sunita Devi, umar 45 saal, BP 120/80."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Sunita Devi", r.patientName)
        assertEquals(45, r.ageYears)
    }

    // 24. Retraction without replacement -> ASK_BACK
    @Test
    fun test24_retractionWithoutReplacementAskBack() {
        val transcript = "Marij Rajesh, BP 140/90. Are nahi, BP galat bol diya."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val bpCand = output.candidates.find { it.fieldName == "bpSystolic" }

        assertNotNull(bpCand)
        assertEquals(ReviewAction.ASK_BACK, bpCand?.reviewAction)
        assertNull("Retracted BP value should be cleared", bpCand?.normalizedValue)
    }

    // 25. Uncertainty marker ("umar pata nahi") -> ASK_BACK
    @Test
    fun test25_uncertaintyPataNahiAskBack() {
        val transcript = "Marij Ramesh, umar pata nahi, BP 130/80."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val ageCand = output.candidates.find { it.fieldName == "ageYears" }

        assertNotNull(ageCand)
        assertEquals(ReviewAction.ASK_BACK, ageCand?.reviewAction)
    }

    // 26. Approximation qualifier ("lagbhag 45 saal") -> CONFIRM
    @Test
    fun test26_approximateQualifierConfirm() {
        val transcript = "Marij Anita, umar lagbhag 45 saal, BP 120/80."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val ageCand = output.candidates.find { it.fieldName == "ageYears" }

        assertEquals(45, output.canonicalRecord.ageYears)
        assertEquals(ReviewAction.CONFIRM, ageCand?.reviewAction)
    }

    // 27. Explicit confirmation marker ("BP 130/80 pakka hai") -> CONFIRMED / ReviewAction.NONE
    @Test
    fun test27_explicitConfirmationMarker() {
        val transcript = "Marij Sohan, umar 50 saal, BP 130/80 bilkul sahi hai."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val bpCand = output.candidates.find { it.fieldName == "bpSystolic" }

        assertEquals(130, output.canonicalRecord.bpSystolic)
        assertTrue(bpCand?.wasExplicitlyConfirmed == true)
        assertEquals(ReviewAction.NONE, bpCand?.reviewAction)
    }

    // 28. Clinical negation ("koi taklif nahi hai") is NOT a self-correction retraction
    @Test
    fun test28_clinicalSymptomNegation() {
        val transcript = "Marij Rohit, umar 32 saal, BP 120/80, koi taklif nahi hai."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)

        assertEquals("Rohit", output.canonicalRecord.patientName)
        assertEquals(32, output.canonicalRecord.ageYears)
        assertEquals(120, output.canonicalRecord.bpSystolic)
        assertTrue(output.canonicalRecord.symptoms.isEmpty())
    }

    // 29. Newly configured fields: Mobile, Pulse, SpO2, Weight, Sugar, Pregnancy, Referral
    @Test
    fun test29_newlyConfiguredFieldsExtraction() {
        val transcript = "Marij Kavita, umar 26 saal, mahila, garbhvati hai, mobile 9876543210, pulse 82 bpm, oxygen 98%, wajan 55 kg, lambai 158 cm, sugar 110, CHC refer kiya."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Kavita", r.patientName)
        assertEquals(26, r.ageYears)
        assertEquals("Female", r.gender)
        assertEquals("Pregnant", r.pregnancyStatus)
        assertEquals("9876543210", r.mobileNumber)
        assertEquals(82, r.pulseRate)
        assertEquals(98, r.spO2)
        assertEquals(55.0, r.weightKg ?: 0.0, 0.1)
        assertEquals(158.0, r.heightCm ?: 0.0, 0.1)
        assertEquals(110, r.bloodSugarMgDl)
        assertEquals("CHC", r.referralHospital)
    }

    // 30. Infant child age in months
    @Test
    fun test30_childAgeMonths() {
        val transcript = "Bacha Rohan, child age 9 months, tika lag gaya, bukhar 100 F."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Rohan", r.patientName)
        assertEquals(9, r.childAgeMonths)
        assertEquals("Completed", r.immunizationStatus)
        assertEquals(100.0, r.tempF ?: 0.0, 0.1)
    }

    // 31. Inline colon format "name :David age: 17" extracts "David" cleanly without "Age"
    @Test
    fun test31_inlineColonNameAndAge() {
        val transcript = "name :David age: 17"
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("David", r.patientName)
        assertEquals(17, r.ageYears)
        assertEquals("2026-11-26", r.visitDate)
    }

    // 32. Random-order fields (vitals first, name in middle, age last)
    @Test
    fun test32_randomOrderFields() {
        val transcript = "BP 130/85, bukhar 101 F, Sunita Devi, pulse 78, age: 42"
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Sunita Devi", r.patientName)
        assertEquals(42, r.ageYears)
        assertEquals(130, r.bpSystolic)
        assertEquals(85, r.bpDiastolic)
        assertEquals(101.0, r.tempF ?: 0.0, 0.1)
        assertEquals(78, r.pulseRate)
        assertEquals("2026-11-26", r.visitDate)
    }

    // ========== NEW EDGE-CASE TESTS FOR ROBUST EXTRACTION ==========

    // 33. Single long clause with NO delimiters — everything in one breath
    @Test
    fun test33_singleBreathNoDelimiters() {
        val transcript = "Sunita Devi umar 28 saal mahila BP 120/80 bukhar 101 F sar dard khasi paracetamol di"
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Sunita Devi", r.patientName)
        assertEquals(28, r.ageYears)
        assertEquals("Female", r.gender)
        assertEquals(120, r.bpSystolic)
        assertEquals(80, r.bpDiastolic)
        assertEquals(101.0, r.tempF ?: 0.0, 0.1)
        assertTrue(r.symptoms.contains("Headache"))
        assertTrue(r.symptoms.contains("Cough"))
        assertTrue(r.medicines.contains("Paracetamol"))
    }

    // 34. Name sandwiched between vitals (gap-based extraction)
    @Test
    fun test34_nameBetweenVitals() {
        val transcript = "age 45 Ramesh Kumar BP 130/85"
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Ramesh Kumar", r.patientName)
        assertEquals(45, r.ageYears)
        assertEquals(130, r.bpSystolic)
        assertEquals(85, r.bpDiastolic)
    }

    // 35. Narrative style with pronouns and verbs
    @Test
    fun test35_narrativeWithPronouns() {
        val transcript = "aaj maine Sunita Devi ko dekha, unki umar 25 saal hai, BP liya 120/80 aaya."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Sunita Devi", r.patientName)
        assertEquals(25, r.ageYears)
        assertEquals(120, r.bpSystolic)
        assertEquals(80, r.bpDiastolic)
    }

    // 36. Colon format with all fields
    @Test
    fun test36_colonFormatAllFields() {
        val transcript = "patient:Sunita Devi age:28 gender:female bp:120/80 temp:101 F"
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Sunita Devi", r.patientName)
        assertEquals(28, r.ageYears)
        assertEquals("Female", r.gender)
        assertEquals(120, r.bpSystolic)
        assertEquals(80, r.bpDiastolic)
    }

    // 37. Name at end, vitals first (no commas)
    @Test
    fun test37_nameAtEndNoCommas() {
        val transcript = "BP 120/80 bukhar 101 F age 42 Ramesh Singh"
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Ramesh Singh", r.patientName)
        assertEquals(42, r.ageYears)
        assertEquals(120, r.bpSystolic)
        assertEquals(101.0, r.tempF ?: 0.0, 0.1)
    }

    // 38. Full Devanagari with mixed script name
    @Test
    fun test38_devanagariWithMixedScriptName() {
        val transcript = "रोगी का नाम Priya Sharma। उम्र ३२ साल। BP 130/80। बुखार नहीं।"
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Priya Sharma", r.patientName)
        assertEquals(32, r.ageYears)
        assertEquals(130, r.bpSystolic)
    }

    // 39. Multiple corrections in sequence
    @Test
    fun test39_multipleCorrectionChain() {
        val transcript = "Marij Suresh, BP 140/90 nahi 130/85 nahi actually 120/80."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Suresh", r.patientName)
        assertEquals(120, r.bpSystolic)
        assertEquals(80, r.bpDiastolic)
    }

    // 40. Minimal dictation — just name, age with saal, gender, BP
    @Test
    fun test40_minimalDictation() {
        val transcript = "Sunita 25 saal mahila 120/80"
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Sunita", r.patientName)
        assertEquals(25, r.ageYears)
        assertEquals("Female", r.gender)
        assertEquals(120, r.bpSystolic)
        assertEquals(80, r.bpDiastolic)
    }

    // 41. "hai" after every field (conversational style)
    @Test
    fun test41_haiAfterEveryField() {
        val transcript = "naam Sunita Devi hai umar 45 saal hai BP 120/80 hai bukhar 100 F hai."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Sunita Devi", r.patientName)
        assertEquals(45, r.ageYears)
        assertEquals(120, r.bpSystolic)
        assertEquals(100.0, r.tempF ?: 0.0, 0.1)
    }

    // 42. Name with common Indian suffixes (Devi, Bai, Singh, Kumar)
    @Test
    fun test42_nameWithCommonSuffixes() {
        val transcript = "marij Laxmi Bai, umar 65 saal, mahila, BP 150/95."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Laxmi Bai", r.patientName)
        assertEquals(65, r.ageYears)
        assertEquals(150, r.bpSystolic)
    }

    // 43. Symptoms listed before name
    @Test
    fun test43_symptomsBeforeName() {
        val transcript = "bukhar 101 F, sar dard, khasi, naam Priya, umar 22, mahila."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Priya", r.patientName)
        assertEquals(22, r.ageYears)
        assertEquals("Female", r.gender)
        assertEquals(101.0, r.tempF ?: 0.0, 0.1)
        assertTrue(r.symptoms.contains("Headache"))
        assertTrue(r.symptoms.contains("Cough"))
    }

    // 44. Everything random, fields in random order with no commas
    @Test
    fun test44_totallyRandomNoCommas() {
        val transcript = "BP 130/85 bukhar 101 F Sunita Devi umar 45 saal mahila sar dard khasi paracetamol di"
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Sunita Devi", r.patientName)
        assertEquals(45, r.ageYears)
        assertEquals("Female", r.gender)
        assertEquals(130, r.bpSystolic)
        assertEquals(85, r.bpDiastolic)
        assertEquals(101.0, r.tempF ?: 0.0, 0.1)
        assertTrue(r.symptoms.contains("Headache"))
        assertTrue(r.symptoms.contains("Cough"))
        assertTrue(r.medicines.contains("Paracetamol"))
    }

    // 45. Hindi pronoun-heavy narrative
    @Test
    fun test45_hindiPronounNarrative() {
        val transcript = "maine unki jaanch ki, Meera Kumari, umar 30 saal, mahila, BP 110/70, sab normal hai."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Meera Kumari", r.patientName)
        assertEquals(30, r.ageYears)
        assertEquals("Female", r.gender)
        assertEquals(110, r.bpSystolic)
        assertEquals(70, r.bpDiastolic)
    }

    // 46. Three-word name with no anchor in middle of clause
    @Test
    fun test46_threeWordNameMiddle() {
        val transcript = "BP 140/90, Mohd Irfan Khan, umar 55 saal, purush."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Mohd Irfan Khan", r.patientName)
        assertEquals(55, r.ageYears)
        assertEquals("Male", r.gender)
    }

    // 47. Field-first ordering (English style report)
    @Test
    fun test47_fieldFirstEnglishStyle() {
        val transcript = "BP 130/80, temperature 101 F, age 45, name Sunita Devi, female, headache cough."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Sunita Devi", r.patientName)
        assertEquals(45, r.ageYears)
        assertEquals("Female", r.gender)
        assertEquals(130, r.bpSystolic)
        assertEquals(101.0, r.tempF ?: 0.0, 0.1)
        assertTrue(r.symptoms.contains("Headache"))
        assertTrue(r.symptoms.contains("Cough"))
    }

    // 48. Name that could be confused with symptom (but isn't a known symptom)
    @Test
    fun test48_nameNotConfusedWithSymptom() {
        val transcript = "marij Kamla Devi, umar 40 saal, mahila, BP 120/80."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Kamla Devi", r.patientName)
        assertEquals(40, r.ageYears)
    }

    // 49. Medicine name must NOT become patient name
    @Test
    fun test49_medicineNotExtractedAsName() {
        val transcript = "paracetamol diya, naam Rohit, umar 25 saal."
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Rohit", r.patientName)
        assertNotEquals("Paracetamol", r.patientName)
        assertTrue(r.medicines.contains("Paracetamol"))
    }

    // 50. Single word name with all fields in single clause (no commas)
    @Test
    fun test50_singleWordNameAllFieldsOneLine() {
        val transcript = "David age 17 male BP 120/80 fever cough paracetamol"
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("David", r.patientName)
        assertEquals(17, r.ageYears)
        assertEquals("Male", r.gender)
        assertEquals(120, r.bpSystolic)
        assertTrue(r.symptoms.contains("Fever"))
        assertTrue(r.symptoms.contains("Cough"))
        assertTrue(r.medicines.contains("Paracetamol"))
    }

    // 51. Exact Devanagari comma-free Wispr Flow transcript with STT phonetic variations
    @Test
    fun test51_devanagariCommaFreeWisprTranscript() {
        val transcript = "मरीज का नाम रवीश कुमार उमर 60 साल जेंडर ट्रांस बीपी 120 बात 80 टेंपरेचर 101 फारेनहाइट विजिट डेट 28/11/2026"
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("रवीश कुमार", r.patientName)
        assertEquals(60, r.ageYears)
        assertEquals("Other", r.gender)
        assertEquals(120, r.bpSystolic)
        assertEquals(80, r.bpDiastolic)
        assertEquals(101.0, r.tempF ?: 0.0, 0.01)
        assertEquals("2026-11-28", r.visitDate)
    }

    // 54. STT variant जैंडर (Wispr often mishears जेंडर as जैंडर) — all 6 fields must extract
    @Test
    fun test54_sttVariantJainderGender() {
        // Exact Wispr Flow STT output — जैंडर instead of जेंडर, बात instead of slash
        val transcript = "मरीज का नाम रवीश कुमार उमर 60 साल जैंडर ट्रांस बीपी 120 बात 80 टेंपरेचर 101 फारेनहाइट विजिट डेट 28/11/2026"
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("रवीश कुमार", r.patientName)
        assertEquals(60, r.ageYears)
        assertEquals("Other", r.gender) // जैंडर ट्रांस → Other
        assertEquals(120, r.bpSystolic) // बात → /
        assertEquals(80, r.bpDiastolic)
        assertEquals(101.0, r.tempF ?: 0.0, 0.01)
        assertEquals("2026-11-28", r.visitDate)
    }

    
    // 53. Sample 6 with "Notes: patient stable hai" must keep Sunita Devi, never overwrite with Stable
    @Test
    fun test53_notesPatientStableDoesNotOverwriteName() {
        val transcript = "Household ID HH-789, Marij Sunita Devi, umar 28 saal, mahila, mobile 9876543210, BP 120/80, bukhar 101.2 F, pulse 84 bpm, oxygen 98%, lakshan bukhar sar dard khasi, dawai Paracetamol, allergy Penicillin, Notes: patient stable hai"
        val output = pipeline.execute(transcript, referenceDate = fixedDate)
        val r = output.canonicalRecord

        assertEquals("Sunita Devi", r.patientName)
        assertEquals(28, r.ageYears)
        assertEquals("Female", r.gender)
        assertEquals("patient stable hai", r.notes)
    }

    // 52. SpeechSegmentationEngine FSM handles Devanagari and English comma-free speech
    @Test
    fun test52_speechSegmentationEngineDevanagariAndEnglish() {
        val engine = com.bolform.app.domain.stt.SpeechSegmentationEngine()
        val devanagari = engine.segment("मरीज का नाम रवीश कुमार उमर 60 जेंडर ट्रांस बीपी 120/80 टेंपरेचर 101")
        assertEquals("रवीश कुमार", devanagari["मरीज का नाम"])
        assertEquals("60", devanagari["उमर"])
        assertEquals("ट्रांस", devanagari["जेंडर"])
        assertEquals("120/80", devanagari["बीपी"])
        assertEquals("101", devanagari["टेंपरेचर"])
    }
}
