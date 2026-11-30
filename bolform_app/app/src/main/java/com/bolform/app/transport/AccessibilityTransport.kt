package com.bolform.app.transport

import com.bolform.app.accessibility.QueueManager
import com.bolform.app.data.db.FillJobDao
import com.bolform.app.data.entity.FillJob
import com.bolform.app.data.entity.FillJobStatus
import com.bolform.app.data.entity.FormProfile
import com.bolform.app.data.model.CanonicalRecord

/**
 * Primary transport using Android AccessibilityService for apps without an API (like ODK Collect).
 */
class AccessibilityTransport(
    private val queueManager: QueueManager,
    private val fillJobDao: FillJobDao
) : FormTransport {

    override val transportType: String = "AccessibilityService"

    override fun canHandle(targetPackage: String): Boolean {
        return targetPackage == "org.odk.collect.android" || targetPackage == "com.bolform.app"
    }

    override suspend fun fillForm(
        job: FillJob,
        profile: FormProfile,
        record: CanonicalRecord
    ): TransportResult {
        // Enqueue job as CONFIRMED in Room
        val confirmedJob = job.copy(
            status = FillJobStatus.CONFIRMED,
            updatedAt = System.currentTimeMillis()
        )
        fillJobDao.insertOrUpdate(confirmedJob)

        // Trigger QueueManager to process single-flight queue
        queueManager.startProcessingQueue()

        return TransportResult.Success(fillMs = 0, verifyMs = 0)
    }
}
