package com.bolform.app.ui.screens.mockform

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/**
 * Standalone second mock health form activity (NCD & Maternal Health Registry).
 * Used to verify that one confirmed canonical Visit record fills two distinct forms
 * via AccessibilityService / FormRunner.
 */
class MockFormActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scrollView = ScrollView(this)
        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 40, 40, 40)
        }

        val titleView = TextView(this).apply {
            text = "NCD & MCH Registry: Household Health Form"
            textSize = 20f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, 24)
        }
        rootLayout.addView(titleView)

        val (qName, nameEdit) = createQuestionContainer("Marij Ka Naam", "Patient Name Input")
        rootLayout.addView(qName)

        val (qAge, _) = createQuestionContainer("Umar", "Age Input")
        rootLayout.addView(qAge)

        val (qGender, _) = createQuestionContainer("Ling / Gender", "Gender Input")
        rootLayout.addView(qGender)

        val (qMobile, _) = createQuestionContainer("Mobile Number", "Mobile Input")
        rootLayout.addView(qMobile)

        val (qBp, bpEdit) = createQuestionContainer("Blood Pressure", "BP Input")
        rootLayout.addView(qBp)

        val (qTemp, _) = createQuestionContainer("Temperature (F)", "Temp Input")
        rootLayout.addView(qTemp)

        val (qPulse, _) = createQuestionContainer("Pulse Rate (bpm)", "Pulse Input")
        rootLayout.addView(qPulse)

        val (qSpo2, _) = createQuestionContainer("SpO2 (%)", "SpO2 Input")
        rootLayout.addView(qSpo2)

        val (qWeight, _) = createQuestionContainer("Weight (kg)", "Weight Input")
        rootLayout.addView(qWeight)

        val (qSugar, _) = createQuestionContainer("Blood Sugar (mg/dL)", "Blood Sugar Input")
        rootLayout.addView(qSugar)

        val (qSymptoms, _) = createQuestionContainer("Lakshan", "Symptoms Input")
        rootLayout.addView(qSymptoms)

        val (qMedicines, _) = createQuestionContainer("Dawai", "Medicines Input")
        rootLayout.addView(qMedicines)

        val (qPregnancy, _) = createQuestionContainer("Garbhavastha", "Pregnancy Input")
        rootLayout.addView(qPregnancy)

        val (qReferral, _) = createQuestionContainer("Referral Facility", "Referral Input")
        rootLayout.addView(qReferral)

        val (qDate, _) = createQuestionContainer("Tarikh", "Date Input")
        rootLayout.addView(qDate)

        val (qFollowUp, _) = createQuestionContainer("Follow-up Tarikh", "Follow-up Date Input")
        rootLayout.addView(qFollowUp)

        val saveButton = Button(this).apply {
            text = "Save and Exit"
            contentDescription = "Save and Exit Form"
            setOnClickListener {
                Toast.makeText(
                    this@MockFormActivity,
                    "Form Saved! Marij: ${nameEdit.text}, BP: ${bpEdit.text}",
                    Toast.LENGTH_LONG
                ).show()
                finish()
            }
        }
        rootLayout.addView(saveButton)

        scrollView.addView(rootLayout)
        setContentView(scrollView)
    }

    private fun createQuestionContainer(label: String, inputDescription: String): Pair<LinearLayout, EditText> {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 8, 0, 14)
        }

        val labelView = TextView(this).apply {
            text = label
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        container.addView(labelView)

        val editText = EditText(this).apply {
            hint = "Enter $label"
            contentDescription = inputDescription
        }
        container.addView(editText)

        return Pair(container, editText)
    }
}
