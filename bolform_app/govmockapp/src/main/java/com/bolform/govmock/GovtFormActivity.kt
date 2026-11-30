package com.bolform.govmock

import android.app.DatePickerDialog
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
import java.util.Calendar
import java.util.UUID

/**
 * Multi-step Government Health Portal Form (3 screens: Next -> Next -> Save Form).
 * Every question is a container LinearLayout with [TextView label, InteractiveWidget]
 * so AccessibilityService crawlers (like BolForm's ScreenReader + FormRunner) can
 * locate fields by normalized label text, fill values, scroll, verify, and advance steps.
 */
class GovtFormActivity : AppCompatActivity() {

    private var currentStep = 1

    private lateinit var stepTitleView: TextView
    private lateinit var errorBannerView: TextView
    private lateinit var step1Container: LinearLayout
    private lateinit var step2Container: LinearLayout
    private lateinit var step3Container: LinearLayout
    private lateinit var scrollView: ScrollView
    private lateinit var prevBtn: Button
    private lateinit var nextOrSaveBtn: Button

    // Step 1 fields
    private lateinit var householdIdInput: EditText
    private lateinit var patientNameInput: EditText
    private lateinit var ageYearsInput: EditText
    private lateinit var childAgeMonthsInput: EditText
    private lateinit var genderSpinner: Spinner
    private lateinit var mobileInput: EditText
    private lateinit var addressInput: EditText

    // Step 2 fields
    private lateinit var bpSystolicInput: EditText
    private lateinit var bpDiastolicInput: EditText
    private lateinit var tempFInput: EditText
    private lateinit var pulseInput: EditText
    private lateinit var spo2Input: EditText
    private lateinit var weightInput: EditText
    private lateinit var heightInput: EditText
    private lateinit var sugarInput: EditText
    private lateinit var pregnancySpinner: Spinner
    private lateinit var immunizationSpinner: Spinner

    // Step 3 fields
    private lateinit var symptomsInput: EditText
    private lateinit var medicinesInput: EditText
    private lateinit var allergiesInput: EditText
    private lateinit var referralInput: EditText
    private lateinit var visitDateInput: EditText
    private lateinit var followUpDateInput: EditText
    private lateinit var notesInput: EditText
    private lateinit var instanceNameInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F5F7FA"))
        }

        // Header bar
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B3D91"))
            setPadding(36, 28, 36, 28)
        }
        header.addView(TextView(this).apply {
            text = "e-Swasthya Beneficiary Visit Form"
            setTextColor(Color.WHITE)
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
        })
        stepTitleView = TextView(this).apply {
            text = "Step 1 of 3: Beneficiary & Household Details"
            setTextColor(Color.parseColor("#BBDEFB"))
            textSize = 13f
            setPadding(0, 4, 0, 0)
        }
        header.addView(stepTitleView)
        root.addView(header)

        // Error banner (hidden unless validation fails on Next/Save)
        errorBannerView = TextView(this).apply {
            setBackgroundColor(Color.parseColor("#FFEBEE"))
            setTextColor(Color.parseColor("#B71C1C"))
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setPadding(32, 18, 32, 18)
            visibility = View.GONE
        }
        root.addView(errorBannerView)

        scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        val formWrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 24, 32, 36)
        }

        step1Container = buildStep1()
        step2Container = buildStep2()
        step3Container = buildStep3()

        formWrapper.addView(step1Container)
        formWrapper.addView(step2Container)
        formWrapper.addView(step3Container)

        scrollView.addView(formWrapper)
        root.addView(scrollView)

        // Bottom Navigation Bar
        val navBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.WHITE)
            setPadding(28, 20, 28, 24)
            elevation = 8f
        }

        prevBtn = Button(this).apply {
            text = "Previous"
            setOnClickListener {
                if (currentStep > 1) {
                    currentStep--
                    updateStepVisibility()
                }
            }
        }
        nextOrSaveBtn = Button(this).apply {
            text = "Next"
            setBackgroundColor(Color.parseColor("#0B3D91"))
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            setOnClickListener { handleNextOrSave() }
        }

        navBar.addView(prevBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = 12
        })
        navBar.addView(nextOrSaveBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.5f).apply {
            marginStart = 12
        })
        root.addView(navBar)

        setContentView(root)
        updateStepVisibility()
    }

    private fun buildStep1(): LinearLayout {
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        householdIdInput = addTextQuestion(container, "Household ID", "e.g. HH-401", InputType.TYPE_CLASS_TEXT)
        patientNameInput = addTextQuestion(container, "Patient Name", "Enter full name", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
        ageYearsInput = addTextQuestion(container, "Age (Years)", "e.g. 35", InputType.TYPE_CLASS_NUMBER)
        childAgeMonthsInput = addTextQuestion(container, "Child Age (Months)", "0-60 months (if infant)", InputType.TYPE_CLASS_NUMBER)
        genderSpinner = addSpinnerQuestion(container, "Gender", listOf("Select Gender", "Female", "Male", "Other"))
        mobileInput = addTextQuestion(container, "Mobile Number", "10-digit number", InputType.TYPE_CLASS_PHONE)
        addressInput = addTextQuestion(container, "Address / Village", "Village, Ward or Mohalla", InputType.TYPE_CLASS_TEXT)

        return container
    }

    private fun buildStep2(): LinearLayout {
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        bpSystolicInput = addTextQuestion(container, "BP Systolic", "mmHg (e.g. 120)", InputType.TYPE_CLASS_NUMBER)
        bpDiastolicInput = addTextQuestion(container, "BP Diastolic", "mmHg (e.g. 80)", InputType.TYPE_CLASS_NUMBER)
        tempFInput = addTextQuestion(container, "Temperature (F)", "e.g. 98.6", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        pulseInput = addTextQuestion(container, "Pulse Rate (bpm)", "e.g. 78", InputType.TYPE_CLASS_NUMBER)
        spo2Input = addTextQuestion(container, "SpO2 (%)", "e.g. 98", InputType.TYPE_CLASS_NUMBER)
        weightInput = addTextQuestion(container, "Weight (kg)", "e.g. 55.0", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        heightInput = addTextQuestion(container, "Height (cm)", "e.g. 160.0", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        sugarInput = addTextQuestion(container, "Blood Sugar (mg/dL)", "e.g. 110", InputType.TYPE_CLASS_NUMBER)
        pregnancySpinner = addSpinnerQuestion(container, "Pregnancy Status", listOf("Select Status", "Not Pregnant", "Pregnant", "Lactating", "Not Applicable"))
        immunizationSpinner = addSpinnerQuestion(container, "Immunization Status", listOf("Select Status", "Completed", "Due", "Missed", "Not Applicable"))

        return container
    }

    private fun buildStep3(): LinearLayout {
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        symptomsInput = addTextQuestion(container, "Symptoms", "e.g. Fever, Cough", InputType.TYPE_CLASS_TEXT)
        medicinesInput = addTextQuestion(container, "Medicines Given", "e.g. Paracetamol", InputType.TYPE_CLASS_TEXT)
        allergiesInput = addTextQuestion(container, "Allergies", "Any known allergies", InputType.TYPE_CLASS_TEXT)
        referralInput = addTextQuestion(container, "Referral Facility", "e.g. PHC / CHC / District Hospital", InputType.TYPE_CLASS_TEXT)
        visitDateInput = addDateQuestion(container, "Visit Date", LocalDate.now().toString())
        followUpDateInput = addDateQuestion(container, "Follow-up Date", "")
        notesInput = addTextQuestion(container, "Notes", "Additional clinical remarks", InputType.TYPE_CLASS_TEXT)
        instanceNameInput = addTextQuestion(container, "Instance Name", "Auto-generated or visitId", InputType.TYPE_CLASS_TEXT).apply {
            setText("GOV-${UUID.randomUUID().toString().take(8).uppercase()}")
        }

        return container
    }

    private fun addTextQuestion(parent: LinearLayout, label: String, hint: String, inputType: Int): EditText {
        val questionBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 10, 0, 18)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val labelView = TextView(this).apply {
            text = label
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1F2937"))
            setPadding(0, 0, 0, 6)
        }
        val editText = EditText(this).apply {
            this.hint = hint
            this.inputType = inputType
            textSize = 15f
            setBackgroundColor(Color.WHITE)
            setPadding(24, 22, 24, 22)
        }
        questionBox.addView(labelView)
        questionBox.addView(editText)
        parent.addView(questionBox)
        return editText
    }

    private fun addSpinnerQuestion(parent: LinearLayout, label: String, options: List<String>): Spinner {
        val questionBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 10, 0, 18)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val labelView = TextView(this).apply {
            text = label
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1F2937"))
            setPadding(0, 0, 0, 6)
        }
        val spinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@GovtFormActivity, android.R.layout.simple_spinner_dropdown_item, options)
            setBackgroundColor(Color.WHITE)
            setPadding(16, 16, 16, 16)
        }
        questionBox.addView(labelView)
        questionBox.addView(spinner)
        parent.addView(questionBox)
        return spinner
    }

    private fun addDateQuestion(parent: LinearLayout, label: String, defaultVal: String): EditText {
        val questionBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 10, 0, 18)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        val labelView = TextView(this).apply {
            text = label
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1F2937"))
            setPadding(0, 0, 0, 6)
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val editText = EditText(this).apply {
            hint = "YYYY-MM-DD"
            setText(defaultVal)
            inputType = InputType.TYPE_CLASS_DATETIME
            textSize = 15f
            setBackgroundColor(Color.WHITE)
            setPadding(24, 22, 24, 22)
        }
        val pickBtn = Button(this).apply {
            text = "Pick"
            setOnClickListener {
                val cal = Calendar.getInstance()
                DatePickerDialog(
                    this@GovtFormActivity,
                    { _, y, m, d ->
                        val formatted = String.format("%04d-%02d-%02d", y, m + 1, d)
                        editText.setText(formatted)
                    },
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH),
                    cal.get(Calendar.DAY_OF_MONTH)
                ).show()
            }
        }
        row.addView(editText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = 10
        })
        row.addView(pickBtn)
        questionBox.addView(labelView)
        questionBox.addView(row)
        parent.addView(questionBox)
        return editText
    }

    private fun updateStepVisibility() {
        errorBannerView.visibility = View.GONE
        step1Container.visibility = if (currentStep == 1) View.VISIBLE else View.GONE
        step2Container.visibility = if (currentStep == 2) View.VISIBLE else View.GONE
        step3Container.visibility = if (currentStep == 3) View.VISIBLE else View.GONE

        stepTitleView.text = when (currentStep) {
            1 -> "Step 1 of 3: Beneficiary & Household Details"
            2 -> "Step 2 of 3: Vitals & Clinical Assessment"
            else -> "Step 3 of 3: Symptoms, Medicines & Save"
        }

        prevBtn.isEnabled = currentStep > 1
        prevBtn.alpha = if (currentStep > 1) 1f else 0.4f
        nextOrSaveBtn.text = if (currentStep < 3) "Next" else "Save Form"
        nextOrSaveBtn.setBackgroundColor(
            if (currentStep < 3) Color.parseColor("#0B3D91") else Color.parseColor("#138808")
        )
        scrollView.scrollTo(0, 0)
    }

    private fun handleNextOrSave() {
        if (currentStep == 1) {
            if (patientNameInput.text.toString().trim().isEmpty()) {
                errorBannerView.text = "Error: Patient Name is required before proceeding."
                errorBannerView.visibility = View.VISIBLE
                scrollView.scrollTo(0, 0)
                return
            }
            currentStep = 2
            updateStepVisibility()
            return
        }

        if (currentStep == 2) {
            currentStep = 3
            updateStepVisibility()
            return
        }

        // Step 3: Save Form
        val submission = GovtSubmission(
            instanceId = instanceNameInput.text.toString().trim().ifEmpty {
                "GOV-${UUID.randomUUID().toString().take(8).uppercase()}"
            },
            householdId = householdIdInput.text.toString().trim(),
            patientName = patientNameInput.text.toString().trim(),
            ageYears = ageYearsInput.text.toString().trim(),
            childAgeMonths = childAgeMonthsInput.text.toString().trim(),
            gender = spinnerValue(genderSpinner),
            mobileNumber = mobileInput.text.toString().trim(),
            address = addressInput.text.toString().trim(),
            bpSystolic = bpSystolicInput.text.toString().trim(),
            bpDiastolic = bpDiastolicInput.text.toString().trim(),
            tempF = tempFInput.text.toString().trim(),
            pulseRate = pulseInput.text.toString().trim(),
            spO2 = spo2Input.text.toString().trim(),
            weightKg = weightInput.text.toString().trim(),
            heightCm = heightInput.text.toString().trim(),
            bloodSugarMgDl = sugarInput.text.toString().trim(),
            pregnancyStatus = spinnerValue(pregnancySpinner),
            immunizationStatus = spinnerValue(immunizationSpinner),
            symptoms = symptomsInput.text.toString().trim(),
            medicines = medicinesInput.text.toString().trim(),
            allergies = allergiesInput.text.toString().trim(),
            referralHospital = referralInput.text.toString().trim(),
            visitDate = visitDateInput.text.toString().trim(),
            followUpDate = followUpDateInput.text.toString().trim(),
            notes = notesInput.text.toString().trim(),
            savedAtMs = System.currentTimeMillis()
        )
        SubmissionStore.save(this, submission)
        Toast.makeText(this, "Beneficiary form saved to e-Swasthya Portal!", Toast.LENGTH_LONG).show()
        finish()
    }

    private fun spinnerValue(spinner: Spinner): String {
        val selected = spinner.selectedItem?.toString().orEmpty()
        return if (selected.startsWith("Select", ignoreCase = true)) "" else selected
    }
}
