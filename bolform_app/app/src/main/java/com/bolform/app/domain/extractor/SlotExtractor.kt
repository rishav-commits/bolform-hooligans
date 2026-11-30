package com.bolform.app.domain.extractor

import com.bolform.app.data.model.ReviewAction
import com.bolform.app.data.model.SlotCandidate

/**
 * Stage 3: Extracts slot values within ±N-token windows around label anchors,
 * differentiates patient names from clinical/form vocabulary, handles negations,
 * and propagates self-correction / ask-back / confirmation intents.
 */
object SlotExtractor {

    val SYMPTOM_PATTERNS: Map<String, List<String>> = mapOf(
        "Fever" to listOf("bukhar", "tez bukhar", "fever", "jwar", "jar", "बुखार", "तेज बुखार", "ज्वर"),
        "Headache" to listOf("sir dard", "sar dard", "matha dard", "headache", "सिर दर्द", "सर दर्द", "माथा दर्द", "सिरदर्द"),
        "Cough" to listOf("khasi", "khaansi", "cough", "sukhi khasi", "balgam", "खांसी", "खाँसी", "सूखी खांसी", "बलगम"),
        "Cold" to listOf("sardi", "cold", "jukham", "zukham", "nazla", "naak behna", "chheenk", "सर्दी", "जुकाम", "जुखाम", "नजला", "नाक बहना"),
        "Sore Throat" to listOf("gale me dard", "gala kharab", "sore throat", "kharaash", "गले में दर्द", "गला खराब", "खराश"),
        "Heart Problem" to listOf("dil ki samasya", "dil ki bimari", "dil ki", "heart problem", "heart", "chest pain", "chhati me dard", "seene me dard", "दिल की समस्या", "दिल की बीमारी", "दिल की", "सीने में दर्द", "छाती में दर्द"),
        "Diarrhea" to listOf("dast", "diarrhea", "loose motion", "pet kharab", "paani jaisa dast", "दस्त", "लूज मोशन", "पेट खराब"),
        "Vomiting" to listOf("ulti", "vomiting", "ji michlana", "matli", "nausea", "उल्टी", "जी मिचलाना", "मतली"),
        "Stomach Pain" to listOf("pet dard", "abdominal pain", "pet me dard", "marod", "acidity", "पेट दर्द", "पेट में दर्द", "मरोड़"),
        "Dizziness" to listOf("chakkar", "dizziness", "giddiness", "vertigo", "sar ghumna", "चक्कर", "सिर घूमना"),
        "Weakness" to listOf("kamzori", "weakness", "thakan", "thakawat", "fatigue", "susti", "कमजोरी", "कमज़ोरी", "थकान", "सुस्ती"),
        "Breathlessness" to listOf("sans lene me taklif", "saans phoolna", "shortness of breath", "dum phoolna", "breathing problem", "asthma", "dama", "सांस", "साँस", "सांस फूलना", "सांस लेने में तकलीफ", "दमा"),
        "Body Pain" to listOf("badan dard", "body pain", "body ache", "shareer me dard", "hath pair dard", "बदन दर्द", "शरीर में दर्द", "हाथ पैर दर्द"),
        "Joint Pain" to listOf("jodon me dard", "ghutno me dard", "joint pain", "arthritis", "gathiya", "जोड़ों में दर्द", "घुटनों में दर्द", "गठिया"),
        "Back Pain" to listOf("kamar dard", "peeth dard", "back pain", "कमर दर्द", "पीठ दर्द"),
        "Skin Rash" to listOf("khujli", "daane", "skin rash", "rash", "chamdi", "itching", "खुजली", "दाने", "चर्म रोग"),
        "Swelling" to listOf("sujan", "soojan", "swelling", "pairon me sujan", "edema", "सूजन", "पैरों में सूजन"),
        "Eye Problem" to listOf("aankh dard", "aankh lal", "eye problem", "dhundhla dikhna", "motiyabind", "आंख दर्द", "आँख लाल", "धुंधला दिखना", "मोतियाबिंद"),
        "Ear Pain" to listOf("kaan dard", "kaan bahna", "ear pain", "कान दर्द", "कान बहना"),
        "Dental Pain" to listOf("daant dard", "toothache", "masudo me sujan", "दांत दर्द", "दाँत दर्द", "मसूड़ों में सूजन"),
        "Urinary Burning" to listOf("peshab me jalan", "burning urination", "urine infection", "पेशाब में जलन"),
        "Anemia" to listOf("khoon ki kami", "anemia", "anaemia", "peelapan", "खून की कमी", "एनीमिया", "पीलापन"),
        "Loss of Appetite" to listOf("bhookh na lagna", "bhukh kam", "loss of appetite", "भूख न लगना", "भूख कम"),
        "Jaundice" to listOf("piliya", "peeliya", "jaundice", "पीलिया"),
        "Chills / Malaria" to listOf("thand lagna", "kampkampi", "malaria", "ठंड लगना", "कंपकंपी", "मलेरिया")
    )

    val MEDICINE_KEYWORDS: List<String> = listOf(
        "paracetamol", "pcm", "dolo", "crocin", "calpol", "पैरासिटामोल", "डोलो", "क्रोसिन",
        "ibuprofen", "combiflam", "brufen", "आइबुप्रोफेन",
        "metformin", "glycomet", "glimepiride", "insulin", "मेटफॉर्मिन", "इंसुलिन",
        "amlodipine", "amlokind", "atenolol", "telmisartan", "losartan", "एम्लोडिपिन",
        "ors", "jeevan jal", "ओआरएस", "जीवन जल",
        "iron folic acid", "ifa", "iron tablet", "folic acid", "iron", "आयरन", "फोलिक एसिड",
        "calcium", "shelcal", "कैल्शियम",
        "zinc", "zinc tablet", "जिंक",
        "albendazole", "deworming", "kide ki dawa", "एल्बेंडाजोल", "कीड़े की दवा",
        "azithromycin", "amoxicillin", "cotrimoxazole", "cefixime", "ciprofloxacin", "metronidazole", "एजिथ्रोमाइसिन", "अमोक्सिसिलिन",
        "cetirizine", "levocetirizine", "avil", "सिटिरिज़िन",
        "pantoprazole", "omeprazole", "ranitidine", "antacid", "digene", "पैंटोप्राजोल",
        "cough syrup", "benadryl", "कफ सिरप",
        "chloroquine", "primaquine", "artemether",
        "b complex", "multivitamin", "vitamin d", "vitamin c", "विटामिन"
    )

    private val NON_NAME_SINGLE_WORDS = setOf(
        // Fillers & grammar
        "hai", "hain", "ki", "ka", "ke", "ko", "se", "me", "mein", "par", "pe", "aur", "and",
        "or", "ya", "the", "is", "was", "are", "ji", "sahab", "ko", "ne", "diya", "liya", "hua", "hui",
        "है", "हैं", "की", "का", "के", "को", "से", "में", "पर", "और", "या", "जी", "दिया", "लिया", "हुआ",
        // Hindi pronouns (subject/object/possessive)
        "main", "maine", "mene", "meine", "hum", "humne", "tum", "tumne", "aap", "usne", "unhone",
        "inhone", "isne", "kisne", "woh", "wo", "yeh", "ye", "inhe", "unhe", "unko", "isko", "usko",
        "mera", "meri", "mere", "hamara", "hamari", "hamare", "tumhara", "tumhari", "tumhare",
        "unka", "unki", "unke", "uska", "uski", "uske", "iska", "iski", "iske", "apna", "apni", "apne",
        "jinka", "jinki", "jinke",
        "मैं", "मैंने", "हम", "हमने", "तुम", "तुमने", "आप", "उसने", "उन्होंने", "इन्होंने",
        "वो", "वह", "यह", "ये", "मेरा", "मेरी", "मेरे", "उनका", "उनकी", "उनके",
        "उसका", "उसकी", "उसके", "अपना", "अपनी", "अपने",
        // Hindi verb forms (common in dictation)
        "dekha", "dekhi", "diya", "diye", "liya", "liye", "kiya", "kiye",
        "aaya", "aayi", "aaye", "gaya", "gayi", "gaye", "raha", "rahi", "rahe",
        "bataya", "batayi", "batao", "bata", "bola", "boli", "bolo",
        "mila", "mili", "mile", "chala", "chali", "likha", "likhi",
        "bheja", "bheji", "naapa", "naapi", "tola", "toli", "lagaya", "lagayi",
        "karke", "karle", "karlo", "dikhao", "dikha", "suno", "sunao",
        "jao", "aao", "karo", "kijiye", "karna", "dena", "lena", "bol",
        "checked", "check", "taken", "given", "noted",
        "देखा", "देखी", "किया", "लिया", "दिया", "आया", "आयी", "गया", "गयी", "गई",
        "बताया", "बोला", "बोली", "मिला", "मिली", "नापा", "नापी", "लगाया",
        "करो", "कीजिए", "करना", "देना", "लेना", "बोल",
        // Hindi adverbs, adjectives, fillers, intensifiers
        "bahut", "bohot", "zyada", "jyada", "kam", "thoda", "thodi", "thode",
        "kafi", "kaafi", "itna", "itni", "itne", "utna", "utni",
        "pura", "puri", "pure", "adha", "aadha", "aadhi",
        "wala", "wali", "wale", "walon", "bahot",
        "jo", "jab", "tab", "fir", "phir", "to", "toh", "bhi", "hi", "sirf", "bas",
        "accha", "achha", "acha", "abhi", "pehle", "pahle", "baad",
        "liye", "taraf", "saath", "sath", "bina", "lekin", "magar", "per",
        "बहुत", "ज़्यादा", "ज्यादा", "कम", "थोड़ा", "थोड़ी", "काफी",
        "पूरा", "पूरी", "आधा", "आधी", "वाला", "वाली", "वाले",
        "जो", "जब", "तब", "फिर", "तो", "भी", "ही", "सिर्फ", "बस",
        "अच्छा", "अभी", "पहले", "बाद", "लेकिन", "मगर",
        // Hindi interrogatives
        "kya", "kab", "kaise", "kaisa", "kaisi", "kyun", "kyon", "kahan", "kidhar",
        "yahan", "wahan", "udhar", "idhar",
        "क्या", "कब", "कैसा", "कैसी", "क्यों", "कहाँ", "कहां", "यहाँ", "वहाँ",
        // Hindi time words
        "roz", "daily", "subah", "dopahar", "sham", "shaam", "raat",
        "din", "hafte", "mahina",
        "रोज़", "रोज", "सुबह", "दोपहर", "शाम", "रात",
        // Relationship & title words
        "bahu", "sasur", "saas", "bhai", "behen", "beta", "beti", "bachche",
        "shri", "smt", "shrimati", "bhaiya", "didi", "aunty", "uncle",
        "बहू", "ससुर", "सास", "भाई", "बहन", "बेटा", "बेटी", "बच्चे",
        "श्री", "श्रीमती", "भैया", "दीदी",
        // Medical procedure & report words
        "jaanch", "janch", "test", "report", "result", "scan", "xray",
        "injection", "sui", "bandage", "patti", "dressing", "operation",
        "जाँच", "जांच", "टेस्ट", "रिपोर्ट", "इंजेक्शन", "सुई", "पट्टी",
        // Field anchors & demographic labels
        "umar", "umr", "aayu", "age", "saal", "sal", "years", "months", "mahine", "उम्र", "उमर", "आयु", "साल", "वर्ष", "महीने",
        "bp", "blood", "pressure", "rakhtchap", "बीपी", "रक्तचाप", "बात",
        "temp", "temperature", "tapman", "fever", "bukhar", "तापमान", "बुखार", "टेंपरेचर", "टेम्परेचर", "फारेनहाइट",
        "gender", "ling", "जेंडर", "जैंडर", "जेन्डर", "जैन्डर", "लिंग", "ट्रांस", "ट्रांसजेंडर", "किन्नर",
        "pulse", "naadi", "nadi", "dhadkan", "bpm", "पल्स", "नाड़ी",
        "oxygen", "spo2", "sp02", "ऑक्सीजन",
        "sugar", "glucose", "rbs", "fbs", "madhumeh", "शुगर", "मधुमेह",
        "weight", "wajan", "vajan", "kg", "kilo", "वजन", "वज़न", "किलो",
        "height", "lambai", "kad", "cm", "ऊंचाई", "लंबाई",
        "mobile", "phone", "number", "mob", "मोबाइल", "फ़ोन", "नंबर",
        "household", "ghar", "makaan", "parivar", "id", "घर", "मकान", "परिवार",
        "address", "pata", "gaon", "village", "ward", "mohalla", "पता", "गाँव", "गांव", "वार्ड",
        "symptom", "symptoms", "lakshan", "samasya", "taklif", "dikkat", "bimari", "problem",
        "लक्षण", "समस्या", "तकलीफ", "दिक्कत", "बीमारी",
        "medicine", "medicines", "dawai", "dawa", "goli", "tablet", "syrup", "medication",
        "दवा", "दवाई", "गोली",
        "pregnant", "pregnancy", "garbhvati", "lactating", "stanpan", "गर्भवती", "स्तनपान",
        "immunization", "vaccine", "vaccination", "tika", "tikakaran", "टीका", "टीकाकरण",
        "allergy", "allergies", "एलर्जी",
        "refer", "referred", "referral", "hospital", "phc", "chc", "aiims", "रेफर", "अस्पताल",
        "mahila", "aurat", "female", "stri", "ladki", "purush", "admi", "aadmi", "male", "mard", "ladka",
        "महिला", "स्त्री", "औरत", "लड़की", "पुरुष", "आदमी", "मर्द", "लड़का",
        "aaj", "kal", "parso", "today", "yesterday", "tomorrow", "tarikh", "date", "visit", "follow", "followup",
        "आज", "कल", "परसों", "तारीख", "विजिट", "विज़िट", "डेट",
        "rogi", "marij", "mareez", "mariz", "patient", "peshant", "naam", "name",
        "रोगी", "मरीज", "मरीज़", "पेशेंट", "नाम",
        // Non-patient roles & relationships (avoid extracting Doctor/ASHA/Village as patientName)
        "doctor", "dr", "nurse", "asha", "anm", "dada", "dadi", "nana", "nani", "chacha",
        "pati", "husband", "wife", "patni", "pita", "father", "mata", "mother", "bacha", "baby",
        "डॉक्टर", "नर्स", "आशा", "पति", "पत्नी", "पिता", "माता", "बच्चा",
        // Negation / Correction / Uncertainty / Confirmation / Clinical status words
        "koi", "kuch", "sab", "normal", "high", "low", "no", "none", "not", "nil", "na",
        "stable", "critical", "serious", "alert", "conscious", "unconscious", "weak",
        "better", "good", "bad", "fine", "steady", "pending", "done", "completed", "due", "missed",
        "nahi", "sorry", "actually", "galat", "galti", "wait", "ruko", "rukiye", "matlab",
        "pata", "maloom", "malum", "yaad", "yad", "shayad", "lagbhag", "karib", "kareeb",
        "haan", "han", "ha", "theek", "thik", "sahi", "bilkul", "pakka", "confirm", "confirmed", "ok", "okay", "yes",
        "नहीं", "सॉरी", "गलत", "पता", "मालूम", "याद", "शायद", "लगभग", "करीब", "हाँ", "हां", "ठीक", "सही", "पक्का", "स्थिर"
    )

    private val SINGLE_VALUE_SLOTS = setOf(
        "patientName", "ageYears", "childAgeMonths", "gender", "mobileNumber",
        "bpSystolic", "bpDiastolic", "tempF", "pulseRate", "spO2",
        "weightKg", "heightCm", "bloodSugarMgDl", "pregnancyStatus",
        "immunizationStatus", "referralHospital", "householdId", "address", "notes"
    )

    // Words that signal a patient name capture should stop before them
    private val FIELD_BOUNDARY_WORDS = setOf(
        "umar", "umr", "aayu", "age", "उम्र", "उमर", "आयु", "saal", "years", "months", "mahine",
        "bp", "बीपी", "blood", "rakhtchap", "temp", "temperature", "bukhar", "tapman", "बुखार", "तापमान", "टेंपरेचर", "टेम्परेचर",
        "gender", "ling", "sex", "जेंडर", "जैंडर", "जेन्डर", "जैन्डर", "लिंग", "ट्रांस", "ट्रांसजेंडर", "mahila", "purush", "female", "male", "महिला", "पुरुष",
        "mobile", "phone", "number", "मोबाइल", "फोन", "wajan", "weight", "वजन", "height", "lambai", "लंबाई",
        "pulse", "naadi", "oxygen", "spo2", "sugar", "glucose", "pregnant", "garbhvati", "गर्भवती",
        "symptom", "symptoms", "lakshan", "samasya", "taklif", "fever", "cough", "cold", "pain", "dard",
        "समस्या", "तकलीफ", "लक्षण", "dawai", "dawa", "medicine", "medicines", "दवाई", "दवा",
        "household", "ghar", "pata", "address", "tarikh", "date", "visit", "विजिट", "विज़िट", "डेट", "तारीख", "follow", "followup",
        "referral", "refer", "hospital", "notes", "allergy", "status", "aaj", "kal", "parso",
        // Common symptom single-words that must stop name capture
        "khasi", "khaansi", "sardi", "jukham", "chakkar", "kamzori", "sujan", "khujli", "piliya",
        "dast", "ulti", "matli", "marod", "acidity", "dama", "gathiya", "motiyabind",
        "खांसी", "सर्दी", "जुकाम", "चक्कर", "कमजोरी", "सूजन", "खुजली", "पीलिया",
        "दस्त", "उल्टी", "मतली", "दमा", "गठिया",
        // Verbs / grammar that should stop name capture
        "hai", "hain", "ko", "ka", "ki", "ke", "se", "aur", "है", "को", "और",
        "di", "diya", "liya", "kiya", "tha", "thi", "raha", "rahi",
        "दी", "था", "थी", "रहा", "रही"
    )

    // Words that are units / suffixes — never part of a name
    private val UNIT_WORDS = setOf(
        "years", "months", "kg", "cm", "f", "bpm", "mg", "dl", "mg/dl", "degree", "percent",
        "saal", "sal", "mahine", "kilo", "centimeter", "kilogram"
    )

    /**
     * Checks if a single lowercase token matches any known symptom keyword or token within a multi-word symptom.
     */
    private fun isKnownSymptomToken(lower: String): Boolean {
        return SYMPTOM_PATTERNS.values.flatten().any { symptom ->
            symptom.lowercase() == lower || symptom.lowercase().split(" ").any { it == lower }
        }
    }

    /**
     * Checks if a single lowercase token matches any known medicine keyword or token within a multi-word medicine.
     */
    private fun isKnownMedicineToken(lower: String): Boolean {
        return MEDICINE_KEYWORDS.any { med ->
            med.lowercase() == lower || med.lowercase().split(" ").any { it == lower }
        }
    }

    /**
     * Determines if a token is "consumed" by known field/vocabulary (not part of a name).
     */
    private fun isConsumedToken(token: String, fullText: String, tokenEndIndex: Int): Boolean {
        val clean = token.trim(',', '.', ':', ';', '!', '?')
        if (clean.isEmpty() || clean.length < 2) return true
        val lower = clean.lowercase()

        if (lower in FIELD_BOUNDARY_WORDS) return true
        if (lower in NON_NAME_SINGLE_WORDS) return true
        if (lower in UNIT_WORDS) return true
        if (clean.any { it.isDigit() }) return true
        if (clean.contains('/')) return true
        if (lower in HinglishNormalizer.NUMBER_WORDS) return true
        if (isKnownSymptomToken(lower)) return true
        if (isKnownMedicineToken(lower)) return true

        // Token followed by ':' is a label, not a name
        val afterIdx = tokenEndIndex
        if (afterIdx < fullText.length && fullText[afterIdx] == ':') return true

        return false
    }

    /**
     * Gap-based name extraction: after all field extractors run, scan for consecutive
     * tokens that are NOT consumed by any known vocabulary. The longest valid run
     * of 1-4 tokens is the patient name candidate.
     */
    private fun extractNameFromGaps(text: String, clause: Clause): SlotCandidate? {
        val tokenMatches = Regex("\\S+").findAll(text).toList()
        if (tokenMatches.isEmpty()) return null

        // Build list of (token, consumed?) pairs
        data class TokenScan(val value: String, val clean: String, val consumed: Boolean)

        val scanned = tokenMatches.map { tm ->
            val clean = tm.value.trim(',', '.', ':', ';', '!', '?')
            val consumed = isConsumedToken(tm.value, text, tm.range.last + 1)
            TokenScan(tm.value, clean, consumed)
        }

        // Find all consecutive runs of unconsumed tokens
        val runs = mutableListOf<List<TokenScan>>()
        var currentRun = mutableListOf<TokenScan>()

        for (ts in scanned) {
            if (!ts.consumed && ts.clean.length >= 2) {
                currentRun.add(ts)
            } else {
                if (currentRun.isNotEmpty()) {
                    runs.add(currentRun.toList())
                    currentRun = mutableListOf()
                }
            }
        }
        if (currentRun.isNotEmpty()) runs.add(currentRun)

        // Try the longest valid run first (max 4 tokens)
        for (run in runs.sortedByDescending { it.size }) {
            if (run.size > 4 || run.isEmpty()) continue
            val candidate = run.joinToString(" ") { it.clean }
            if (isValidPersonName(candidate)) {
                return buildNameCandidate(candidate, clause, confidence = 0.85)
            }
        }

        return null
    }

    fun extract(clauses: List<Clause>): List<SlotCandidate> {
        val candidates = mutableListOf<SlotCandidate>()
        var lastSingleValueSlot: String? = null

        for ((index, clause) in clauses.withIndex()) {
            when (clause.intent) {
                ClauseIntent.RETRACTED_ASK_BACK -> {
                    val targetSlot = detectSlotAnchor(clause.preCorrectionText ?: clause.normalizedText)
                        ?: lastSingleValueSlot
                    if (targetSlot != null) {
                        val retractedFields = if (targetSlot == "bpSystolic") listOf("bpSystolic", "bpDiastolic") else listOf(targetSlot)
                        for (f in retractedFields) {
                            candidates.add(
                                SlotCandidate(
                                    fieldName = f,
                                    rawValue = clause.rawText,
                                    normalizedValue = null,
                                    sourceClause = clause.rawText,
                                    startIndex = clause.startIndex,
                                    endIndex = clause.endIndex,
                                    confidence = 0.0,
                                    needsUserConfirmation = true,
                                    reasonForConfirmation = "Retracted via '${clause.correctionMarker}' without replacement — ask patient again.",
                                    reviewAction = ReviewAction.ASK_BACK,
                                    wasCorrected = true
                                )
                            )
                        }
                    }
                    continue
                }

                ClauseIntent.SYMPTOM_NEGATION -> {
                    // Even in symptom-negation clauses, extract explicit "Not Pregnant" if negated
                    extractNegatedPregnancy(clause)?.let { candidates.add(it) }
                    continue
                }

                else -> Unit
            }

            // Determine effective text and inherited anchor context if self-corrected
            val effectiveText: String = when {
                clause.intent == ClauseIntent.CORRECTION_WITH_REPLACEMENT && !clause.postCorrectionText.isNullOrBlank() -> {
                    inheritAnchorForCorrection(
                        preText = clause.preCorrectionText,
                        postText = clause.postCorrectionText,
                        fallbackSlot = lastSingleValueSlot
                    )
                }
                else -> clause.normalizedText
            }

            val clauseCandidates = extractAllFromText(
                text = effectiveText,
                clause = clause,
                allowUnanchoredLeadingName = (index == 0)
            ).toMutableList()

            // Handle UNCERTAIN_ASK_BACK when no concrete value could be extracted (e.g. "umar pata nahi")
            if (clause.intent == ClauseIntent.UNCERTAIN_ASK_BACK && clauseCandidates.isEmpty()) {
                val unknownSlot = detectSlotAnchor(effectiveText)
                if (unknownSlot != null) {
                    val fields = if (unknownSlot == "bpSystolic") listOf("bpSystolic", "bpDiastolic") else listOf(unknownSlot)
                    for (f in fields) {
                        candidates.add(
                            SlotCandidate(
                                fieldName = f,
                                rawValue = clause.rawText,
                                normalizedValue = null,
                                sourceClause = clause.rawText,
                                startIndex = clause.startIndex,
                                endIndex = clause.endIndex,
                                confidence = 0.0,
                                needsUserConfirmation = true,
                                reasonForConfirmation = "Uncertain/unknown phrase '${clause.signalMarker}' — ask patient directly.",
                                reviewAction = ReviewAction.ASK_BACK
                            )
                        )
                    }
                }
                continue
            }

            // If clause was just an explicit confirmation ("haan sahi hai", "pakka") with no new slots, upgrade last candidate
            if (clause.intent == ClauseIntent.CONFIRMED && clauseCandidates.isEmpty() && candidates.isNotEmpty()) {
                val lastIdx = candidates.indexOfLast { it.fieldName == lastSingleValueSlot }
                if (lastIdx >= 0) {
                    val prev = candidates[lastIdx]
                    candidates[lastIdx] = prev.copy(
                        confidence = 1.0,
                        wasExplicitlyConfirmed = true,
                        needsUserConfirmation = if (prev.fieldName == "medicine") true else false,
                        reviewAction = if (prev.fieldName == "medicine") ReviewAction.CONFIRM else ReviewAction.NONE,
                        reasonForConfirmation = if (prev.fieldName == "medicine") prev.reasonForConfirmation else null
                    )
                }
                continue
            }

            // Apply clause-level intent metadata (correction, uncertainty, approximation, confirmation)
            val tagged = clauseCandidates.map { cand ->
                applyClauseIntent(cand, clause)
            }

            tagged.lastOrNull { it.fieldName in SINGLE_VALUE_SLOTS }?.let {
                lastSingleValueSlot = it.fieldName
            }

            candidates.addAll(tagged)
        }

        // Second pass: if NO patientName was found by anchored or leading extractors in any clause,
        // run gap-based name extraction across non-retracted/non-negated clauses.
        if (candidates.none { it.fieldName == "patientName" }) {
            for (clause in clauses) {
                if (clause.intent == ClauseIntent.RETRACTED_ASK_BACK ||
                    clause.intent == ClauseIntent.SYMPTOM_NEGATION
                ) continue
                val effectiveText = if (clause.intent == ClauseIntent.CORRECTION_WITH_REPLACEMENT && !clause.postCorrectionText.isNullOrBlank()) {
                    clause.postCorrectionText
                } else {
                    clause.normalizedText
                }
                val gapName = extractNameFromGaps(effectiveText, clause)
                if (gapName != null) {
                    candidates.add(applyClauseIntent(gapName, clause))
                    break
                }
            }
        }

        return deduplicateCandidates(candidates)
    }

    private fun applyClauseIntent(cand: SlotCandidate, clause: Clause): SlotCandidate {
        return when (clause.intent) {
            ClauseIntent.UNCERTAIN_ASK_BACK -> cand.copy(
                confidence = 0.55,
                needsUserConfirmation = true,
                reviewAction = ReviewAction.ASK_BACK,
                reasonForConfirmation = "Uncertain qualifier '${clause.signalMarker}' detected — please ask patient to confirm."
            )
            ClauseIntent.APPROXIMATE_CONFIRM -> cand.copy(
                confidence = 0.75,
                needsUserConfirmation = true,
                reviewAction = ReviewAction.CONFIRM,
                reasonForConfirmation = "Approximate value ('${clause.signalMarker}') — please confirm exact value."
            )
            ClauseIntent.CORRECTION_WITH_REPLACEMENT -> cand.copy(
                confidence = 0.9,
                wasCorrected = true,
                needsUserConfirmation = true,
                reviewAction = ReviewAction.CONFIRM,
                reasonForConfirmation = "Self-corrected via '${clause.correctionMarker}' — confirm corrected value."
            )
            ClauseIntent.CONFIRMED -> cand.copy(
                confidence = 1.0,
                wasExplicitlyConfirmed = true,
                needsUserConfirmation = if (cand.fieldName == "medicine") true else cand.needsUserConfirmation,
                reviewAction = if (cand.fieldName == "medicine") ReviewAction.CONFIRM else ReviewAction.NONE
            )
            else -> cand
        }
    }

    private fun inheritAnchorForCorrection(
        preText: String?,
        postText: String,
        fallbackSlot: String?
    ): String {
        val postHasAnchor = detectSlotAnchor(postText) != null ||
            Regex("\\b\\d{2,3}/\\d{2,3}\\b").containsMatchIn(postText) ||
            Regex("\\b\\d+\\s*(?:years|months|kg|cm|F|%)\\b", RegexOption.IGNORE_CASE).containsMatchIn(postText)
        if (postHasAnchor) return postText

        val inheritedSlot = if (!preText.isNullOrBlank()) detectSlotAnchor(preText) ?: fallbackSlot else fallbackSlot
        return when (inheritedSlot) {
            "patientName" -> "naam $postText"
            "ageYears" -> "umar $postText"
            "childAgeMonths" -> "child age $postText months"
            "mobileNumber" -> "mobile $postText"
            "weightKg" -> "wajan $postText kg"
            "heightCm" -> "lambai $postText cm"
            "pulseRate" -> "pulse $postText"
            "spO2" -> "spo2 $postText"
            "bloodSugarMgDl" -> "sugar $postText"
            "tempF" -> "temp $postText"
            "householdId" -> "household $postText"
            else -> postText
        }
    }

    private fun detectSlotAnchor(text: String): String? {
        val lower = text.lowercase()
        return when {
            Regex("(?i)\\b(bp|blood pressure|rakhtchap)\\b|बीपी|रक्तचाप").containsMatchIn(lower) -> "bpSystolic"
            Regex("(?i)\\b(temp|temperature|bukhar|tapman)\\b|तापमान|बुखार").containsMatchIn(lower) -> "tempF"
            Regex("(?i)\\b(child age|shishu|bacha)\\b.*\\bmonths?\\b|महीने").containsMatchIn(lower) -> "childAgeMonths"
            Regex("(?i)\\b(umar|aayu|age|years)\\b|उम्र|आयु").containsMatchIn(lower) -> "ageYears"
            Regex("(?i)\\b(naam|name)\\b|नाम").containsMatchIn(lower) -> "patientName"
            Regex("(?i)\\b(mobile|phone|contact|mob)\\b|मोबाइल|फ़ोन").containsMatchIn(lower) -> "mobileNumber"
            Regex("(?i)\\b(wajan|vajan|weight|bhar)\\b|वजन|वज़न").containsMatchIn(lower) -> "weightKg"
            Regex("(?i)\\b(lambai|height|kad)\\b|लंबाई|ऊंचाई").containsMatchIn(lower) -> "heightCm"
            Regex("(?i)\\b(pulse|naadi|nadi|dhadkan)\\b|पल्स|नाड़ी|धड़कन").containsMatchIn(lower) -> "pulseRate"
            Regex("(?i)\\b(spo2|sp02|oxygen|o2)\\b|ऑक्सीजन").containsMatchIn(lower) -> "spO2"
            Regex("(?i)\\b(blood sugar|sugar|glucose|rbs|fbs|madhumeh)\\b|शुगर|मधुमेह").containsMatchIn(lower) -> "bloodSugarMgDl"
            Regex("(?i)\\b(household|ghar|makaan|parivar)\\b|घर|परिवार").containsMatchIn(lower) -> "householdId"
            Regex("(?i)\\b(address|pata|gaon|village)\\b|पता|गाँव|गांव").containsMatchIn(lower) -> "address"
            Regex("(?i)\\b(gender|mahila|purush)\\b|महिला|पुरुष").containsMatchIn(lower) -> "gender"
            Regex("(?i)\\b(pregnant|garbhvati|pregnancy)\\b|गर्भवती").containsMatchIn(lower) -> "pregnancyStatus"
            Regex("(?i)\\b(tika|tikakaran|immunization|vaccine)\\b|टीका").containsMatchIn(lower) -> "immunizationStatus"
            Regex("(?i)\\b(refer|referral|hospital|phc|chc)\\b|रेफर|अस्पताल").containsMatchIn(lower) -> "referralHospital"
            else -> null
        }
    }

    private fun extractAllFromText(
        text: String,
        clause: Clause,
        allowUnanchoredLeadingName: Boolean
    ): List<SlotCandidate> {
        val list = mutableListOf<SlotCandidate>()

        extractName(text, clause, allowUnanchoredLeadingName)?.let { list.add(it) }
        extractChildAgeMonths(text, clause)?.let { list.add(it) }
        extractAge(text, clause)?.let { list.add(it) }
        extractGender(text, clause)?.let { list.add(it) }
        extractMobileNumber(text, clause)?.let { list.add(it) }
        list.addAll(extractBp(text, clause))
        extractTemperature(text, clause)?.let { list.add(it) }
        extractPulseRate(text, clause)?.let { list.add(it) }
        extractSpO2(text, clause)?.let { list.add(it) }
        extractWeight(text, clause)?.let { list.add(it) }
        extractHeight(text, clause)?.let { list.add(it) }
        extractBloodSugar(text, clause)?.let { list.add(it) }
        extractPregnancyStatus(text, clause)?.let { list.add(it) }
        extractImmunizationStatus(text, clause)?.let { list.add(it) }
        list.addAll(extractSymptoms(text, clause))
        list.addAll(extractMedicines(text, clause))
        list.addAll(extractAllergies(text, clause))
        extractReferralHospital(text, clause)?.let { list.add(it) }
        extractHouseholdId(text, clause)?.let { list.add(it) }
        extractAddress(text, clause)?.let { list.add(it) }
        extractNotes(text, clause)?.let { list.add(it) }

        return list
    }

    private fun extractName(text: String, clause: Clause, allowUnanchoredLeadingName: Boolean): SlotCandidate? {
        val cleanText = text.trim()

        // Skip clauses that are explicitly labeled for non-name fields (e.g., "Notes: patient stable hai")
        if (Regex("(?i)^(?:notes?|tippani|remarks?|टिप्पणी|symptoms?|lakshan|लक्षण|medicines?|dawai|dawa|दवाई|दवा|allerg(?:y|ies)|एलर्जी|referral|refer|रेफर|address|pata|पता)\\s*[:\\-]").containsMatchIn(cleanText)) {
            return null
        }

        // Exclude non-patient relation prefixes before "ka naam" (e.g. "doctor ka naam", "pati ka naam", "gaon ka naam")
        val excludedRoleBeforeKaNaam = setOf(
            "doctor", "dr", "asha", "anm", "nurse", "pati", "husband", "wife", "patni",
            "pita", "father", "mata", "mother", "gaon", "village", "hospital", "अस्पताल",
            "डॉक्टर", "पति", "पिता", "माता", "गाँव", "गांव"
        )

        // 1. Anchored name pattern:
        //    - "rogi/marij/patient (ka/ki) (naam) ..."
        //    - "<word> ka naam ..." (handles STT mishearing of Marij like "Manish ka naam Sunita Devi")
        //    - "naam / name / नाम ..."
        val kaNaamRegex = Regex(
            "(?i)(?:^|(?<=[\\s,.;:!?]))([A-Za-z\u0900-\u097F]+)\\s+(?:ka|ki|के|का|की)\\s+(?:naam|name|नाम)\\s*(?:hai|है)?[:\\s]+([A-Za-z\u0900-\u097F]+(?:\\s+[A-Za-z\u0900-\u097F]+){0,3})"
        )
        val kaNaamMatch = kaNaamRegex.find(cleanText)
        if (kaNaamMatch != null) {
            val prefixRole = kaNaamMatch.groupValues[1].trim().lowercase()
            if (prefixRole !in excludedRoleBeforeKaNaam) {
                val candidateRaw = cleanExtractedNameTokens(kaNaamMatch.groupValues[2])
                if (isValidPersonName(candidateRaw)) {
                    return buildNameCandidate(candidateRaw, clause)
                }
            }
        }

        val anchoredRegex = Regex(
            "(?i)(?:^|[^a-zA-Z0-9\u0900-\u097F])(?:(?:रोगी|मरीज|मरीज़|पेशेंट|बच्चा|शिशु|rogi|marij|mareez|mariz|patient|peshant|bacha|bachcha|shishu|baby|child)(?:\\s*(?:का|की|ka|ki))?\\s*(?:नाम|naam|name)?|(?:नाम|naam|name))\\s*(?:hai|है)?[:\\s]+([A-Za-z\u0900-\u097F]+(?:\\s+[A-Za-z\u0900-\u097F]+){0,3})"
        )
        val match = anchoredRegex.find(cleanText)
        if (match != null) {
            val rawGroup = match.groupValues[1]
            val groupStartInClean = match.groups[1]?.range?.first ?: 0
            val candidateRaw = cleanExtractedNameTokens(rawGroup, cleanText, groupStartInClean)
            if (isValidPersonName(candidateRaw)) {
                return buildNameCandidate(candidateRaw, clause)
            }
        }

        // 2. Positional heuristic for Clause 0 when spoken without "Marij/Naam" prefix:
        //    e.g., "Ramesh Kumar, aayu chalis saal...", "Anita Sharma, umar 28 saal..."
        if (allowUnanchoredLeadingName) {
            return extractUnanchoredName(cleanText, clause)
        }

        return null
    }

    private fun extractUnanchoredName(text: String, clause: Clause): SlotCandidate? {
        val leadingSegment = text.trim().split(Regex("[,;:\\n\\d]")).firstOrNull()?.trim().orEmpty()
        if (leadingSegment.isNotBlank()) {
            val candidateRaw = cleanExtractedNameTokens(leadingSegment, text, 0)
            val tokenCount = candidateRaw.split(Regex("\\s+")).filter { it.isNotBlank() }.size
            if (tokenCount in 1..3 && isValidPersonName(candidateRaw)) {
                return buildNameCandidate(candidateRaw, clause, confidence = 0.9)
            }
        }
        return null
    }

    private fun cleanExtractedNameTokens(raw: String, fullText: String = raw, offsetInFullText: Int = 0): String {
        val tokenMatches = Regex("\\S+").findAll(raw).toList()
        val kept = mutableListOf<String>()
        for (m in tokenMatches) {
            val clean = m.value.trim(',', '.', ':', ';', '!', '?')
            val lower = clean.lowercase()
            if (lower in FIELD_BOUNDARY_WORDS || lower in NON_NAME_SINGLE_WORDS) {
                break
            }
            // If the token in fullText is immediately followed by ':' (e.g. "age: 17", "ward: 4"), it is a label, not a name!
            val afterIdx = offsetInFullText + m.range.last + 1
            if (afterIdx < fullText.length && fullText[afterIdx] == ':') {
                break
            }
            kept.add(clean)
        }
        return kept.joinToString(" ")
    }

    /**
     * Differentiates real person names from symptoms, medicines, numbers, titles, and field anchors.
     */
    fun isValidPersonName(candidate: String): Boolean {
        val trimmed = candidate.trim()
        if (trimmed.length < 2) return false
        if (trimmed.any { it.isDigit() }) return false

        val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty() || tokens.size > 4) return false

        for (tok in tokens) {
            val lower = tok.lowercase()
            if (lower.length < 2) return false
            if (lower in NON_NAME_SINGLE_WORDS) return false
            if (lower in HinglishNormalizer.NUMBER_WORDS.keys) return false

            // Reject phonetic/fuzzy collisions with medicines or single-word symptoms
            val medMatch = ChoiceMatcher.matchChoice(lower, MEDICINE_KEYWORDS)
            if (medMatch.matchedOption != null && medMatch.score >= 0.85) return false

            val singleWordSymptoms = SYMPTOM_PATTERNS.values.flatten().filter { !it.contains(" ") }
            val symMatch = ChoiceMatcher.matchChoice(lower, singleWordSymptoms)
            if (symMatch.matchedOption != null && symMatch.score >= 0.85) return false
        }

        val fullLower = trimmed.lowercase()
        val multiWordSymptoms = SYMPTOM_PATTERNS.values.flatten()
        if (multiWordSymptoms.any { it.equals(fullLower, ignoreCase = true) }) return false
        if (MEDICINE_KEYWORDS.any { it.equals(fullLower, ignoreCase = true) }) return false

        return true
    }

    private fun buildNameCandidate(name: String, clause: Clause, confidence: Double = 1.0): SlotCandidate {
        val formatted = name.split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                if (word.firstOrNull()?.let { it in '\u0900'..'\u097F' } == true) word
                else word.lowercase().replaceFirstChar(Char::uppercase)
            }
        return SlotCandidate(
            fieldName = "patientName",
            rawValue = name,
            normalizedValue = formatted,
            sourceClause = clause.rawText,
            startIndex = clause.startIndex,
            endIndex = clause.endIndex,
            confidence = confidence
        )
    }

    private fun extractChildAgeMonths(text: String, clause: Clause): SlotCandidate? {
        val childAgeRegex = Regex("(?i)(?:^|(?<=[\\s,.;:]))(?:(?:child|baby|infant|bacha|bachcha|shishu|बच्चा|शिशु)\\s*(?:ki|ka|age|umar|उम्र)?[:\\s]*)?(\\d{1,2})\\s*months\\b")
        val match = childAgeRegex.find(text)
        if (match != null) {
            val months = match.groupValues[1].toIntOrNull()
            if (months != null && months in 0..60) {
                return SlotCandidate(
                    fieldName = "childAgeMonths",
                    rawValue = match.value.trim(),
                    normalizedValue = months,
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            }
        }
        return null
    }

    private fun extractAge(text: String, clause: Clause): SlotCandidate? {
        val ageRegex = Regex("(?i)(?:^|(?<=[\\s,.;:]))(?:(?:umar|umr|aayu|age|उम्र|उमर|आयु)\\s*(?:hai|है)?[:\\s]*(\\d{1,3})(?:\\s*years)?|(\\d{1,3})\\s*years)(?=$|[\\s,.;:!?])")
        val match = ageRegex.find(text)
        if (match != null) {
            val ageStr = match.groupValues[1].ifEmpty { match.groupValues[2] }
            val ageVal = ageStr.toIntOrNull()
            if (ageVal != null && ageVal in 0..145) { // Let Validator catch >125 as fatal issue!
                return SlotCandidate(
                    fieldName = "ageYears",
                    rawValue = match.value.trim(),
                    normalizedValue = ageVal,
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            }
        }
        return null
    }

    private fun extractGender(text: String, clause: Clause): SlotCandidate? {
        return when {
            ClauseSplitter.buildBoundaryRegex("mahila").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("aurat").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("female").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("stri").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("ladki").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("महिला").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("स्त्री").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("औरत").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("लड़की").containsMatchIn(text) -> {
                SlotCandidate(
                    fieldName = "gender",
                    rawValue = "Female",
                    normalizedValue = "Female",
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            }
            ClauseSplitter.buildBoundaryRegex("purush").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("admi").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("aadmi").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("male").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("mard").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("ladka").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("पुरुष").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("आदमी").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("मर्द").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("लड़का").containsMatchIn(text) -> {
                SlotCandidate(
                    fieldName = "gender",
                    rawValue = "Male",
                    normalizedValue = "Male",
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            }
            ClauseSplitter.buildBoundaryRegex("other").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("transgender").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("trans").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("अन्य").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("ट्रांस").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("ट्रांसजेंडर").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("किन्नर").containsMatchIn(text) ||
                // Handle जेंडर/जैंडर followed by ट्रांस / other on same clause
                Regex("(?i)(?:जेंडर|जैंडर|जेन्डर|जैन्डर|gender)\\s*(?:hai|है|:)?\\s*(?:ट्रांस|trans|other|अन्य|किन्नर|ट्रांसजेंडर|transgender)").containsMatchIn(text) -> {
                SlotCandidate(
                    fieldName = "gender",
                    rawValue = "Other",
                    normalizedValue = "Other",
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            }
            // Also handle जेंडर/जैंडर followed by mahila/female/purush/male on same clause
            Regex("(?i)(?:जेंडर|जैंडर|जेन्डर|जैन्डर|gender)\\s*(?:hai|है|:)?\\s*(?:mahila|female|aurat|stri|ladki|महिला|औरत|स्त्री|लड़की)").containsMatchIn(text) -> {
                SlotCandidate(
                    fieldName = "gender",
                    rawValue = "Female",
                    normalizedValue = "Female",
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            }
            Regex("(?i)(?:जेंडर|जैंडर|जेन्डर|जैन्डर|gender)\\s*(?:hai|है|:)?\\s*(?:purush|male|mard|admi|aadmi|ladka|पुरुष|आदमी|मर्द|लड़का)").containsMatchIn(text) -> {
                SlotCandidate(
                    fieldName = "gender",
                    rawValue = "Male",
                    normalizedValue = "Male",
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            }
            else -> null
        }
    }

    private fun extractMobileNumber(text: String, clause: Clause): SlotCandidate? {
        val compact = text.replace(Regex("(?<=\\d)[\\s-]+(?=\\d)"), "")
        val mobileRegex = Regex("(?i)(?:(?:mobile|phone|contact|mob|number|मोबाइल|फ़ोन|फोन|नंबर)\\s*(?:no|number|नंबर)?[:\\s]*)?([6-9]\\d{9})\\b")
        val match = mobileRegex.find(compact)
        if (match != null) {
            val number = match.groupValues[1]
            return SlotCandidate(
                fieldName = "mobileNumber",
                rawValue = number,
                normalizedValue = number,
                sourceClause = clause.rawText,
                startIndex = clause.startIndex,
                endIndex = clause.endIndex
            )
        }
        return null
    }

    private fun extractBp(text: String, clause: Clause): List<SlotCandidate> {
        // Try anchored match first (bp/बीपी keyword present) — avoids date XX/YY ambiguity
        val anchoredBpRegex = Regex("(?i)(?:bp|blood pressure|rakhtchap|बीपी|रक्तचाप)\\s*(?:hai|है|:)?\\s*(\\d{2,3})\\s*/\\s*(\\d{2,3})(?=$|[\\s,.;:!?])")
        val anchoredMatch = anchoredBpRegex.find(text)
        if (anchoredMatch != null) {
            val sys = anchoredMatch.groupValues[1].toIntOrNull() ?: return emptyList()
            val dia = anchoredMatch.groupValues[2].toIntOrNull() ?: return emptyList()
            if (sys in 40..300 && dia in 30..250) {
                return listOf(
                    SlotCandidate(
                        fieldName = "bpSystolic",
                        rawValue = "$sys",
                        normalizedValue = sys,
                        sourceClause = clause.rawText,
                        startIndex = clause.startIndex,
                        endIndex = clause.endIndex
                    ),
                    SlotCandidate(
                        fieldName = "bpDiastolic",
                        rawValue = "$dia",
                        normalizedValue = dia,
                        sourceClause = clause.rawText,
                        startIndex = clause.startIndex,
                        endIndex = clause.endIndex
                    )
                )
            }
        }

        // Fall back to unanchored match — but only pick physiologically valid pairs
        // and only when not immediately followed by more digits (excludes dates like 28/11/2026)
        val bpRegex = Regex("(?i)(?:^|(?<=[\\s,.;:]))(\\d{2,3})\\s*/\\s*(\\d{2,3})(?=$|[\\s,.;:!?])")
        val validMatches = bpRegex.findAll(text).filter { m ->
            val sys = m.groupValues[1].toIntOrNull() ?: return@filter false
            val dia = m.groupValues[2].toIntOrNull() ?: return@filter false
            // Exclude date patterns: check if followed by /YYYY
            val afterMatch = text.substring(m.range.last + 1)
            val isDate = afterMatch.startsWith("/") && afterMatch.length >= 5 && afterMatch.substring(1, 5).all { it.isDigit() }
            !isDate && sys in 50..250 && dia in 40..150
        }.toList()

        if (validMatches.isNotEmpty()) {
            val best = validMatches.first()
            val sys = best.groupValues[1].toIntOrNull() ?: return emptyList()
            val dia = best.groupValues[2].toIntOrNull() ?: return emptyList()
            return listOf(
                SlotCandidate(
                    fieldName = "bpSystolic",
                    rawValue = "$sys",
                    normalizedValue = sys,
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                ),
                SlotCandidate(
                    fieldName = "bpDiastolic",
                    rawValue = "$dia",
                    normalizedValue = dia,
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            )
        }
        return emptyList()
    }

    private fun extractTemperature(text: String, clause: Clause): SlotCandidate? {
        val tempRegex = Regex("(?i)(?:^|(?<=[\\s,.;:]))(?:(?:temp|temperature|bukhar|fever|tapman|तापमान|बुखार|टेंपरेचर|टेम्परेचर)\\s*(?:hai|है|:)?\\s*(\\d{2,3}(?:\\.\\d+)?)(?:\\s*F)?|(\\d{2,3}(?:\\.\\d+)?)\\s*F)(?=$|[\\s,.;:!?])")
        val match = tempRegex.find(text)
        if (match != null) {
            val valStr = match.groupValues[1].ifEmpty { match.groupValues[2] }
            val tempVal = valStr.toDoubleOrNull()
            if (tempVal != null && tempVal in 70.0..130.0) {
                return SlotCandidate(
                    fieldName = "tempF",
                    rawValue = match.value.trim(),
                    normalizedValue = tempVal,
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            }
        }
        return null
    }

    private fun extractPulseRate(text: String, clause: Clause): SlotCandidate? {
        val pulseRegex = Regex("(?i)(?:^|(?<=[\\s,.;:]))(?:(?:pulse|naadi|nadi|dhadkan|heart rate|hr|पल्स|नाड़ी|धड़कन)\\s*(?:rate|hai|है|:)?\\s*(\\d{2,3})(?:\\s*bpm)?|(\\d{2,3})\\s*bpm)(?=$|[\\s,.;:!?])")
        val match = pulseRegex.find(text)
        if (match != null) {
            val pVal = (match.groupValues[1].ifEmpty { match.groupValues[2] }).toIntOrNull()
            if (pVal != null && pVal in 30..250) {
                return SlotCandidate(
                    fieldName = "pulseRate",
                    rawValue = match.value.trim(),
                    normalizedValue = pVal,
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            }
        }
        return null
    }

    private fun extractSpO2(text: String, clause: Clause): SlotCandidate? {
        val spo2Regex = Regex("(?i)(?:^|(?<=[\\s,.;:]))(?:(?:spo2|sp02|oxygen|o2|saturation|ऑक्सीजन)\\s*(?:level|hai|है|:)?\\s*(\\d{2,3})\\s*%?|(\\d{2,3})\\s*%)(?=$|[\\s,.;:!?])")
        val match = spo2Regex.find(text)
        if (match != null) {
            val valInt = (match.groupValues[1].ifEmpty { match.groupValues[2] }).toIntOrNull()
            if (valInt != null && valInt in 40..100) {
                return SlotCandidate(
                    fieldName = "spO2",
                    rawValue = match.value.trim(),
                    normalizedValue = valInt,
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            }
        }
        return null
    }

    private fun extractWeight(text: String, clause: Clause): SlotCandidate? {
        val weightRegex = Regex("(?i)(?:^|(?<=[\\s,.;:]))(?:(?:wajan|vajan|weight|bhar|वजन|वज़न|भार)\\s*(?:hai|है|:)?\\s*(\\d{1,3}(?:\\.\\d+)?)(?:\\s*kg)?|(\\d{1,3}(?:\\.\\d+)?)\\s*kg)(?=$|[\\s,.;:!?])")
        val match = weightRegex.find(text)
        if (match != null) {
            val wVal = (match.groupValues[1].ifEmpty { match.groupValues[2] }).toDoubleOrNull()
            if (wVal != null && wVal in 1.0..250.0) {
                return SlotCandidate(
                    fieldName = "weightKg",
                    rawValue = match.value.trim(),
                    normalizedValue = wVal,
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            }
        }
        return null
    }

    private fun extractHeight(text: String, clause: Clause): SlotCandidate? {
        val heightRegex = Regex("(?i)(?:^|(?<=[\\s,.;:]))(?:(?:lambai|height|kad|ऊंचाई|लंबाई|कद)\\s*(?:hai|है|:)?\\s*(\\d{2,3}(?:\\.\\d+)?)(?:\\s*cm)?|(\\d{2,3}(?:\\.\\d+)?)\\s*cm)(?=$|[\\s,.;:!?])")
        val match = heightRegex.find(text)
        if (match != null) {
            val hVal = (match.groupValues[1].ifEmpty { match.groupValues[2] }).toDoubleOrNull()
            if (hVal != null && hVal in 30.0..250.0) {
                return SlotCandidate(
                    fieldName = "heightCm",
                    rawValue = match.value.trim(),
                    normalizedValue = hVal,
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            }
        }
        return null
    }

    private fun extractBloodSugar(text: String, clause: Clause): SlotCandidate? {
        val sugarRegex = Regex("(?i)(?:^|(?<=[\\s,.;:]))(?:blood sugar|sugar|glucose|rbs|fbs|ppbs|madhumeh|शुगर|मधुमेह)\\s*(?:level|hai|है|:)?\\s*(\\d{2,3})(?:\\s*mg/dl)?(?=$|[\\s,.;:!?])")
        val match = sugarRegex.find(text)
        if (match != null) {
            val sVal = match.groupValues[1].toIntOrNull()
            if (sVal != null && sVal in 20..700) {
                return SlotCandidate(
                    fieldName = "bloodSugarMgDl",
                    rawValue = match.value.trim(),
                    normalizedValue = sVal,
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            }
        }
        return null
    }

    private fun extractNegatedPregnancy(clause: Clause): SlotCandidate? {
        val lower = clause.normalizedText.lowercase()
        if (lower.contains("pregnant nahi") || lower.contains("garbhvati nahi") ||
            lower.contains("not pregnant") || lower.contains("गर्भवती नहीं")
        ) {
            return SlotCandidate(
                fieldName = "pregnancyStatus",
                rawValue = clause.rawText,
                normalizedValue = "Not Pregnant",
                sourceClause = clause.rawText,
                startIndex = clause.startIndex,
                endIndex = clause.endIndex
            )
        }
        return null
    }

    private fun extractPregnancyStatus(text: String, clause: Clause): SlotCandidate? {
        return when {
            ClauseSplitter.buildBoundaryRegex("lactating").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("stanpan").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("स्तनपान").containsMatchIn(text) ||
                text.contains("doodh pila", ignoreCase = true) -> {
                SlotCandidate(
                    fieldName = "pregnancyStatus",
                    rawValue = "Lactating",
                    normalizedValue = "Lactating",
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            }
            ClauseSplitter.buildBoundaryRegex("pregnant").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("garbhvati").containsMatchIn(text) ||
                ClauseSplitter.buildBoundaryRegex("गर्भवती").containsMatchIn(text) ||
                text.contains("pet se hai", ignoreCase = true) -> {
                SlotCandidate(
                    fieldName = "pregnancyStatus",
                    rawValue = "Pregnant",
                    normalizedValue = "Pregnant",
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            }
            else -> null
        }
    }

    private fun extractImmunizationStatus(text: String, clause: Clause): SlotCandidate? {
        val lower = text.lowercase()
        return when {
            lower.contains("tika lag gaya") || lower.contains("tikakaran pura") ||
                lower.contains("immunization complete") || lower.contains("vaccinated") ||
                lower.contains("टीकाकरण पूरा") || lower.contains("टीका लग गया") -> {
                SlotCandidate(
                    fieldName = "immunizationStatus",
                    rawValue = text.trim(),
                    normalizedValue = "Completed",
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            }
            lower.contains("tika baki") || lower.contains("immunization due") ||
                lower.contains("vaccine due") || lower.contains("टीका बाकी") -> {
                SlotCandidate(
                    fieldName = "immunizationStatus",
                    rawValue = text.trim(),
                    normalizedValue = "Due",
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            }
            lower.contains("tika chhoot") || lower.contains("missed vaccine") ||
                lower.contains("immunization missed") || lower.contains("टीका छूट") -> {
                SlotCandidate(
                    fieldName = "immunizationStatus",
                    rawValue = text.trim(),
                    normalizedValue = "Missed",
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            }
            else -> null
        }
    }

    private fun extractSymptoms(text: String, clause: Clause): List<SlotCandidate> {
        val found = mutableListOf<SlotCandidate>()

        for ((canonicalSymptom, keywords) in SYMPTOM_PATTERNS) {
            for (kw in keywords) {
                if (ClauseSplitter.buildBoundaryRegex(kw).containsMatchIn(text)) {
                    found.add(
                        SlotCandidate(
                            fieldName = "symptom",
                            rawValue = kw,
                            normalizedValue = canonicalSymptom,
                            sourceClause = clause.rawText,
                            startIndex = clause.startIndex,
                            endIndex = clause.endIndex
                        )
                    )
                    break
                }
            }
        }

        // Explicit symptom clauses: "समस्या: दिल की", "तकलीफ: सिर दर्द"
        val explicitSymptomRegex = Regex("(?i)(?:समस्या|तकलीफ|दिक्कत|बीमारी|लक्षण|problem|lakshan|symptom)[:\\s]+([^.,;!\\n\u0964]+)")
        val expMatch = explicitSymptomRegex.find(text)
        if (expMatch != null) {
            val sym = expMatch.groupValues[1].trim()
            if (sym.isNotBlank() &&
                found.none { it.rawValue.equals(sym, ignoreCase = true) || sym.contains(it.rawValue, ignoreCase = true) }
            ) {
                found.add(
                    SlotCandidate(
                        fieldName = "symptom",
                        rawValue = sym,
                        normalizedValue = sym,
                        sourceClause = clause.rawText,
                        startIndex = clause.startIndex,
                        endIndex = clause.endIndex
                    )
                )
            }
        }

        return found
    }

    private fun extractMedicines(text: String, clause: Clause): List<SlotCandidate> {
        val found = mutableListOf<SlotCandidate>()

        for (med in MEDICINE_KEYWORDS) {
            if (ClauseSplitter.buildBoundaryRegex(med).containsMatchIn(text)) {
                found.add(
                    SlotCandidate(
                        fieldName = "medicine",
                        rawValue = med,
                        normalizedValue = med.split(" ").joinToString(" ") { w ->
                            if (w.firstOrNull()?.let { it in '\u0900'..'\u097F' } == true) w
                            else w.replaceFirstChar(Char::uppercase)
                        },
                        sourceClause = clause.rawText,
                        startIndex = clause.startIndex,
                        endIndex = clause.endIndex,
                        needsUserConfirmation = true,
                        reviewAction = ReviewAction.CONFIRM,
                        reasonForConfirmation = "Safety critical: Medicine dose and name must be confirmed by health worker."
                    )
                )
            }
        }

        // Explicit medicine statement: "दवाई: paracetamol", "दवा: PCM"
        val explicitMedRegex = Regex("(?i)(?:दवाई|दवा|dawai|dawa|medicine|goli|medication)[:\\s]+([A-Za-z0-9\u0900-\u097F]+)")
        val expMedMatch = explicitMedRegex.find(text)
        if (expMedMatch != null) {
            val medName = expMedMatch.groupValues[1].trim()
            if (medName.isNotBlank() &&
                medName.lowercase() !in NON_NAME_SINGLE_WORDS &&
                found.none { it.rawValue.equals(medName, ignoreCase = true) }
            ) {
                found.add(
                    SlotCandidate(
                        fieldName = "medicine",
                        rawValue = medName,
                        normalizedValue = if (medName.firstOrNull()?.let { it in '\u0900'..'\u097F' } == true) medName
                        else medName.replaceFirstChar(Char::uppercase),
                        sourceClause = clause.rawText,
                        startIndex = clause.startIndex,
                        endIndex = clause.endIndex,
                        needsUserConfirmation = true,
                        reviewAction = ReviewAction.CONFIRM,
                        reasonForConfirmation = "Safety critical: Medicine dose and name must be confirmed by health worker."
                    )
                )
            }
        }

        return found
    }

    private fun extractAllergies(text: String, clause: Clause): List<SlotCandidate> {
        val allergyRegex = Regex("(?i)(?:allergy|allergic|एलर्जी)\\s*(?:hai|to|se|है|से|:)?\\s*([A-Za-z\u0900-\u097F]+)")
        val match = allergyRegex.find(text)
        if (match != null) {
            val allergen = match.groupValues[1].trim()
            if (allergen.isNotBlank() && allergen.lowercase() !in NON_NAME_SINGLE_WORDS) {
                return listOf(
                    SlotCandidate(
                        fieldName = "allergy",
                        rawValue = allergen,
                        normalizedValue = allergen.replaceFirstChar(Char::uppercase),
                        sourceClause = clause.rawText,
                        startIndex = clause.startIndex,
                        endIndex = clause.endIndex,
                        needsUserConfirmation = true,
                        reviewAction = ReviewAction.CONFIRM,
                        reasonForConfirmation = "Confirm recorded allergy before prescribing medicines."
                    )
                )
            }
        }
        return emptyList()
    }

    private fun extractReferralHospital(text: String, clause: Clause): SlotCandidate? {
        val facilityKeywords = listOf(
            "district hospital", "sadar hospital", "sub center", "aiims", "uphc", "chc", "phc",
            "जिला अस्पताल", "सामुदायिक स्वास्थ्य केंद्र", "प्राथमिक स्वास्थ्य केंद्र"
        )
        for (kw in facilityKeywords) {
            if (ClauseSplitter.buildBoundaryRegex(kw).containsMatchIn(text)) {
                val formatted = if (kw.length <= 4) kw.uppercase() else kw.split(" ").joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
                return SlotCandidate(
                    fieldName = "referralHospital",
                    rawValue = kw,
                    normalizedValue = formatted,
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            }
        }

        val referRegex = Regex("(?i)(?:refer(?:red)?(?:\\s+to|\\s+kiya|\\s+bheja)?|रेफर)\\s*(?:to|kiya|किया)?[:\\s]+([A-Za-z0-9\u0900-\u097F\\s]{2,25})")
        val match = referRegex.find(text)
        if (match != null) {
            val place = match.groupValues[1].trim()
            if (place.isNotBlank()) {
                return SlotCandidate(
                    fieldName = "referralHospital",
                    rawValue = place,
                    normalizedValue = place,
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            }
        }
        return null
    }

    private fun extractHouseholdId(text: String, clause: Clause): SlotCandidate? {
        val hhRegex = Regex("(?i)(?:^|(?<=[\\s,.;:]))(?:household|ghar|makaan|parivar|घर|परिवार|मकान)(?:\\s+id|\\s+no|\\s+number|\\s+sankhya|\\s+संख्या)?[:\\s]+([A-Za-z0-9_-]+)(?=$|[\\s,.;:!?])")
        val match = hhRegex.find(text)
        if (match != null) {
            val id = match.groupValues[1]
            return SlotCandidate(
                fieldName = "householdId",
                rawValue = id,
                normalizedValue = id.uppercase(),
                sourceClause = clause.rawText,
                startIndex = clause.startIndex,
                endIndex = clause.endIndex
            )
        }
        return null
    }

    private fun extractAddress(text: String, clause: Clause): SlotCandidate? {
        val addrRegex = Regex("(?i)(?:^|(?<=[\\s,.;:]))(?:address|pata(?!\\s*(?:nahi|नहीं|chala))|gaon|village|mohalla|ward|पता(?!\\s*(?:नहीं|चला))|गाँव|गांव|मोहल्ला|वार्ड)\\s*(?:hai|है)?[:\\s]+([^.,;!\\n\u0964]+)")
        val match = addrRegex.find(text)
        if (match != null) {
            val addr = match.groupValues[1].trim()
            if (addr.length >= 2 && addr.lowercase() !in NON_NAME_SINGLE_WORDS) {
                return SlotCandidate(
                    fieldName = "address",
                    rawValue = addr,
                    normalizedValue = addr,
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            }
        }
        return null
    }

    private fun extractNotes(text: String, clause: Clause): SlotCandidate? {
        val notesRegex = Regex("(?i)(?:^|(?<=[\\s,.;:]))(?:notes?|tippani|remarks?|टिप्पणी)[:\\s]+([^.,;!\\n\u0964]+)")
        val match = notesRegex.find(text)
        if (match != null) {
            val note = match.groupValues[1].trim()
            if (note.isNotBlank()) {
                return SlotCandidate(
                    fieldName = "notes",
                    rawValue = note,
                    normalizedValue = note,
                    sourceClause = clause.rawText,
                    startIndex = clause.startIndex,
                    endIndex = clause.endIndex
                )
            }
        }
        return null
    }

    private fun deduplicateCandidates(candidates: List<SlotCandidate>): List<SlotCandidate> {
        val map = mutableMapOf<String, SlotCandidate>()
        val multiList = mutableListOf<SlotCandidate>()

        for (c in candidates) {
            if (c.fieldName in SINGLE_VALUE_SLOTS) {
                // Both valid replacements AND ASK_BACK retractions overwrite earlier candidates for the same slot
                map[c.fieldName] = c
            } else {
                multiList.add(c)
            }
        }

        return map.values.toList() + multiList
    }
}
