package com.bolform.app

import com.bolform.app.data.model.CanonicalRecord
import com.bolform.app.domain.validator.RecordValidator
import org.junit.Assert.*
import org.junit.Test

class RecordValidatorTest {

    @Test
    fun testValidRecord() {
        val record = CanonicalRecord(
            patientName = "Savitri Devi",
            ageYears = 35,
            gender = "Female",
            bpSystolic = 120,
            bpDiastolic = 80,
            visitDate = "2026-11-26",
            tempF = 98.4
        )
        val res = RecordValidator.validate(record)
        assertTrue(res.isValid)
        assertTrue(res.issues.isEmpty())
    }

    @Test
    fun testMissingPatientName() {
        val record = CanonicalRecord(
            patientName = null,
            ageYears = 35,
            visitDate = "2026-11-26"
        )
        val res = RecordValidator.validate(record)
        assertFalse(res.isValid)
        assertTrue(res.issues.any { it.fieldName == "patientName" && it.isFatal })
    }

    @Test
    fun testPhysiologicalBpInversion() {
        val record = CanonicalRecord(
            patientName = "Ram Lal",
            ageYears = 50,
            visitDate = "2026-11-26",
            bpSystolic = 70,
            bpDiastolic = 90
        )
        val res = RecordValidator.validate(record)
        assertFalse(res.isValid)
        assertTrue(res.issues.any { it.fieldName == "bpSystolic" && it.isFatal })
    }

    @Test
    fun testAgeOutOfHumanLimits() {
        val record = CanonicalRecord(
            patientName = "Old Record",
            ageYears = 145,
            visitDate = "2026-11-26"
        )
        val res = RecordValidator.validate(record)
        assertFalse(res.isValid)
        assertTrue(res.issues.any { it.fieldName == "ageYears" && it.isFatal })
    }
}
