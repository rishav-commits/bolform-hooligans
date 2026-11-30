package com.bolform.app.domain.extractor

enum class ClauseIntent {
    /** Normal factual statement. */
    NORMAL,
    /** Self-correction with a replacement value (e.g., "140/90 nahi actually 120/80"). */
    CORRECTION_WITH_REPLACEMENT,
    /** Correction / retraction without a replacement value (e.g., "BP galat hai", "naam nahi") -> ASK_BACK. */
    RETRACTED_ASK_BACK,
    /** Explicit unknown / doubt marker (e.g., "pata nahi", "shayad", "yaad nahi") -> ASK_BACK. */
    UNCERTAIN_ASK_BACK,
    /** Approximate qualifier (e.g., "lagbhag 45", "around 100") -> CONFIRM. */
    APPROXIMATE_CONFIRM,
    /** Explicit worker/patient confirmation (e.g., "haan sahi hai", "pakka", "confirm"). */
    CONFIRMED,
    /** Medical negation of symptoms/conditions (e.g., "koi taklif nahi hai", "bukhar nahi hai"). */
    SYMPTOM_NEGATION
}

data class Clause(
    val rawText: String,
    val normalizedText: String,
    val startIndex: Int,
    val endIndex: Int,
    val intent: ClauseIntent = ClauseIntent.NORMAL,
    val hasCorrection: Boolean = false,
    val correctionMarker: String? = null,
    val preCorrectionText: String? = null,
    val postCorrectionText: String? = null,
    val signalMarker: String? = null,
    val isExplicitlyConfirmed: Boolean = false,
    val isUncertain: Boolean = false,
    val isApproximate: Boolean = false,
    val isNegated: Boolean = false
)

/**
 * Stage 2: Splits text into clauses with exact offsets and classifies phrase intents:
 * - Self-correction markers (sorry, nahi actually, mera matlab, galat, badlo...)
 * - Retraction without replacement -> ASK_BACK
 * - Uncertainty / unknown markers (pata nahi, shayad, yaad nahi...) -> ASK_BACK
 * - Approximate markers (lagbhag, karib, approx...) -> CONFIRM
 * - Explicit confirmation markers (sahi hai, pakka, confirm, haan...) -> CONFIRMED
 * - Symptom/condition negations (koi taklif nahi hai, bukhar nahi hai...) -> SYMPTOM_NEGATION
 */
object ClauseSplitter {

    // Ordered longest-first so multi-word phrases match before single tokens
    val CORRECTION_MARKERS = listOf(
        // Multi-word Hinglish / Hindi / English corrections
        "nahi nahi", "nahi actually", "nahi sorry", "arre nahi", "are nahi", "arey nahi",
        "mera matlab", "galat bol diya", "galat likh diya", "galat ho gaya", "galat hai",
        "galti se bol diya", "galti se", "maaf kijiye", "maaf karna", "maaf kijiyega",
        "let me correct", "i mean", "hold on", "ek minute", "ek second",
        "is ki jagah", "iski jagah", "iske bajay", "iske badle",
        "change karo", "change kar do", "badal do", "badlo", "sahi karo", "theek karo",
        "woh nahi", "wo nahi", "ye nahi", "yeh nahi", "dobara likho", "phir se", "fir se",
        // Devanagari multi-word corrections
        "मेरा मतलब", "माफ़ कीजिए", "माफ कीजिए", "माफ़ करना", "गलत बोल दिया",
        "गलत हो गया", "गलत है", "गलती से", "एक मिनट", "बदल दो", "इसके बदले",
        "नहीं नहीं", "अरे नहीं", "वो नहीं", "ये नहीं", "फिर से", "दोबारा लिखो",
        // Single-word corrections
        "actually", "sorry", "correction", "corrected", "replace", "ruko", "rukiye",
        "wait", "galat", "nahi",
        "सॉरी", "एक्चुअली", "गलत", "रुको", "रुकिए", "बदलो", "सुधार", "नहीं"
    )

    // Phrases signaling unknown / missing / too uncertain -> ASK_BACK
    val UNCERTAINTY_ASK_BACK_MARKERS = listOf(
        "pata nahi", "nahi pata", "maloom nahi", "malum nahi", "nahi maloom", "nahi malum",
        "yaad nahi", "yad nahi", "nahi yaad", "bhool gaya", "bhool gayi", "bhul gaya", "bhul gayi",
        "khabar nahi", "confirm nahi", "pakka nahi", "sure nahi", "clear nahi", "spasht nahi",
        "samajh nahi aaya", "sunai nahi diya", "dobara puchna", "puchna padega", "puchna hai",
        "check nahi kiya", "naapa nahi", "dekha nahi", "btaya nahi", "bataya nahi",
        "don't know", "dont know", "not sure", "unsure", "not known", "unknown",
        "unclear", "doubtful", "confused", "ho sakta hai", "shayad", "maybe", "doubt", "guess",
        // Devanagari uncertainty
        "पता नहीं", "नहीं पता", "मालूम नहीं", "नहीं मालूम", "याद नहीं", "नहीं याद",
        "भूल गया", "भूल गई", "पक्का नहीं", "कन्फर्म नहीं", "साफ नहीं", "स्पष्ट नहीं",
        "पूछना पड़ेगा", "चेक नहीं किया", "नापा नहीं", "बताया नहीं", "शायद", "संदेह"
    )

    // Phrases signaling approximate value -> CONFIRM (worker double-checks)
    val APPROXIMATE_CONFIRM_MARKERS = listOf(
        "lagbhag", "karib", "kareeb", "aaspas", "aas paas", "aas-paas",
        "andaza", "andajan", "approximately", "approx", "around", "about", "nearly", "roughly",
        "लगभग", "करीब", "क़रीब", "आसपास", "अंदाज़न", "अंदाजन"
    )

    // Phrases signaling explicit confirmation -> CONFIRMED
    val CONFIRMATION_MARKERS = listOf(
        "bilkul sahi", "ji haan", "ji ha", "theek hai", "thik hai", "sahi hai",
        "confirm hai", "pakka hai", "check kar liya", "bilkul", "pakka",
        "confirmed", "confirm", "verified", "correct", "right", "haan", "han", "ji",
        "yes", "okay", "ok",
        // Devanagari confirmations
        "बिल्कुल सही", "जी हाँ", "जी हां", "ठीक है", "सही है", "पक्का है",
        "बिल्कुल", "पक्का", "कन्फर्म", "सही", "हाँ", "हां"
    )

    // Negated medical/symptom conditions (these are valid clinical negatives, NOT slot retractions!)
    val SYMPTOM_NEGATION_PATTERNS = listOf(
        "koi taklif nahi", "koi takleef nahi", "koi samasya nahi", "koi dikkat nahi",
        "koi bimari nahi", "koi lakshan nahi", "koi problem nahi", "koi dard nahi",
        "koi allergy nahi", "koi dawai nahi", "kuch nahi hua", "sab theek hai", "sab normal hai",
        "no symptoms", "no symptom", "no problem", "no complaints", "no fever", "no cough",
        "no cold", "no pain", "no vomiting", "no diarrhea", "no allergy", "not pregnant",
        "pregnant nahi", "garbhvati nahi", "allergy nahi", "bukhar nahi", "khasi nahi",
        "sardi nahi", "dard nahi", "ulti nahi", "dast nahi", "chakkar nahi", "sugar nahi",
        "bp nahi", "bimari nahi", "taklif nahi", "dikkat nahi", "samasya nahi",
        // Devanagari symptom negations
        "कोई तकलीफ नहीं", "कोई दिक्कत नहीं", "कोई समस्या नहीं", "कोई बीमारी नहीं",
        "कोई लक्षण नहीं", "सब ठीक है", "सब सामान्य है",
        "बुखार नहीं", "खांसी नहीं", "खाँसी नहीं", "जुकाम नहीं", "सर्दी नहीं",
        "दर्द नहीं", "उल्टी नहीं", "दस्त नहीं", "चक्कर नहीं", "एलर्जी नहीं", "गर्भवती नहीं"
    )

    private val FILLER_ONLY_WORDS = setOf(
        "hai", "hain", "tha", "thi", "the", "ho", "hua", "hui", "hoga", "hogi",
        "karo", "kijiye", "karna", "dena", "lena", "bol", "diya", "liya", "gaya", "gayi",
        "is", "was", "are", "were", "be", "it", "that", "this", "please", "pls",
        "है", "हैं", "था", "थी", "थे", "हो", "हुआ", "हुई", "करो", "कीजिए", "गया", "गयी", "गई"
    )

    fun buildBoundaryRegex(phrase: String): Regex {
        val escaped = Regex.escape(phrase)
        return Regex("(?i)(?:^|(?<=[\\s,.;:!?()'\"/\\-\u0964\u0965]))$escaped(?=$|[\\s,.;:!?()'\"/\\-\u0964\u0965])")
    }

    // Field anchor phrases used to segment comma-free continuous dictation into isolated clauses.
    // Ordered longest-first so multi-word anchors match before single words.
    private val FIELD_SPLIT_ANCHORS = listOf(
        // Multi-word Hindi/Devanagari & Hinglish anchors
        "मरीज का नाम", "मरीज़ का नाम", "रोगी का नाम", "पेशेंट का नाम",
        "marij ka naam", "mareez ka naam", "rogi ka naam", "patient name",
        "विजिट डेट", "विज़िट डेट", "विजिट की तारीख", "visit date",
        "फॉलोअप डेट", "फॉलो अप डेट", "अगली तारीख", "follow up date", "follow-up date", "followup date",
        "ब्लड प्रेशर", "blood pressure", "रक्तचाप",
        "ब्लड शुगर", "blood sugar",
        "मोबाइल नंबर", "फ़ोन नंबर", "फोन नंबर", "mobile number", "phone number",
        "हाउसहोल्ड आईडी", "household id",
        "प्रेग्नेंसी स्टेटस", "pregnancy status",
        "इम्यूनाइजेशन स्टेटस", "immunization status",
        "रेफरल हॉस्पिटल", "referral hospital", "referral facility",
        // Single-word Hindi/Devanagari & Hinglish/English anchors
        "मरीज", "मरीज़", "रोगी", "पेशेंट",
        "उम्र", "उमर", "आयु", "umar", "aayu", "age",
        "जेंडर", "जैंडर", "जेन्डर", "जैन्डर", "लिंग", "gender",
        "बीपी", "bp", "rakhtchap",
        "टेंपरेचर", "टेम्परेचर", "तापमान", "बुखार", "temperature", "temp", "tapman",
        "पल्स", "नाड़ी", "धड़कन", "pulse",
        "ऑक्सीजन", "oxygen", "spo2",
        "वजन", "वज़न", "weight", "wajan", "vajan",
        "लंबाई", "ऊंचाई", "height", "lambai",
        "शुगर", "sugar", "glucose",
        "तारीख", "tarikh", "डेट",
        "लक्षण", "समस्या", "तकलीफ", "symptoms",
        "दवाई", "दवा", "medicines", "dawai", "dawa",
        "एलर्जी", "allergies", "allergy",
        "गर्भवती", "garbhvati",
        "टीकाकरण", "टीका", "immunization",
        "रेफर", "referral",
        "पता", "address",
        "नोट्स", "notes"
    )

    private val ANCHOR_SPLIT_REGEX: Regex by lazy {
        val alternation = FIELD_SPLIT_ANCHORS
            .sortedByDescending { it.length }
            .joinToString("|") { Regex.escape(it) }
        // Split right BEFORE a field anchor when preceded by whitespace (and not at start of string)
        Regex("(?i)(?<=\\s)(?=(?:$alternation)(?=$|[\\s:：,.;!?\\d]))")
    }

    fun split(rawTranscript: String): List<Clause> {
        if (rawTranscript.isBlank()) return emptyList()

        val normalized = HinglishNormalizer.normalize(rawTranscript)
        val clauses = mutableListOf<Clause>()

        // Split by sentence terminators (including Devanagari danda) or comma/semicolon/newline, preserving decimal numbers (e.g. 101.4)
        val delimiterPattern = Regex("(?<=[!?,;\\n\u0964\u0965])\\s*|(?<=\\.)(?![0-9])\\s*")
        val punctuatedParts = normalized.split(delimiterPattern)

        // Further split comma-free parts at known field-label anchors so each field gets its own clean sourceClause
        val rawParts = punctuatedParts.flatMap { part ->
            val trimmed = part.trim()
            if (trimmed.isEmpty()) emptyList()
            else trimmed.split(ANCHOR_SPLIT_REGEX)
        }

        var runningOffset = 0
        for (part in rawParts) {
            val trimmed = part.trim()
            if (trimmed.isEmpty()) continue

            val startIndex = normalized.indexOf(trimmed, runningOffset).coerceAtLeast(runningOffset)
            val endIndex = startIndex + trimmed.length
            runningOffset = endIndex

            clauses.add(classifyClause(trimmed, startIndex, endIndex))
        }

        return clauses
    }

    private fun classifyClause(trimmed: String, startIndex: Int, endIndex: Int): Clause {
        val lower = trimmed.lowercase()

        // 1. Check uncertainty / unknown ("pata nahi", "shayad", "yaad nahi") BEFORE generic "nahi"
        for (marker in UNCERTAINTY_ASK_BACK_MARKERS) {
            val match = buildBoundaryRegex(marker).find(trimmed)
            if (match != null) {
                return Clause(
                    rawText = trimmed,
                    normalizedText = trimmed,
                    startIndex = startIndex,
                    endIndex = endIndex,
                    intent = ClauseIntent.UNCERTAIN_ASK_BACK,
                    signalMarker = marker,
                    isUncertain = true
                )
            }
        }

        // 2. Check medical / symptom negation ("koi taklif nahi hai", "bukhar nahi hai") BEFORE correction "nahi"
        val isSymptomNegation = SYMPTOM_NEGATION_PATTERNS.any { pattern ->
            buildBoundaryRegex(pattern).containsMatchIn(lower)
        }
        if (isSymptomNegation) {
            return Clause(
                rawText = trimmed,
                normalizedText = trimmed,
                startIndex = startIndex,
                endIndex = endIndex,
                intent = ClauseIntent.SYMPTOM_NEGATION,
                isNegated = true
            )
        }

        // 3. Check explicit self-correction markers
        for (marker in CORRECTION_MARKERS) {
            val match = buildBoundaryRegex(marker).find(trimmed)
            if (match != null) {
                val preText = trimmed.substring(0, match.range.first).trim()
                val postText = trimmed.substring(match.range.last + 1).trim()

                // For bare "nahi"/"नहीं" at the very end (only filler after it) with NO strong correction word,
                // determine whether it's a medical negation ("pregnant nahi hai") or a retraction ("BP 140/90 nahi hai")
                val meaningfulPost = hasMeaningfulTokens(postText)

                if ((marker == "nahi" || marker == "नहीं") && !meaningfulPost) {
                    // Check if preText has a non-numeric clinical/symptom word without a numeric anchor -> treat as negation, else retraction ask-back
                    val hasDigitOrIdentity = Regex("\\d|\\b(?:naam|name|नाम|umar|age|उम्र|bp|बीपी|mobile|फोन|wajan|weight|sugar)\\b", RegexOption.IGNORE_CASE)
                        .containsMatchIn(preText)
                    if (!hasDigitOrIdentity) {
                        return Clause(
                            rawText = trimmed,
                            normalizedText = trimmed,
                            startIndex = startIndex,
                            endIndex = endIndex,
                            intent = ClauseIntent.SYMPTOM_NEGATION,
                            isNegated = true
                        )
                    }
                }

                // If there is a second correction marker right inside postText (e.g. "nahi, sorry 52 saal"),
                // strip leading correction markers from postText so replacement extraction sees the clean value.
                val cleanedPost = stripLeadingCorrectionMarkers(postText)
                val finalHasReplacement = hasMeaningfulTokens(cleanedPost)

                val intent = if (finalHasReplacement) {
                    ClauseIntent.CORRECTION_WITH_REPLACEMENT
                } else {
                    ClauseIntent.RETRACTED_ASK_BACK
                }

                return Clause(
                    rawText = trimmed,
                    normalizedText = trimmed,
                    startIndex = startIndex,
                    endIndex = endIndex,
                    intent = intent,
                    hasCorrection = true,
                    correctionMarker = marker,
                    preCorrectionText = preText,
                    postCorrectionText = cleanedPost,
                    signalMarker = marker
                )
            }
        }

        // 4. Check approximate markers ("lagbhag", "approx", "karib")
        for (marker in APPROXIMATE_CONFIRM_MARKERS) {
            if (buildBoundaryRegex(marker).containsMatchIn(trimmed)) {
                return Clause(
                    rawText = trimmed,
                    normalizedText = trimmed,
                    startIndex = startIndex,
                    endIndex = endIndex,
                    intent = ClauseIntent.APPROXIMATE_CONFIRM,
                    signalMarker = marker,
                    isApproximate = true
                )
            }
        }

        // 5. Check explicit confirmation markers ("sahi hai", "pakka", "theek hai", "confirm")
        for (marker in CONFIRMATION_MARKERS) {
            if (buildBoundaryRegex(marker).containsMatchIn(trimmed)) {
                return Clause(
                    rawText = trimmed,
                    normalizedText = trimmed,
                    startIndex = startIndex,
                    endIndex = endIndex,
                    intent = ClauseIntent.CONFIRMED,
                    signalMarker = marker,
                    isExplicitlyConfirmed = true
                )
            }
        }

        return Clause(
            rawText = trimmed,
            normalizedText = trimmed,
            startIndex = startIndex,
            endIndex = endIndex,
            intent = ClauseIntent.NORMAL
        )
    }

    private fun hasMeaningfulTokens(text: String): Boolean {
        if (text.isBlank()) return false
        val tokens = text.split(Regex("[\\s,.;:!?()\"'/\\-\u0964\u0965]+"))
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
        return tokens.any { it !in FILLER_ONLY_WORDS }
    }

    private fun stripLeadingCorrectionMarkers(text: String): String {
        var result = text.trim()
        var changed = true
        while (changed && result.isNotEmpty()) {
            changed = false
            for (marker in CORRECTION_MARKERS) {
                val leadingRegex = Regex("(?i)^[,;:\\s-]*" + Regex.escape(marker) + "(?=$|[\\s,.;:!?])[,;:\\s-]*")
                val m = leadingRegex.find(result)
                if (m != null) {
                    result = result.substring(m.range.last + 1).trim()
                    changed = true
                    break
                }
            }
        }
        return result
    }
}
