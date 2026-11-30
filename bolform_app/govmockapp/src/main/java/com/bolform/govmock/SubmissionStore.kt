package com.bolform.govmock

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class GovtSubmission(
    val instanceId: String,
    val householdId: String,
    val patientName: String,
    val ageYears: String,
    val childAgeMonths: String,
    val gender: String,
    val mobileNumber: String,
    val address: String,
    val bpSystolic: String,
    val bpDiastolic: String,
    val tempF: String,
    val pulseRate: String,
    val spO2: String,
    val weightKg: String,
    val heightCm: String,
    val bloodSugarMgDl: String,
    val pregnancyStatus: String,
    val immunizationStatus: String,
    val symptoms: String,
    val medicines: String,
    val allergies: String,
    val referralHospital: String,
    val visitDate: String,
    val followUpDate: String,
    val notes: String,
    val savedAtMs: Long,
    val synced: Boolean = false
)

object SubmissionStore {
    private const val PREFS_NAME = "gov_mock_portal_prefs"
    private const val KEY_SUBMISSIONS = "submissions_json"

    fun save(context: Context, submission: GovtSubmission) {
        val current = getAll(context).toMutableList()
        current.add(0, submission)
        persist(context, current)
    }

    fun getAll(context: Context): List<GovtSubmission> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SUBMISSIONS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<GovtSubmission>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    GovtSubmission(
                        instanceId = obj.optString("instanceId"),
                        householdId = obj.optString("householdId"),
                        patientName = obj.optString("patientName"),
                        ageYears = obj.optString("ageYears"),
                        childAgeMonths = obj.optString("childAgeMonths"),
                        gender = obj.optString("gender"),
                        mobileNumber = obj.optString("mobileNumber"),
                        address = obj.optString("address"),
                        bpSystolic = obj.optString("bpSystolic"),
                        bpDiastolic = obj.optString("bpDiastolic"),
                        tempF = obj.optString("tempF"),
                        pulseRate = obj.optString("pulseRate"),
                        spO2 = obj.optString("spO2"),
                        weightKg = obj.optString("weightKg"),
                        heightCm = obj.optString("heightCm"),
                        bloodSugarMgDl = obj.optString("bloodSugarMgDl"),
                        pregnancyStatus = obj.optString("pregnancyStatus"),
                        immunizationStatus = obj.optString("immunizationStatus"),
                        symptoms = obj.optString("symptoms"),
                        medicines = obj.optString("medicines"),
                        allergies = obj.optString("allergies"),
                        referralHospital = obj.optString("referralHospital"),
                        visitDate = obj.optString("visitDate"),
                        followUpDate = obj.optString("followUpDate"),
                        notes = obj.optString("notes"),
                        savedAtMs = obj.optLong("savedAtMs", System.currentTimeMillis()),
                        synced = obj.optBoolean("synced", false)
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun markAllSynced(context: Context) {
        val updated = getAll(context).map { it.copy(synced = true) }
        persist(context, updated)
    }

    fun clearAll(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_SUBMISSIONS)
            .apply()
    }

    private fun persist(context: Context, list: List<GovtSubmission>) {
        val arr = JSONArray()
        for (s in list) {
            arr.put(
                JSONObject().apply {
                    put("instanceId", s.instanceId)
                    put("householdId", s.householdId)
                    put("patientName", s.patientName)
                    put("ageYears", s.ageYears)
                    put("childAgeMonths", s.childAgeMonths)
                    put("gender", s.gender)
                    put("mobileNumber", s.mobileNumber)
                    put("address", s.address)
                    put("bpSystolic", s.bpSystolic)
                    put("bpDiastolic", s.bpDiastolic)
                    put("tempF", s.tempF)
                    put("pulseRate", s.pulseRate)
                    put("spO2", s.spO2)
                    put("weightKg", s.weightKg)
                    put("heightCm", s.heightCm)
                    put("bloodSugarMgDl", s.bloodSugarMgDl)
                    put("pregnancyStatus", s.pregnancyStatus)
                    put("immunizationStatus", s.immunizationStatus)
                    put("symptoms", s.symptoms)
                    put("medicines", s.medicines)
                    put("allergies", s.allergies)
                    put("referralHospital", s.referralHospital)
                    put("visitDate", s.visitDate)
                    put("followUpDate", s.followUpDate)
                    put("notes", s.notes)
                    put("savedAtMs", s.savedAtMs)
                    put("synced", s.synced)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SUBMISSIONS, arr.toString())
            .apply()
    }
}
