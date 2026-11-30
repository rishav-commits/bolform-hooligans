package com.bolform.app.domain.stt

import android.util.Log

/**
 * FSM-based comma-free speech segmentation engine.
 *
 * Converts a raw spoken transcript (no commas needed) into a map of
 * field label → spoken value by detecting field labels as natural delimiters.
 *
 * Example:
 *   Input:  "name john doe age twenty five blood pressure one twenty over eighty"
 *   Output: {"name"="john doe", "age"="twenty five", "blood pressure"="one twenty over eighty"}
 *
 * Labels can be single words ("name", "age") or multi-word phrases ("blood pressure", "date of birth").
 * Multi-word labels are tried first (longest-match wins).
 */
class SpeechSegmentationEngine {

    private enum class State { WAIT_LABEL, COLLECT_VALUE }

    companion object {
        /** All canonical label variants (English + common Hinglish spoken synonyms). */
        val DEFAULT_LABELS: Set<String> = setOf(
            // Patient identity
            "name", "patient name", "marij ka naam", "naam",
            "मरीज का नाम", "मरीज़ का नाम", "रोगी का नाम", "नाम",
            "age", "umar", "aayu", "age years", "उम्र", "उमर", "आयु",
            "gender", "ling", "जेंडर", "लिंग",
            "mobile", "mobile number", "phone", "phone number", "mobile no", "मोबाइल", "मोबाइल नंबर",
            "household id", "household", "ghar id", "हाउसहोल्ड आईडी",
            "address", "pata", "पता",

            // Vitals
            "blood pressure", "bp", "rakta chap", "बीपी", "रक्तचाप", "ब्लड प्रेशर",
            "systolic", "bp systolic", "systolic bp",
            "diastolic", "bp diastolic", "diastolic bp",
            "temperature", "bukhar", "temp", "टेंपरेचर", "टेम्परेचर", "तापमान", "बुखार",
            "pulse", "pulse rate", "naadi", "पल्स", "नाड़ी",
            "oxygen", "spo2", "oxygen level", "oximeter", "ऑक्सीजन",
            "weight", "wajan", "वजन", "वज़न",
            "height", "lambai", "लंबाई", "ऊंचाई",
            "sugar", "blood sugar", "glucose", "शुगर",

            // Visit info
            "visit date", "tithi", "date", "विजिट डेट", "विज़िट डेट", "तारीख",
            "follow up", "follow up date", "agle baar", "फॉलोअप डेट", "अगली तारीख",
            "referral", "referral hospital", "refer", "रेफर", "रेफरल",
            "immunization", "tika", "vaccine", "टीका", "टीकाकरण",
            "pregnancy", "pregnancy status", "garbhvati", "गर्भवती",

            // Clinical
            "symptoms", "takleef", "complaints", "cheef complaint", "लक्षण", "समस्या", "तकलीफ",
            "medicines", "dawa", "medicine", "medicines given", "दवा", "दवाई",
            "allergies", "allergy", "एलर्जी",
            "notes", "note", "remarks", "observation", "नोट्स"
        )

        /**
         * Sorted descending by token count so longer phrases are matched first.
         * Pre-computed once at class-load time.
         */
        private val SORTED_LABELS: List<String> by lazy {
            DEFAULT_LABELS.sortedByDescending { it.split(" ").size }
        }
    }

    private fun safeLog(msg: String) {
        try {
            Log.d("SpeechFSM", msg)
        } catch (_: Throwable) {
            // Ignore in JVM unit tests where android.util.Log is not mocked
        }
    }

    /**
     * Segments [transcript] into a field→value map.
     *
     * @param transcript  The raw spoken string from STT.
     * @param customLabels Optional extra labels (e.g., from the specific form's fieldDefs).
     *                     Merged with DEFAULT_LABELS automatically.
     * @return A map of normalized label → trimmed spoken value.
     */
    fun segment(
        transcript: String,
        customLabels: Set<String> = emptySet()
    ): Map<String, String> {
        val allLabels = (DEFAULT_LABELS + customLabels)
            .map { it.trim().lowercase() }
            .toSet()

        // Sort descending by word count so "blood pressure" matches before "blood"
        val sortedLabels = allLabels.sortedByDescending { it.split(" ").size }

        val tokens = transcript.trim().lowercase().split("\\s+".toRegex()).filter { it.isNotBlank() }
        val result = mutableMapOf<String, String>()

        var state = State.WAIT_LABEL
        var currentLabel = ""
        val valueBuffer = StringBuilder()

        var i = 0
        while (i < tokens.size) {
            val matchedLabel = findLabelAt(tokens, i, sortedLabels)

            when (state) {
                State.WAIT_LABEL -> {
                    if (matchedLabel != null) {
                        currentLabel = matchedLabel
                        state = State.COLLECT_VALUE
                        i += matchedLabel.split(" ").size // skip the label tokens
                    } else {
                        i++ // skip non-label token before first label
                    }
                }

                State.COLLECT_VALUE -> {
                    if (matchedLabel != null) {
                        // Close previous field
                        val value = valueBuffer.toString().trim()
                        if (value.isNotEmpty()) {
                            result[currentLabel] = value
                            safeLog("Segmented: '$currentLabel' = '$value'")
                        }
                        valueBuffer.clear()
                        // Open new field
                        currentLabel = matchedLabel
                        i += matchedLabel.split(" ").size
                    } else {
                        valueBuffer.append(tokens[i]).append(' ')
                        i++
                    }
                }
            }
        }

        // Flush the last field
        if (state == State.COLLECT_VALUE && currentLabel.isNotEmpty()) {
            val value = valueBuffer.toString().trim()
            if (value.isNotEmpty()) {
                result[currentLabel] = value
                safeLog("Segmented (flush): '$currentLabel' = '$value'")
            }
        }

        safeLog("Total segmented fields: ${result.size}")
        return result
    }

    /**
     * Tries to match the longest possible label starting at token index [startIdx].
     * Returns the matched label string (lowercase, as registered) or null.
     */
    private fun findLabelAt(
        tokens: List<String>,
        startIdx: Int,
        sortedLabels: List<String>
    ): String? {
        for (label in sortedLabels) {
            val labelWords = label.split(" ")
            val endIdx = startIdx + labelWords.size
            if (endIdx > tokens.size) continue
            val candidate = tokens.subList(startIdx, endIdx).joinToString(" ")
            if (candidate == label) return label
        }
        return null
    }
}
