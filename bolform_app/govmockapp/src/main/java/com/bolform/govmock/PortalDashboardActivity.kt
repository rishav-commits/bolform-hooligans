package com.bolform.govmock

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Mock Government Health Portal Dashboard (NHM e-Swasthya).
 * Separate standalone APK (com.bolform.govmock) for testing UI crawlers and BolForm's AccessibilityTransport.
 */
class PortalDashboardActivity : AppCompatActivity() {

    private lateinit var recordsContainer: LinearLayout
    private lateinit var totalCountView: TextView
    private lateinit var pendingCountView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F2F4F8"))
        }

        // Tricolor accent strip
        val tricolorRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 10)
        }
        tricolorRow.addView(View(this).apply {
            setBackgroundColor(Color.parseColor("#FF9933"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        })
        tricolorRow.addView(View(this).apply {
            setBackgroundColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        })
        tricolorRow.addView(View(this).apply {
            setBackgroundColor(Color.parseColor("#138808"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        })
        root.addView(tricolorRow)

        // Govt Portal Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B3D91"))
            setPadding(40, 36, 40, 36)
        }
        header.addView(TextView(this).apply {
            text = "NATIONAL HEALTH MISSION • MOCK PORTAL"
            setTextColor(Color.parseColor("#BBDEFB"))
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
        })
        header.addView(TextView(this).apply {
            text = "e-Swasthya ASHA Data Portal"
            setTextColor(Color.WHITE)
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 6, 0, 4)
        })
        header.addView(TextView(this).apply {
            text = "PHC Rampur • Block Sadar • Worker ID: ASHA-UP-204"
            setTextColor(Color.parseColor("#E3F2FD"))
            textSize = 12f
        })
        root.addView(header)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 28, 32, 48)
        }

        // Stats Row
        val statsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.bottomMargin = 24
            layoutParams = lp
        }

        totalCountView = TextView(this)
        pendingCountView = TextView(this)
        statsRow.addView(buildStatCard("Total Submitted", totalCountView, "#0B3D91").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 12
            }
        })
        statsRow.addView(buildStatCard("Pending Sync", pendingCountView, "#E65100").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 12
            }
        })
        body.addView(statsRow)

        // Primary Action Button — easy target for UI crawler & worker
        val fillBtn = Button(this).apply {
            text = "Fill Blank Form — Beneficiary Visit"
            setBackgroundColor(Color.parseColor("#138808"))
            setTextColor(Color.WHITE)
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setPadding(24, 32, 24, 32)
            setOnClickListener {
                startActivity(Intent(this@PortalDashboardActivity, GovtFormActivity::class.java))
            }
        }
        body.addView(fillBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = 20
        })

        // Secondary Actions Row
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.bottomMargin = 28
            layoutParams = lp
        }

        val syncBtn = Button(this).apply {
            text = "Sync to Server (Mock)"
            setBackgroundColor(Color.parseColor("#1565C0"))
            setTextColor(Color.WHITE)
            textSize = 12f
            setOnClickListener {
                SubmissionStore.markAllSynced(this@PortalDashboardActivity)
                refreshSubmissions()
                Toast.makeText(this@PortalDashboardActivity, "All records marked Synced (Mock)", Toast.LENGTH_SHORT).show()
            }
        }
        val clearBtn = Button(this).apply {
            text = "Clear Records"
            setBackgroundColor(Color.parseColor("#B71C1C"))
            setTextColor(Color.WHITE)
            textSize = 12f
            setOnClickListener {
                SubmissionStore.clearAll(this@PortalDashboardActivity)
                refreshSubmissions()
                Toast.makeText(this@PortalDashboardActivity, "Mock records cleared", Toast.LENGTH_SHORT).show()
            }
        }
        actionRow.addView(syncBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = 10
        })
        actionRow.addView(clearBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = 10
        })
        body.addView(actionRow)

        // Submitted Records Section
        body.addView(TextView(this).apply {
            text = "Submitted Beneficiary Records"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1A237E"))
            setPadding(0, 0, 0, 14)
        })

        recordsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        body.addView(recordsContainer)

        scroll.addView(body)
        root.addView(scroll)
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        refreshSubmissions()
    }

    private fun buildStatCard(label: String, valueView: TextView, accentHex: String): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = 16f
                setStroke(2, Color.parseColor("#DCE3EE"))
            }
            setPadding(24, 20, 24, 20)
            gravity = Gravity.CENTER_HORIZONTAL

            valueView.apply {
                text = "0"
                textSize = 24f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(accentHex))
            }
            addView(valueView)
            addView(TextView(this@PortalDashboardActivity).apply {
                text = label
                textSize = 12f
                setTextColor(Color.DKGRAY)
            })
        }
    }

    private fun refreshSubmissions() {
        val list = SubmissionStore.getAll(this)
        totalCountView.text = list.size.toString()
        pendingCountView.text = list.count { !it.synced }.toString()

        recordsContainer.removeAllViews()
        if (list.isEmpty()) {
            recordsContainer.addView(TextView(this).apply {
                text = "No forms submitted yet. Tap 'Fill Blank Form' or run BolForm crawler."
                textSize = 13f
                setTextColor(Color.GRAY)
                setPadding(16, 24, 16, 24)
            })
            return
        }

        val fmt = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
        for (item in list) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    setColor(Color.WHITE)
                    cornerRadius = 16f
                    setStroke(2, Color.parseColor("#DCE3EE"))
                }
                setPadding(24, 20, 24, 20)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = 14
                layoutParams = lp
            }

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            topRow.addView(TextView(this).apply {
                text = "${item.patientName.ifBlank { "Unknown" }} (${item.ageYears.ifBlank { "?" }}y • ${item.gender.ifBlank { "-" }})"
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#111827"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            topRow.addView(TextView(this).apply {
                text = if (item.synced) "SYNCED" else "SAVED"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (item.synced) Color.parseColor("#138808") else Color.parseColor("#0B3D91"))
            })
            card.addView(topRow)

            val vitals = buildList {
                if (item.bpSystolic.isNotBlank() && item.bpDiastolic.isNotBlank()) {
                    add("BP: ${item.bpSystolic}/${item.bpDiastolic}")
                }
                if (item.tempF.isNotBlank()) add("Temp: ${item.tempF}°F")
                if (item.pulseRate.isNotBlank()) add("Pulse: ${item.pulseRate}")
                if (item.spO2.isNotBlank()) add("SpO2: ${item.spO2}%")
            }.joinToString(" | ")

            if (vitals.isNotBlank()) {
                card.addView(TextView(this).apply {
                    text = vitals
                    textSize = 13f
                    setTextColor(Color.parseColor("#374151"))
                    setPadding(0, 6, 0, 2)
                })
            }

            if (item.symptoms.isNotBlank() || item.medicines.isNotBlank()) {
                card.addView(TextView(this).apply {
                    text = "Symptoms: ${item.symptoms.ifBlank { "-" }} • Meds: ${item.medicines.ifBlank { "-" }}"
                    textSize = 12f
                    setTextColor(Color.parseColor("#4B5563"))
                    setPadding(0, 4, 0, 2)
                })
            }

            card.addView(TextView(this).apply {
                text = "HH: ${item.householdId.ifBlank { "-" }} • ID: ${item.instanceId.ifBlank { "-" }} • ${fmt.format(Date(item.savedAtMs))}"
                textSize = 11f
                setTextColor(Color.GRAY)
                setPadding(0, 6, 0, 0)
            })

            recordsContainer.addView(card)
        }
    }
}
