package com.bolform.app.domain.extractor

import com.bolform.app.data.model.ReviewAction
import com.bolform.app.data.model.SlotCandidate
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Stage 4: Resolves relative dates (aaj, kal, parso, N din pehle/baad, Devanagari equivalents)
 * into ISO-8601 (YYYY-MM-DD). Keeps visitDate fixed to referenceDate (today) so symptom
 * onset phrases like "kal se" / "parso se" map to symptomStartDate without altering visitDate.
 */
object DateResolver {

    private val ISO_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE // YYYY-MM-DD

    fun resolveDate(
        clauses: List<Clause>,
        referenceDate: LocalDate = LocalDate.now()
    ): List<SlotCandidate> {
        val candidates = mutableListOf<SlotCandidate>()

        for (clause in clauses) {
            if (clause.intent == ClauseIntent.RETRACTED_ASK_BACK) continue
            val effective = if (clause.intent == ClauseIntent.CORRECTION_WITH_REPLACEMENT && !clause.postCorrectionText.isNullOrBlank()) {
                clause.postCorrectionText
            } else {
                clause.normalizedText
            }
            val lower = effective.lowercase()

            // 1. "kal" / "कल" (yesterday symptom onset vs tomorrow follow-up)
            val kalMatch = Regex("(?i)(?:^|(?<=[\\s,.;:]))(kal|yesterday|tomorrow|कल)(?=$|[\\s,.;:!?])").find(effective)
            if (kalMatch != null) {
                val matchedWord = kalMatch.groupValues[1].lowercase()
                val isPast = matchedWord == "yesterday" ||
                    lower.contains("se") || lower.contains("tha") || lower.contains("thi") ||
                    lower.contains("hua") || lower.contains("aaya") ||
                    lower.contains("से") || lower.contains("था") || lower.contains("थी") || lower.contains("हुआ")
                val isFuture = matchedWord == "tomorrow" ||
                    lower.contains("ko") || lower.contains("aana") || lower.contains("aaega") ||
                    lower.contains("dena") || lower.contains("hoga") || lower.contains("follow up") ||
                    lower.contains("को") || lower.contains("आना") || lower.contains("होगा") || lower.contains("बुलाया")

                val targetDate = if (isFuture) referenceDate.plusDays(1) else referenceDate.minusDays(1)
                val fieldName = if (isFuture) "followUpDate" else "symptomStartDate"
                val isAmbiguous = !isPast && !isFuture

                candidates.add(
                    SlotCandidate(
                        fieldName = fieldName,
                        rawValue = kalMatch.groupValues[1],
                        normalizedValue = targetDate.format(ISO_FORMAT),
                        sourceClause = clause.rawText,
                        startIndex = clause.startIndex,
                        endIndex = clause.endIndex,
                        confidence = if (isAmbiguous) 0.65 else 0.95,
                        needsUserConfirmation = isAmbiguous,
                        reviewAction = if (isAmbiguous) ReviewAction.ASK_BACK else ReviewAction.NONE,
                        reasonForConfirmation = if (isAmbiguous) "Relative date '${kalMatch.groupValues[1]}' can mean yesterday or tomorrow — please confirm." else null
                    )
                )
            }

            // 2. "parso" / "परसों" (2 days ago symptom onset or 2 days later follow-up)
            val parsoMatch = Regex("(?i)(?:^|(?<=[\\s,.;:]))(parso|parson|day before yesterday|day after tomorrow|परसों)(?=$|[\\s,.;:!?])").find(effective)
            if (parsoMatch != null) {
                val isFuture = lower.contains("ko") || lower.contains("aana") || lower.contains("hoga") ||
                    lower.contains("after") || lower.contains("follow") || lower.contains("को") || lower.contains("आना")
                val targetDate = if (isFuture) referenceDate.plusDays(2) else referenceDate.minusDays(2)
                val fieldName = if (isFuture) "followUpDate" else "symptomStartDate"

                candidates.add(
                    SlotCandidate(
                        fieldName = fieldName,
                        rawValue = parsoMatch.groupValues[1],
                        normalizedValue = targetDate.format(ISO_FORMAT),
                        sourceClause = clause.rawText,
                        startIndex = clause.startIndex,
                        endIndex = clause.endIndex,
                        confidence = 0.85,
                        needsUserConfirmation = true,
                        reviewAction = ReviewAction.CONFIRM,
                        reasonForConfirmation = "Please confirm exact date for '${parsoMatch.groupValues[1]}'."
                    )
                )
            }

            // 3. "N din pehle" / "N days ago" / "N दिन पहले" -> symptomStartDate
            val daysAgoMatch = Regex("(?i)\\b(\\d+)\\s*(?:din|days|day|दिन)\\s*(?:pehle|pahle|ago|पहले)\\b").find(effective)
            if (daysAgoMatch != null) {
                val nDays = daysAgoMatch.groupValues[1].toLongOrNull() ?: 1L
                val targetDate = referenceDate.minusDays(nDays)
                candidates.add(
                    SlotCandidate(
                        fieldName = "symptomStartDate",
                        rawValue = daysAgoMatch.value,
                        normalizedValue = targetDate.format(ISO_FORMAT),
                        sourceClause = clause.rawText,
                        startIndex = clause.startIndex,
                        endIndex = clause.endIndex,
                        confidence = 0.95
                    )
                )
            }

            // 4. "N din baad" / "N days later" / "N दिन बाद" -> followUpDate
            val daysLaterMatch = Regex("(?i)\\b(\\d+)\\s*(?:din|days|day|दिन)\\s*(?:baad|bad|later|after|बाद)\\b").find(effective)
            if (daysLaterMatch != null) {
                val nDays = daysLaterMatch.groupValues[1].toLongOrNull() ?: 1L
                val targetDate = referenceDate.plusDays(nDays)
                candidates.add(
                    SlotCandidate(
                        fieldName = "followUpDate",
                        rawValue = daysLaterMatch.value,
                        normalizedValue = targetDate.format(ISO_FORMAT),
                        sourceClause = clause.rawText,
                        startIndex = clause.startIndex,
                        endIndex = clause.endIndex,
                        confidence = 0.95
                    )
                )
            }

            // 5. Explicit date (DD/MM/YYYY, DD-MM-YYYY, or YYYY-MM-DD) for follow-up or visitDate
            val dmyMatch = Regex("\\b(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4})\\b").find(effective)
            val isoMatch = Regex("\\b(\\d{4})-(\\d{1,2})-(\\d{1,2})\\b").find(effective)
            val parsedExplicit: Pair<String, LocalDate>? = when {
                isoMatch != null -> {
                    try {
                        val y = isoMatch.groupValues[1].toInt()
                        val m = isoMatch.groupValues[2].toInt()
                        val d = isoMatch.groupValues[3].toInt()
                        isoMatch.value to LocalDate.of(y, m, d)
                    } catch (_: Exception) { null }
                }
                dmyMatch != null -> {
                    try {
                        val d = dmyMatch.groupValues[1].toInt()
                        val m = dmyMatch.groupValues[2].toInt()
                        val y = dmyMatch.groupValues[3].toInt()
                        dmyMatch.value to LocalDate.of(y, m, d)
                    } catch (_: Exception) { null }
                }
                else -> null
            }

            if (parsedExplicit != null) {
                val (rawDate, parsedDate) = parsedExplicit
                val isFollowUp = lower.contains("follow") || lower.contains("अगली") || lower.contains("agli") || lower.contains("फॉलो")
                val isVisitDate = lower.contains("visit") || lower.contains("tarikh") || lower.contains("date") ||
                    lower.contains("विजिट") || lower.contains("विज़िट") || lower.contains("डेट") || lower.contains("तारीख")
                if (isFollowUp) {
                    candidates.add(
                        SlotCandidate(
                            fieldName = "followUpDate",
                            rawValue = rawDate,
                            normalizedValue = parsedDate.format(ISO_FORMAT),
                            sourceClause = clause.rawText,
                            startIndex = clause.startIndex,
                            endIndex = clause.endIndex,
                            confidence = 1.0
                        )
                    )
                } else if (isVisitDate) {
                    candidates.add(
                        SlotCandidate(
                            fieldName = "visitDate",
                            rawValue = rawDate,
                            normalizedValue = parsedDate.format(ISO_FORMAT),
                            sourceClause = clause.rawText,
                            startIndex = clause.startIndex,
                            endIndex = clause.endIndex,
                            confidence = 1.0
                        )
                    )
                }
            }
        }

        // Default visitDate to referenceDate (today) only if no explicit visitDate was dictated
        if (candidates.none { it.fieldName == "visitDate" }) {
            candidates.add(
                SlotCandidate(
                    fieldName = "visitDate",
                    rawValue = referenceDate.format(ISO_FORMAT),
                    normalizedValue = referenceDate.format(ISO_FORMAT),
                    sourceClause = "Visit Date (Today)",
                    startIndex = 0,
                    endIndex = 0,
                    confidence = 1.0
                )
            )
        }

        return candidates
    }
}
