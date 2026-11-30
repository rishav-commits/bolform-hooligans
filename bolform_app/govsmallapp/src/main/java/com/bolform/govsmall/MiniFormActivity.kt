package com.bolform.govsmall

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.time.LocalDate

/**
 * Single-screen RCH Mini Govt Form containing ONLY BolForm's core fields.
 */
class MiniFormActivity : AppCompatActivity() {

    private lateinit var errorBanner: TextView
    private lateinit var householdIdInput: EditText
    private lateinit var patientNameInput: EditText
    private lateinit var ageYearsInput: EditText
    private lateinit var genderSpinner: Spinner
    private lateinit var bpSystolicInput: EditText
    private lateinit var bpDiastolicInput: EditText
    private lateinit var tempFInput: EditText
    private lateinit var symptomsInput: EditText
    private lateinit var medicinesInput: EditText
    private lateinit var visitDateInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F4F6F9"))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#004D40"))
            setPadding(36, 28, 36, 28)
        }
        header.addView(TextView(this).apply {
            text = "RCH Mini Beneficiary Form"
            setTextColor(Color.WHITE)
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
        })
        root.addView(header)

        errorBanner = TextView(this).apply {
            setBackgroundColor(Color.parseColor("#FFEBEE"))
            setTextColor(Color.parseColor("#B71C1C"))
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setPadding(32, 16, 32, 16)
            visibility = View.GONE
        }
        root.addView(errorBanner)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 20, 32, 32)
        }

        householdIdInput = addField(body, "Household ID", "HH-401", InputType.TYPE_CLASS_TEXT)
        patientNameInput = addField(body, "Patient Name", "Enter name", InputType.TYPE_CLASS_TEXT)
        ageYearsInput = addField(body, "Age (Years)", "e.g. 30", InputType.TYPE_CLASS_NUMBER)
        genderSpinner = addSpinner(body, "Gender", listOf("Select Gender", "Female", "Male", "Other"))
        bpSystolicInput = addField(body, "BP Systolic", "e.g. 120", InputType.TYPE_CLASS_NUMBER)
        bpDiastolicInput = addField(body, "BP Diastolic", "e.g. 80", InputType.TYPE_CLASS_NUMBER)
        tempFInput = addField(body, "Temperature (F)", "e.g. 98.6", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        symptomsInput = addField(body, "Symptoms", "e.g. Fever, Cough", InputType.TYPE_CLASS_TEXT)
        medicinesInput = addField(body, "Medicines Given", "e.g. Paracetamol", InputType.TYPE_CLASS_TEXT)
        visitDateInput = addField(body, "Visit Date", LocalDate.now().toString(), InputType.TYPE_CLASS_DATETIME).apply {
            setText(LocalDate.now().toString())
        }

        scroll.addView(body)
        root.addView(scroll)

        val saveBtn = Button(this).apply {
            text = "Save Form"
            setBackgroundColor(Color.parseColor("#00695C"))
            setTextColor(Color.WHITE)
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setPadding(24, 28, 24, 28)
            setOnClickListener { handleSave() }
        }
        root.addView(saveBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        setContentView(root)
    }

    private fun addField(parent: LinearLayout, label: String, hint: String, inputType: Int): EditText {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 8, 0, 14)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        box.addView(TextView(this).apply {
            text = label
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1F2937"))
            setPadding(0, 0, 0, 4)
        })
        val et = EditText(this).apply {
            this.hint = hint
            this.inputType = inputType
            textSize = 15f
            setBackgroundColor(Color.WHITE)
            setPadding(22, 20, 22, 20)
        }
        box.addView(et)
        parent.addView(box)
        return et
    }

    private fun addSpinner(parent: LinearLayout, label: String, options: List<String>): Spinner {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 8, 0, 14)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        box.addView(TextView(this).apply {
            text = label
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1F2937"))
            setPadding(0, 0, 0, 4)
        })
        val sp = Spinner(this).apply {
            adapter = ArrayAdapter(this@MiniFormActivity, android.R.layout.simple_spinner_dropdown_item, options)
            setBackgroundColor(Color.WHITE)
            setPadding(16, 16, 16, 16)
        }
        box.addView(sp)
        parent.addView(box)
        return sp
    }

    private fun handleSave() {
        val name = patientNameInput.text.toString().trim()
        if (name.isEmpty()) {
            errorBanner.text = "Error: Patient Name is required."
            errorBanner.visibility = View.VISIBLE
            return
        }
        val selectedGender = genderSpinner.selectedItem?.toString().orEmpty()
        val rec = MiniRecord(
            householdId = householdIdInput.text.toString().trim(),
            patientName = name,
            ageYears = ageYearsInput.text.toString().trim(),
            gender = if (selectedGender.startsWith("Select")) "" else selectedGender,
            bpSystolic = bpSystolicInput.text.toString().trim(),
            bpDiastolic = bpDiastolicInput.text.toString().trim(),
            tempF = tempFInput.text.toString().trim(),
            symptoms = symptomsInput.text.toString().trim(),
            medicines = medicinesInput.text.toString().trim(),
            visitDate = visitDateInput.text.toString().trim(),
            savedAtMs = System.currentTimeMillis()
        )
        MiniStore.save(this, rec)
        Toast.makeText(this, "Saved to RCH Mini Portal!", Toast.LENGTH_SHORT).show()
        finish()
    }
}
