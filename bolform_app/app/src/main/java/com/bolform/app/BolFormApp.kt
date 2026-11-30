package com.bolform.app

import android.app.Application
import com.bolform.app.accessibility.QueueManager
import com.bolform.app.accessibility.Verifier
import com.bolform.app.data.db.BolFormDatabase
import com.bolform.app.data.entity.FieldDefinition
import com.bolform.app.data.entity.FormProfile
import com.bolform.app.data.entity.WidgetType
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BolFormApp : Application() {

    lateinit var database: BolFormDatabase
        private set

    lateinit var queueManager: QueueManager
        private set

    private val applicationScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val gson = Gson()

    override fun onCreate() {
        super.onCreate()

        // 1. Initialize encrypted Room database
        database = BolFormDatabase.getInstance(this)

        // 2. Initialize QueueManager
        queueManager = QueueManager.init(
            this,
            database.visitDao(),
            database.formProfileDao(),
            database.fillJobDao()
        )

        // 3. Pre-populate default FormProfiles (ODK Collect & Second Mock Form) & run crash sweeps
        applicationScope.launch {
            seedDefaultFormProfiles()
            val verifier = Verifier(database.fillJobDao())
            verifier.sweepStaleJobsOnStartup()
        }
    }

    private suspend fun seedDefaultFormProfiles() {
        // Profile 1: ODK Collect Household Health & Maternal/NCD Screening Form
        val odkFields = listOf(
            FieldDefinition("odk_hh_id", "Household ID", "householdId", WidgetType.TEXT, required = false),
            FieldDefinition("odk_address", "Address / Village", "address", WidgetType.TEXT, required = false),
            FieldDefinition("odk_name", "Patient Name", "patientName", WidgetType.TEXT, required = true),
            FieldDefinition("odk_age", "Age in Years", "ageYears", WidgetType.NUMBER, required = true),
            FieldDefinition("odk_child_age", "Child Age in Months", "childAgeMonths", WidgetType.NUMBER, required = false),
            FieldDefinition(
                "odk_gender", "Gender", "gender", WidgetType.DROPDOWN, required = true,
                options = listOf("Female", "Male", "Other")
            ),
            FieldDefinition("odk_mobile", "Mobile Number", "mobileNumber", WidgetType.NUMBER, required = false),
            FieldDefinition("odk_bp_sys", "Blood Pressure Systolic", "bpSystolic", WidgetType.NUMBER, required = false),
            FieldDefinition("odk_bp_dia", "Blood Pressure Diastolic", "bpDiastolic", WidgetType.NUMBER, required = false),
            FieldDefinition("odk_temp", "Temperature Fahrenheit", "tempF", WidgetType.NUMBER, required = false),
            FieldDefinition("odk_pulse", "Pulse Rate (bpm)", "pulseRate", WidgetType.NUMBER, required = false),
            FieldDefinition("odk_spo2", "SpO2 Oxygen (%)", "spO2", WidgetType.NUMBER, required = false),
            FieldDefinition("odk_weight", "Weight (kg)", "weightKg", WidgetType.NUMBER, required = false),
            FieldDefinition("odk_height", "Height (cm)", "heightCm", WidgetType.NUMBER, required = false),
            FieldDefinition("odk_sugar", "Blood Sugar (mg/dL)", "bloodSugarMgDl", WidgetType.NUMBER, required = false),
            FieldDefinition("odk_symptoms", "Symptoms", "symptoms", WidgetType.TEXT, required = false),
            FieldDefinition("odk_medicines", "Medicines Given", "medicines", WidgetType.TEXT, required = false),
            FieldDefinition("odk_allergies", "Allergies", "allergies", WidgetType.TEXT, required = false),
            FieldDefinition(
                "odk_pregnancy", "Pregnancy Status", "pregnancyStatus", WidgetType.DROPDOWN, required = false,
                options = listOf("Pregnant", "Not Pregnant", "Lactating")
            ),
            FieldDefinition(
                "odk_immunization", "Immunization Status", "immunizationStatus", WidgetType.DROPDOWN, required = false,
                options = listOf("Completed", "Up to Date", "Due", "Missed")
            ),
            FieldDefinition("odk_referral", "Referral Facility", "referralHospital", WidgetType.TEXT, required = false),
            FieldDefinition("odk_date", "Visit Date", "visitDate", WidgetType.DATE, required = true, transformRule = "DATE_DD_MM_YYYY"),
            FieldDefinition("odk_followup", "Follow-up Date", "followUpDate", WidgetType.DATE, required = false, transformRule = "DATE_DD_MM_YYYY"),
            FieldDefinition("odk_notes", "ASHA Notes", "notes", WidgetType.TEXT, required = false)
        )

        val odkProfile = FormProfile(
            profileId = "profile_odk_collect",
            targetPackage = "org.odk.collect.android",
            testedVersionCode = 4443L,
            formTitle = "ODK Collect: ASHA Household Health Survey",
            fieldsJson = gson.toJson(odkFields)
        )

        // Profile 2: Second Mock Health Form (NCD & Maternal Health Registry)
        val mockFields = listOf(
            FieldDefinition("mock_patient", "Marij Ka Naam", "patientName", WidgetType.TEXT, required = true),
            FieldDefinition("mock_age", "Umar", "ageYears", WidgetType.NUMBER, required = true),
            FieldDefinition("mock_gender", "Ling / Gender", "gender", WidgetType.TEXT, required = false),
            FieldDefinition("mock_mobile", "Mobile Number", "mobileNumber", WidgetType.NUMBER, required = false),
            FieldDefinition("mock_bp", "Blood Pressure", "bloodPressure", WidgetType.TEXT, required = false),
            FieldDefinition("mock_temp", "Temperature (F)", "tempF", WidgetType.NUMBER, required = false),
            FieldDefinition("mock_pulse", "Pulse Rate (bpm)", "pulseRate", WidgetType.NUMBER, required = false),
            FieldDefinition("mock_spo2", "SpO2 (%)", "spO2", WidgetType.NUMBER, required = false),
            FieldDefinition("mock_weight", "Weight (kg)", "weightKg", WidgetType.NUMBER, required = false),
            FieldDefinition("mock_sugar", "Blood Sugar (mg/dL)", "bloodSugarMgDl", WidgetType.NUMBER, required = false),
            FieldDefinition("mock_symptoms", "Lakshan", "symptoms", WidgetType.TEXT, required = false),
            FieldDefinition("mock_medicines", "Dawai", "medicines", WidgetType.TEXT, required = false),
            FieldDefinition("mock_pregnancy", "Garbhavastha", "pregnancyStatus", WidgetType.TEXT, required = false),
            FieldDefinition("mock_referral", "Referral Facility", "referralHospital", WidgetType.TEXT, required = false),
            FieldDefinition("mock_visit_date", "Tarikh", "visitDate", WidgetType.DATE, required = true),
            FieldDefinition("mock_followup_date", "Follow-up Tarikh", "followUpDate", WidgetType.DATE, required = false)
        )

        val mockProfile = FormProfile(
            profileId = "profile_mock_health_form",
            targetPackage = packageName, // com.bolform.app
            testedVersionCode = 1L,
            formTitle = "Secondary Mock Health Form (NCD & MCH Registry)",
            fieldsJson = gson.toJson(mockFields)
        )

        // Profile 3: Separate Govt Mock Portal APK (com.bolform.govmock)
        val govMockFields = listOf(
            FieldDefinition("gov_hh", "Household ID", "householdId", WidgetType.TEXT, required = false),
            FieldDefinition("gov_name", "Patient Name", "patientName", WidgetType.TEXT, required = true),
            FieldDefinition("gov_age", "Age (Years)", "ageYears", WidgetType.NUMBER, required = true),
            FieldDefinition("gov_child_age", "Child Age (Months)", "childAgeMonths", WidgetType.NUMBER, required = false),
            FieldDefinition("gov_gender", "Gender", "gender", WidgetType.DROPDOWN, required = false, options = listOf("Female", "Male", "Other")),
            FieldDefinition("gov_mobile", "Mobile Number", "mobileNumber", WidgetType.NUMBER, required = false),
            FieldDefinition("gov_address", "Address / Village", "address", WidgetType.TEXT, required = false),
            FieldDefinition("gov_bp_sys", "BP Systolic", "bpSystolic", WidgetType.NUMBER, required = false),
            FieldDefinition("gov_bp_dia", "BP Diastolic", "bpDiastolic", WidgetType.NUMBER, required = false),
            FieldDefinition("gov_temp", "Temperature (F)", "tempF", WidgetType.NUMBER, required = false),
            FieldDefinition("gov_pulse", "Pulse Rate (bpm)", "pulseRate", WidgetType.NUMBER, required = false),
            FieldDefinition("gov_spo2", "SpO2 (%)", "spO2", WidgetType.NUMBER, required = false),
            FieldDefinition("gov_weight", "Weight (kg)", "weightKg", WidgetType.NUMBER, required = false),
            FieldDefinition("gov_height", "Height (cm)", "heightCm", WidgetType.NUMBER, required = false),
            FieldDefinition("gov_sugar", "Blood Sugar (mg/dL)", "bloodSugarMgDl", WidgetType.NUMBER, required = false),
            FieldDefinition("gov_pregnancy", "Pregnancy Status", "pregnancyStatus", WidgetType.DROPDOWN, required = false, options = listOf("Not Pregnant", "Pregnant", "Lactating", "Not Applicable")),
            FieldDefinition("gov_immunization", "Immunization Status", "immunizationStatus", WidgetType.DROPDOWN, required = false, options = listOf("Completed", "Due", "Missed", "Not Applicable")),
            FieldDefinition("gov_symptoms", "Symptoms", "symptoms", WidgetType.TEXT, required = false),
            FieldDefinition("gov_medicines", "Medicines Given", "medicines", WidgetType.TEXT, required = false),
            FieldDefinition("gov_allergies", "Allergies", "allergies", WidgetType.TEXT, required = false),
            FieldDefinition("gov_referral", "Referral Facility", "referralHospital", WidgetType.TEXT, required = false),
            FieldDefinition("gov_visit_date", "Visit Date", "visitDate", WidgetType.TEXT, required = true),
            FieldDefinition("gov_followup", "Follow-up Date", "followUpDate", WidgetType.TEXT, required = false),
            FieldDefinition("gov_notes", "Notes", "notes", WidgetType.TEXT, required = false)
        )

        val govMockProfile = FormProfile(
            profileId = "profile_gov_mock_portal",
            targetPackage = "com.bolform.govmock",
            testedVersionCode = 1L,
            formTitle = "e-Swasthya Govt Portal (Separate APK)",
            fieldsJson = gson.toJson(govMockFields)
        )

        // Profile 4: Smaller Govt Portal APK (RCH Mini Govt - Core BolForm fields only)
        val rchMiniFields = listOf(
            FieldDefinition("rch_hh", "Household ID", "householdId", WidgetType.TEXT, required = false),
            FieldDefinition("rch_name", "Patient Name", "patientName", WidgetType.TEXT, required = true),
            FieldDefinition("rch_age", "Age (Years)", "ageYears", WidgetType.NUMBER, required = true),
            FieldDefinition("rch_gender", "Gender", "gender", WidgetType.DROPDOWN, required = false, options = listOf("Female", "Male", "Other")),
            FieldDefinition("rch_bp_sys", "BP Systolic", "bpSystolic", WidgetType.NUMBER, required = false),
            FieldDefinition("rch_bp_dia", "BP Diastolic", "bpDiastolic", WidgetType.NUMBER, required = false),
            FieldDefinition("rch_temp", "Temperature (F)", "tempF", WidgetType.NUMBER, required = false),
            FieldDefinition("rch_symptoms", "Symptoms", "symptoms", WidgetType.TEXT, required = false),
            FieldDefinition("rch_medicines", "Medicines Given", "medicines", WidgetType.TEXT, required = false),
            FieldDefinition("rch_visit_date", "Visit Date", "visitDate", WidgetType.TEXT, required = true)
        )

        val rchMiniProfile = FormProfile(
            profileId = "profile_rch_mini_portal",
            targetPackage = "com.bolform.govsmall",
            testedVersionCode = 1L,
            formTitle = "RCH Mini Govt Portal (Separate APK)",
            fieldsJson = gson.toJson(rchMiniFields)
        )

        database.formProfileDao().insertAll(listOf(odkProfile, mockProfile, govMockProfile, rchMiniProfile))
        database.formProfileDao().deleteDuplicatesForPackage("com.bolform.govmock", "profile_gov_mock_portal")
        database.formProfileDao().deleteDuplicatesForPackage("com.bolform.govsmall", "profile_rch_mini_portal")
    }
}
