package com.bolform.app.accessibility

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.bolform.app.data.db.FillJobDao
import com.bolform.app.data.db.FormProfileDao
import com.bolform.app.data.db.VisitDao
import com.bolform.app.data.entity.FieldDefinition
import com.bolform.app.data.entity.FillJob
import com.bolform.app.data.entity.FillJobStatus
import com.bolform.app.data.model.CanonicalRecord
import com.bolform.app.transport.TransportResult
import com.bolform.app.ui.MainActivity
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * QueueManager: Single-flight execution queue.
 * - Enforces pre-flight checks (testedVersionCode check).
 * - Keeps screen awake only during active jobs via 1x1 transparent overlay with FLAG_KEEP_SCREEN_ON.
 * - Posts OEM completion notifications and returns to BolForm.
 */
class QueueManager(
    private val context: Context,
    private val visitDao: VisitDao,
    private val formProfileDao: FormProfileDao,
    private val fillJobDao: FillJobDao,
    private val verifier: Verifier,
    private val formRunner: FormRunner = FormRunner(),
    private val gson: Gson = Gson()
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val _isFilling = MutableStateFlow(false)
    val isFilling: StateFlow<Boolean> = _isFilling

    private val _activeJobId = MutableStateFlow<String?>(null)
    val activeJobId: StateFlow<String?> = _activeJobId

    private val _lastCompletedBatch = MutableStateFlow<Pair<String, Long>?>(null)
    val lastCompletedBatch: StateFlow<Pair<String, Long>?> = _lastCompletedBatch

    private var lastProcessedVisitId: String? = null
    private var keepAwakeOverlayView: View? = null

    /** Latest FSM-segmented field map from SpeechSegmentationEngine (comma-free STT). */
    private var pendingSegmentedFieldMap: Map<String, String> = emptyMap()

    /** Call this BEFORE startProcessingQueue() to pass the FSM field map into the fill run. */
    fun setSegmentedFieldMap(fieldMap: Map<String, String>) {
        pendingSegmentedFieldMap = fieldMap
    }

    companion object {
        const val NOTIFICATION_CHANNEL_ID = "bolform_completion_channel"
        const val NOTIFICATION_ID = 1001

        @SuppressLint("StaticFieldLeak")
        @Volatile
        var instance: QueueManager? = null

        fun init(
            context: Context,
            visitDao: VisitDao,
            formProfileDao: FormProfileDao,
            fillJobDao: FillJobDao
        ): QueueManager {
            return instance ?: synchronized(this) {
                instance ?: QueueManager(
                    context.applicationContext,
                    visitDao,
                    formProfileDao,
                    fillJobDao,
                    Verifier(fillJobDao)
                ).also { instance = it }
            }
        }
    }

    fun hasActiveJob(): Boolean = _isFilling.value

    fun startProcessingQueue() {
        if (_isFilling.value) return
        scope.launch {
            processNextJob()
        }
    }

    private suspend fun processNextJob() {
        val nextJob = fillJobDao.getNextExecutableJob() ?: run {
            _isFilling.value = false
            _activeJobId.value = null
            onQueueCompleted()
            return
        }

        _isFilling.value = true
        _activeJobId.value = nextJob.jobId
        lastProcessedVisitId = nextJob.visitId

        val visit = visitDao.getVisitById(nextJob.visitId)
        val profile = formProfileDao.getProfileById(nextJob.profileId)

        if (visit == null || profile == null) {
            fillJobDao.updateStatus(
                nextJob.jobId,
                FillJobStatus.NEEDS_ATTENTION,
                failedStep = "PreFlight",
                timestamp = System.currentTimeMillis()
            )
            processNextJob()
            return
        }

        val canonicalRecord = try {
            gson.fromJson(visit.canonicalValuesJson, CanonicalRecord::class.java)
        } catch (_: Exception) {
            null
        } ?: CanonicalRecord()

        // If a segmented field map from FSM speech parsing is available, overlay it onto the record
        val fieldMap = pendingSegmentedFieldMap
        val recordToUse = if (fieldMap.isNotEmpty()) {
            val fieldDefs: List<FieldDefinition> = try {
                val listType = object : TypeToken<List<FieldDefinition>>() {}.type
                gson.fromJson<List<FieldDefinition>>(profile.fieldsJson, listType) ?: emptyList()
            } catch (_: Exception) {
                emptyList<FieldDefinition>()
            }
            Log.d("BolFormCrawler", "Enriching record with ${fieldMap.size} FSM-segmented fields")
            formRunner.buildEnrichedRecord(canonicalRecord, fieldDefs, fieldMap)
        } else {
            canonicalRecord
        }

        // Pre-Flight Check 1: Target package & version code check
        val packageCheck = checkPackageVersion(profile.targetPackage, profile.testedVersionCode)
        if (!packageCheck.first) {
            fillJobDao.insertOrUpdate(
                nextJob.copy(
                    status = FillJobStatus.NEEDS_ATTENTION,
                    failedStep = "PreFlight_VersionMismatch",
                    targetError = packageCheck.second,
                    updatedAt = System.currentTimeMillis()
                )
            )
            processNextJob()
            return
        }

        // Attach keep-awake overlay
        withContext(Dispatchers.Main) {
            attachKeepAwakeOverlay()
        }

        try {
            // Update status to FILLING
            val startedAt = System.currentTimeMillis()
            fillJobDao.insertOrUpdate(
                nextJob.copy(
                    status = FillJobStatus.FILLING,
                    startedAt = startedAt,
                    attemptCount = nextJob.attemptCount + 1,
                    updatedAt = startedAt
                )
            )

            val accessibilityService = BolFormAccessibilityService.instance
            if (accessibilityService == null) {
                fillJobDao.insertOrUpdate(
                    nextJob.copy(
                        status = FillJobStatus.NEEDS_ATTENTION,
                        failedStep = "Accessibility_Disabled",
                        targetError = "UI Navigator (Accessibility Service) is disabled. Open Link tab -> Enable.",
                        updatedAt = System.currentTimeMillis()
                    )
                )
                processNextJob()
                return
            }

            Log.d("BolFormCrawler", "Starting job ${nextJob.jobId} for ${profile.targetPackage} (${profile.formTitle})")

            // Launch target application via AccessibilityService context (exempt from Android 13+ BAL blocks)
            launchTargetApp(profile.targetPackage, accessibilityService)
            val windowReady = kotlinx.coroutines.withTimeoutOrNull(6000L) {
                while (accessibilityService.rootInActiveWindow?.packageName?.toString() != profile.targetPackage) {
                    delay(200)
                }
                true
            }
            Log.d("BolFormCrawler", "Window ready=$windowReady for ${profile.targetPackage}, active=${accessibilityService.rootInActiveWindow?.packageName}")
            if (windowReady != true) {
                delay(1000)
            }

            val rootProvider = { accessibilityService.rootInActiveWindow }
            val allWindowsProvider = {
                accessibilityService.windows?.mapNotNull { it.root } ?: listOfNotNull(accessibilityService.rootInActiveWindow)
            }

            val result = formRunner.executeFill(
                job = nextJob,
                profile = profile,
                record = recordToUse,
                rootNodeProvider = rootProvider,
                allWindowRootsProvider = allWindowsProvider,
                onBeforeSave = {
                    // Transition to VERIFYING in Room BEFORE tapping save
                    fillJobDao.updateStatus(nextJob.jobId, FillJobStatus.VERIFYING)
                }
            )

            when (result) {
                is TransportResult.Success -> {
                    fillJobDao.insertOrUpdate(
                        nextJob.copy(
                            status = FillJobStatus.SAVED,
                            fillMs = result.fillMs,
                            verifyMs = result.verifyMs,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
                is TransportResult.NeedsAttention -> {
                    fillJobDao.insertOrUpdate(
                        nextJob.copy(
                            status = FillJobStatus.NEEDS_ATTENTION,
                            failedStep = result.failedStep,
                            targetError = result.errorReason,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
                is TransportResult.Unknown -> {
                    fillJobDao.insertOrUpdate(
                        nextJob.copy(
                            status = FillJobStatus.UNKNOWN,
                            failedStep = "VERIFY_SAVE",
                            targetError = result.reason,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }
        } catch (e: Exception) {
            fillJobDao.insertOrUpdate(
                nextJob.copy(
                    status = FillJobStatus.NEEDS_ATTENTION,
                    failedStep = "Exception",
                    targetError = e.localizedMessage,
                    updatedAt = System.currentTimeMillis()
                )
            )
        } finally {
            withContext(Dispatchers.Main) {
                removeKeepAwakeOverlay()
            }
        }

        // Process next single-flight item
        processNextJob()
    }

    private fun checkPackageVersion(targetPackage: String, testedVersionCode: Long): Pair<Boolean, String?> {
        return try {
            val pm = context.packageManager
            val pInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(targetPackage, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(targetPackage, 0)
            }

            val installedVersionCode = pInfo.longVersionCode
            if (testedVersionCode != 0L && installedVersionCode != testedVersionCode) {
                Pair(false, "Version mismatch: Target $targetPackage is version $installedVersionCode, profile tested for $testedVersionCode.")
            } else {
                Pair(true, null)
            }
        } catch (e: PackageManager.NameNotFoundException) {
            Pair(false, "Target app '$targetPackage' is not installed on this device.")
        }
    }

    private fun launchTargetApp(targetPackage: String, starterContext: Context = context) {
        if (targetPackage == context.packageName) {
            val mockIntent = Intent(context, com.bolform.app.ui.screens.mockform.MockFormActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            starterContext.startActivity(mockIntent)
        } else {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(targetPackage)
            if (launchIntent != null) {
                launchIntent.addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
                starterContext.startActivity(launchIntent)
            } else {
                Log.e("BolFormCrawler", "No launch intent for $targetPackage")
            }
        }
    }

    private fun attachKeepAwakeOverlay() {
        val service = BolFormAccessibilityService.instance ?: return
        if (keepAwakeOverlayView != null) return

        try {
            val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val params = WindowManager.LayoutParams(
                1, 1,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
            }

            val view = View(service).apply {
                setBackgroundColor(Color.TRANSPARENT)
            }
            wm.addView(view, params)
            keepAwakeOverlayView = view
        } catch (_: Exception) {}
    }

    private fun removeKeepAwakeOverlay() {
        val service = BolFormAccessibilityService.instance ?: return
        val view = keepAwakeOverlayView ?: return
        try {
            val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            wm.removeView(view)
        } catch (_: Exception) {}
        keepAwakeOverlayView = null
    }

    private fun onQueueCompleted() {
        // Clear pending FSM map once the batch finishes so stale STT data never leaks to future visits
        pendingSegmentedFieldMap = emptyMap()
        lastProcessedVisitId?.let { vid ->
            _lastCompletedBatch.value = vid to System.currentTimeMillis()
        }
        // Bring BolForm to foreground via AccessibilityService if available (avoids BAL block)
        val starter: Context = BolFormAccessibilityService.instance ?: context
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("NAVIGATE_TO", "REPORT")
        }
        starter.startActivity(intent)

        // Always post completion notification as OEM fallback
        postCompletionNotification()
    }

    private fun postCompletionNotification() {
        val nm = NotificationManagerCompat.from(context)
        val channel = NotificationChannelCompat.Builder(
            NOTIFICATION_CHANNEL_ID,
            NotificationManagerCompat.IMPORTANCE_HIGH
        )
            .setName("BolForm Auto-Fill Completed")
            .setDescription("Notifications when background form filling completes")
            .build()
        nm.createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_agenda)
            .setContentTitle("BolForm Filling Completed")
            .setContentText("All scheduled forms have been processed. Tap to review reports.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        try {
            nm.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {}
    }
}
