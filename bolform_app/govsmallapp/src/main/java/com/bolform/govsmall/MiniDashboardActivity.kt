package com.bolform.govsmall

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class MiniRecord(
    val householdId: String,
    val patientName: String,
    val ageYears: String,
    val gender: String,
    val bpSystolic: String,
    val bpDiastolic: String,
    val tempF: String,
    val symptoms: String,
    val medicines: String,
    val visitDate: String,
    val savedAtMs: Long
)

object MiniStore {
    private const val PREFS = "rch_mini_prefs"
    private const val KEY = "records"

    fun save(context: Context, rec: MiniRecord) {
        val list = getAll(context).toMutableList()
        list.add(0, rec)
        val arr = JSONArray()
        for (r in list) {
            arr.put(JSONObject().apply {
                put("householdId", r.householdId)
                put("patientName", r.patientName)
                put("ageYears", r.ageYears)
                put("gender", r.gender)
                put("bpSystolic", r.bpSystolic)
                put("bpDiastolic", r.bpDiastolic)
                put("tempF", r.tempF)
                put("symptoms", r.symptoms)
                put("medicines", r.medicines)
                put("visitDate", r.visitDate)
                put("savedAtMs", r.savedAtMs)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }

    fun getAll(context: Context): List<MiniRecord> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                MiniRecord(
                    householdId = o.optString("householdId"),
                    patientName = o.optString("patientName"),
                    ageYears = o.optString("ageYears"),
                    gender = o.optString("gender"),
                    bpSystolic = o.optString("bpSystolic"),
                    bpDiastolic = o.optString("bpDiastolic"),
                    tempF = o.optString("tempF"),
                    symptoms = o.optString("symptoms"),
                    medicines = o.optString("medicines"),
                    visitDate = o.optString("visitDate"),
                    savedAtMs = o.optLong("savedAtMs", System.currentTimeMillis())
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun clearAll(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }
}

/**
 * Smaller Government Portal Dashboard (RCH Mini Portal - Mock Govt App).
 * Contains only core BolForm fields on a single form screen.
 */
class MiniDashboardActivity : AppCompatActivity() {

    private lateinit var recordsContainer: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F4F6F9"))
        }

        // Govt Teal Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#004D40"))
            setPadding(40, 34, 40, 34)
        }
        header.addView(TextView(this).apply {
            text = "MINISTRY OF HEALTH • MOCK PORTAL"
            setTextColor(Color.parseColor("#B2DFDB"))
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
        })
        header.addView(TextView(this).apply {
            text = "RCH Mini Portal (Core Visit)"
            setTextColor(Color.WHITE)
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 6, 0, 2)
        })
        root.addView(header)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 28, 32, 40)
        }

        // Entry CTA button (matched by FormRunner)
        val fillBtn = Button(this).apply {
            text = "Fill Blank Form"
            setBackgroundColor(Color.parseColor("#00695C"))
            setTextColor(Color.WHITE)
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setPadding(24, 30, 24, 30)
            setOnClickListener {
                startActivity(Intent(this@MiniDashboardActivity, MiniFormActivity::class.java))
            }
        }
        body.addView(fillBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 16 })

        val clearBtn = Button(this).apply {
            text = "Clear Saved Entries"
            setBackgroundColor(Color.parseColor("#B71C1C"))
            setTextColor(Color.WHITE)
            textSize = 12f
            setOnClickListener {
                MiniStore.clearAll(this@MiniDashboardActivity)
                refreshList()
                Toast.makeText(this@MiniDashboardActivity, "Cleared", Toast.LENGTH_SHORT).show()
            }
        }
        body.addView(clearBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 24 })

        body.addView(TextView(this).apply {
            text = "Saved RCH Mini Entries"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#004D40"))
            setPadding(0, 0, 0, 12)
        })

        recordsContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(recordsContainer)

        scroll.addView(body)
        root.addView(scroll)
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        refreshList()
    }

    private fun refreshList() {
        val list = MiniStore.getAll(this)
        recordsContainer.removeAllViews()
        if (list.isEmpty()) {
            recordsContainer.addView(TextView(this).apply {
                text = "No entries yet. Tap 'Fill Blank Form' or run BolForm crawler."
                textSize = 13f
                setTextColor(Color.GRAY)
            })
            return
        }

        val fmt = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
        for (item in list) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    setColor(Color.WHITE)
                    cornerRadius = 14f
                    setStroke(2, Color.parseColor("#CFD8DC"))
                }
                setPadding(22, 18, 22, 18)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 12 }
            }
            card.addView(TextView(this).apply {
                text = "${item.patientName.ifBlank { "Unknown" }} (${item.ageYears.ifBlank { "?" }}y • ${item.gender.ifBlank { "-" }})"
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#111827"))
            })
            card.addView(TextView(this).apply {
                text = "BP: ${item.bpSystolic}/${item.bpDiastolic} | Temp: ${item.tempF}°F | HH: ${item.householdId}"
                textSize = 12f
                setTextColor(Color.parseColor("#374151"))
                setPadding(0, 4, 0, 2)
            })
            if (item.symptoms.isNotBlank() || item.medicines.isNotBlank()) {
                card.addView(TextView(this).apply {
                    text = "Symptoms: ${item.symptoms.ifBlank { "-" }} | Meds: ${item.medicines.ifBlank { "-" }}"
                    textSize = 12f
                    setTextColor(Color.parseColor("#4B5563"))
                })
            }
            card.addView(TextView(this).apply {
                text = "Date: ${item.visitDate} • Saved: ${fmt.format(Date(item.savedAtMs))}"
                textSize = 11f
                setTextColor(Color.GRAY)
                setPadding(0, 4, 0, 0)
            })
            recordsContainer.addView(card)
        }
    }
}
