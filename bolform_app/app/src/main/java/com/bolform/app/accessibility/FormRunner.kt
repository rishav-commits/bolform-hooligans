package com.bolform.app.accessibility

import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import com.bolform.app.data.entity.FieldDefinition
import com.bolform.app.data.entity.FillJob
import com.bolform.app.data.entity.FormProfile
import com.bolform.app.data.model.CanonicalRecord
import com.bolform.app.transport.TransportResult
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Screen-by-Screen FSM for filling and advancing through forms.
 * Debounces content updates (150-200ms) and enforces 5s watchdog timeout per step.
 */
class FormRunner(
    private val screenReader: ScreenReader = ScreenReader(),
    private val widgetHandler: WidgetHandler = WidgetHandler(),
    private val gson: Gson = Gson()
) {

    private val STEP_WATCHDOG_MS = 5000L
    private val DEBOUNCE_SETTLE_MS = 180L

    suspend fun executeFill(
        job: FillJob,
        profile: FormProfile,
        record: CanonicalRecord,
        rootNodeProvider: () -> AccessibilityNodeInfo?,
        allWindowRootsProvider: () -> List<AccessibilityNodeInfo> = { listOfNotNull(rootNodeProvider()) },
        onBeforeSave: suspend () -> Unit
    ): TransportResult {
        val fieldDefs: List<FieldDefinition> = try {
            val listType = object : TypeToken<List<FieldDefinition>>() {}.type
            gson.fromJson(profile.fieldsJson, listType) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }

        val visitedFieldIds = mutableSetOf<String>()
        val attemptedFieldIds = mutableSetOf<String>()
        var screenStep = 0
        val maxScreens = 25
        val startTime = System.currentTimeMillis()

        while (screenStep < maxScreens) {
            screenStep++

            // Settle window debounce
            delay(DEBOUNCE_SETTLE_MS)

            val root = rootNodeProvider()
                ?: return TransportResult.NeedsAttention("Screen_$screenStep", "Accessibility root node is null.")

            val preScreenSig = screenReader.computeScreenSignature(root)
            Log.d("BolFormCrawler", "Screen $screenStep pkg=${root.packageName} sig=${preScreenSig.take(80)}")

            // 1. Scan & fill ONE fresh field at a time with bounded scrolling on the current screen
            var screenHadFields = false
            var scrollAttempts = 0
            val maxScrollsPerScreen = 8

            while (scrollAttempts <= maxScrollsPerScreen) {
                var filledInThisViewport = false

                // Inner loop: always re-fetch fresh rootNodeProvider() before EACH field
                // so keyboard popups or layout passes never leave stale AccessibilityNodeInfo references
                while (true) {
                    val freshRoot = rootNodeProvider() ?: break
                    val visibleFields = screenReader.scanVisibleFields(freshRoot, fieldDefs)
                    if (visibleFields.isNotEmpty()) screenHadFields = true

                    val nextDetected = visibleFields.firstOrNull { detected ->
                        val fId = detected.fieldDef.fieldId
                        fId !in visitedFieldIds && fId !in attemptedFieldIds &&
                            detected.interactiveNode.isVisibleToUser &&
                            resolveFieldValue(detected.fieldDef, record) != null
                    } ?: break

                    val field = nextDetected.fieldDef
                    val valueToFill = resolveFieldValue(field, record)!!
                    attemptedFieldIds.add(field.fieldId)

                    Log.d("BolFormCrawler", "Filling '${field.labelText}' (${field.widgetType}) = '$valueToFill'")
                    var verified = widgetHandler.fillAndVerify(
                        detected = nextDetected,
                        valueToSet = valueToFill,
                        rootNode = rootNodeProvider,
                        allWindowRoots = allWindowRootsProvider
                    )
                    if (!verified) {
                        // One retry with a brand-new node reference
                        delay(250)
                        val retryRoot = rootNodeProvider()
                        val retryDetected = retryRoot?.let {
                            screenReader.scanVisibleFields(it, listOf(field)).firstOrNull()
                        }
                        if (retryDetected != null) {
                            verified = widgetHandler.fillAndVerify(
                                detected = retryDetected,
                                valueToSet = valueToFill,
                                rootNode = rootNodeProvider,
                                allWindowRoots = allWindowRootsProvider
                            )
                        }
                    }

                    if (verified) {
                        visitedFieldIds.add(field.fieldId)
                        filledInThisViewport = true
                    } else {
                        Log.w("BolFormCrawler", "Verify failed for '${field.labelText}', continuing form...")
                    }
                    delay(300) // Paced so user visibly sees each field filled on screen
                }

                // Scroll forward to reveal remaining fields on this screen
                val currentRoot = rootNodeProvider() ?: break
                val scrollable = findScrollableNode(currentRoot)
                if (scrollable != null) {
                    val scrolled = scrollable.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                    if (!scrolled) break
                    delay(300)
                    scrollAttempts++
                } else {
                    break
                }
            }

            val postFillRoot = rootNodeProvider()
                ?: return TransportResult.NeedsAttention("Screen_$screenStep", "Accessibility root node became null.")

            // 2. Check if Save / Finish button is present on this screen (exact button match)
            val saveButton = NodeActionHelper.findClickableByExactText(postFillRoot, "Save Form")
                ?: NodeActionHelper.findClickableByExactText(postFillRoot, "Save and Exit")
                ?: NodeActionHelper.findClickableByExactText(postFillRoot, "Save")
                ?: NodeActionHelper.findClickableByExactText(postFillRoot, "Finish")

            val nextButton = NodeActionHelper.findClickableByExactText(postFillRoot, "Next")
                ?: NodeActionHelper.findClickableByExactText(postFillRoot, "Aage")
                ?: NodeActionHelper.findClickableByExactText(postFillRoot, ">")

            if (saveButton != null && nextButton == null) {
                // All screens & fields on this form are filled, ready to save!
                onBeforeSave() // Transition to VERIFYING in Room BEFORE tapping save

                NodeActionHelper.clickNode(saveButton)
                delay(2000) // Keep target app visible briefly so user sees the saved state

                val fillDuration = System.currentTimeMillis() - startTime
                return TransportResult.Success(fillMs = fillDuration, verifyMs = 250L)
            }

            // 3. If on a dashboard / landing screen (no form fields & no Next/Save), look for form entry CTA
            if (!screenHadFields && nextButton == null && saveButton == null) {
                val entryButton = NodeActionHelper.findNodeByText(postFillRoot, "Fill Blank Form — Beneficiary Visit")
                    ?: NodeActionHelper.findNodeByText(postFillRoot, "Fill Blank Form")
                    ?: NodeActionHelper.findNodeByText(postFillRoot, "New Beneficiary Visit Form")
                    ?: NodeActionHelper.findNodeByText(postFillRoot, "New Form")
                    ?: NodeActionHelper.findNodeByText(postFillRoot, "Start Form")
                    ?: NodeActionHelper.findNodeByText(postFillRoot, "Add Visit")

                if (entryButton != null) {
                    NodeActionHelper.clickNode(entryButton)
                    val entered = withTimeoutOrNull(STEP_WATCHDOG_MS) {
                        var newSig = preScreenSig
                        while (newSig == preScreenSig) {
                            delay(200)
                            val newRoot = rootNodeProvider() ?: continue
                            newSig = screenReader.computeScreenSignature(newRoot)
                        }
                        true
                    }
                    if (entered == true) continue
                }
            }

            if (nextButton == null) {
                // No next or save button found
                val err = screenReader.captureOnScreenError(postFillRoot)
                return TransportResult.NeedsAttention("Screen_$screenStep", err ?: "Neither Next nor Save button found.")
            }

            // Advance to next screen with 5s watchdog
            NodeActionHelper.clickNode(nextButton)

            val advanced = withTimeoutOrNull(STEP_WATCHDOG_MS) {
                var newSig = preScreenSig
                while (newSig == preScreenSig) {
                    delay(200)
                    val newRoot = rootNodeProvider() ?: continue
                    newSig = screenReader.computeScreenSignature(newRoot)
                }
                true
            }

            if (advanced != true) {
                // Step was rejected (screen signature did not advance)
                val err = screenReader.captureOnScreenError(rootNodeProvider())
                return TransportResult.NeedsAttention(
                    "Next_Rejected_Screen_$screenStep",
                    err ?: "Screen did not advance after tapping Next within 5s watchdog."
                )
            }
        }

        return TransportResult.NeedsAttention("MaxScreens", "Exceeded maximum supported form steps ($maxScreens).")
    }

    /**
     * Builds an enriched [CanonicalRecord] by overlaying values from the FSM-segmented [fieldMap]
     * (produced by [com.bolform.app.domain.stt.SpeechSegmentationEngine]) onto [baseRecord].
     *
     * Keys in [fieldMap] are lowercase spoken label strings (e.g. "blood pressure", "age").
     * They are matched against [FieldDefinition.labelText] (case-insensitive) with canonical
     * field name as a fallback. The returned record is then passed to [executeFill] so all
     * existing scroll/retry logic is reused automatically.
     */
    fun buildEnrichedRecord(
        baseRecord: CanonicalRecord,
        fieldDefs: List<FieldDefinition>,
        fieldMap: Map<String, String>
    ): CanonicalRecord {
        if (fieldMap.isEmpty()) return baseRecord

        // Helper: find spoken value for a fieldDef (labelText match, then canonicalField match)
        fun findValue(canonicalField: String): String? {
            val def = fieldDefs.firstOrNull { it.canonicalField == canonicalField } ?: return null
            val labelKey = def.labelText.trim().lowercase()
            return fieldMap[labelKey]
                ?: fieldMap[canonicalField.lowercase()]
                ?: fieldMap.entries.firstOrNull { (k, _) ->
                    labelKey.contains(k) || k.contains(labelKey)
                }?.value
        }

        return baseRecord.copy(
            // Preserve already-extracted / user-reviewed values on baseRecord; only fill missing gaps from FSM map
            patientName      = baseRecord.patientName ?: findValue("patientName"),
            ageYears         = baseRecord.ageYears ?: findValue("ageYears")?.toIntOrNull(),
            gender           = baseRecord.gender ?: findValue("gender"),
            mobileNumber     = baseRecord.mobileNumber ?: findValue("mobileNumber"),
            householdId      = baseRecord.householdId ?: fieldMap["household id"] ?: fieldMap["household"],
            address          = baseRecord.address ?: fieldMap["address"] ?: fieldMap["pata"],
            notes            = baseRecord.notes ?: fieldMap["notes"] ?: fieldMap["note"] ?: fieldMap["remarks"],
            bpSystolic       = baseRecord.bpSystolic
                               ?: fieldMap["systolic"]?.toIntOrNull()
                               ?: fieldMap["bp systolic"]?.toIntOrNull()
                               ?: fieldMap["blood pressure"]?.split("/")?.getOrNull(0)?.trim()?.toIntOrNull(),
            bpDiastolic      = baseRecord.bpDiastolic
                               ?: fieldMap["diastolic"]?.toIntOrNull()
                               ?: fieldMap["bp diastolic"]?.toIntOrNull()
                               ?: fieldMap["blood pressure"]?.split("/")?.getOrNull(1)?.trim()?.toIntOrNull(),
            tempF            = baseRecord.tempF
                               ?: fieldMap["temperature"]?.toDoubleOrNull()
                               ?: fieldMap["bukhar"]?.toDoubleOrNull()
                               ?: fieldMap["temp"]?.toDoubleOrNull(),
            pulseRate        = baseRecord.pulseRate
                               ?: fieldMap["pulse"]?.toIntOrNull()
                               ?: fieldMap["pulse rate"]?.toIntOrNull(),
            spO2             = baseRecord.spO2
                               ?: fieldMap["oxygen"]?.toIntOrNull()
                               ?: fieldMap["spo2"]?.toIntOrNull()
                               ?: fieldMap["oxygen level"]?.toIntOrNull(),
            weightKg         = baseRecord.weightKg
                               ?: fieldMap["weight"]?.toDoubleOrNull()
                               ?: fieldMap["wajan"]?.toDoubleOrNull(),
            heightCm         = baseRecord.heightCm
                               ?: fieldMap["height"]?.toDoubleOrNull()
                               ?: fieldMap["lambai"]?.toDoubleOrNull(),
            bloodSugarMgDl   = baseRecord.bloodSugarMgDl
                               ?: fieldMap["sugar"]?.toIntOrNull()
                               ?: fieldMap["blood sugar"]?.toIntOrNull(),
            symptoms         = baseRecord.symptoms.ifEmpty {
                val spoken = fieldMap["symptoms"] ?: fieldMap["takleef"] ?: fieldMap["complaints"]
                if (!spoken.isNullOrBlank()) listOf(spoken) else emptyList()
            },
            medicines        = baseRecord.medicines.ifEmpty {
                val spoken = fieldMap["medicines"] ?: fieldMap["dawa"] ?: fieldMap["medicine"] ?: fieldMap["medicines given"]
                if (!spoken.isNullOrBlank()) listOf(spoken) else emptyList()
            }
        )
    }

    private fun findScrollableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val found = findScrollableNode(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun resolveFieldValue(field: FieldDefinition, record: CanonicalRecord): String? {
        val canonicalVal = when (field.canonicalField) {
            "patientName" -> record.patientName
            "ageYears" -> record.ageYears?.toString()
            "childAgeMonths" -> record.childAgeMonths?.toString()
            "gender" -> record.gender
            "mobileNumber" -> record.mobileNumber
            "bpSystolic" -> record.bpSystolic?.toString()
            "bpDiastolic" -> record.bpDiastolic?.toString()
            "bloodPressure" -> if (record.bpSystolic != null && record.bpDiastolic != null) "${record.bpSystolic}/${record.bpDiastolic}" else null
            "visitDate" -> record.visitDate
            "followUpDate" -> record.followUpDate
            "tempF" -> record.tempF?.toString()
            "pulseRate" -> record.pulseRate?.toString()
            "spO2" -> record.spO2?.toString()
            "weightKg" -> record.weightKg?.toString()
            "heightCm" -> record.heightCm?.toString()
            "bloodSugarMgDl" -> record.bloodSugarMgDl?.toString()
            "pregnancyStatus" -> record.pregnancyStatus
            "immunizationStatus" -> record.immunizationStatus
            "referralHospital" -> record.referralHospital
            "symptoms" -> record.symptoms.takeIf { it.isNotEmpty() }?.joinToString(", ")
            "medicines" -> record.medicines.takeIf { it.isNotEmpty() }?.joinToString(", ")
            "allergies" -> record.allergies.takeIf { it.isNotEmpty() }?.joinToString(", ")
            "householdId" -> record.householdId
            "address" -> record.address
            "notes" -> record.notes
            else -> null
        }

        if (canonicalVal != null) {
            // Apply transform rules if specified
            return applyTransformRule(field.transformRule, canonicalVal)
        }

        // Safe fixed default for non-visit/non-health fields only
        return field.safeDefault
    }

    private fun applyTransformRule(rule: String?, value: String): String {
        if (rule.isNullOrBlank()) return value
        return when {
            rule == "DATE_DD_MM_YYYY" -> {
                // converts YYYY-MM-DD -> DD/MM/YYYY
                val parts = value.split("-")
                if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else value
            }
            rule.startsWith("ENUM_MAP:") -> {
                val mappings = rule.removePrefix("ENUM_MAP:").split(",")
                for (m in mappings) {
                    val pair = m.split("->")
                    if (pair.size == 2 && pair[0].trim().equals(value.trim(), ignoreCase = true)) {
                        return pair[1].trim()
                    }
                }
                value
            }
            else -> value
        }
    }
}
