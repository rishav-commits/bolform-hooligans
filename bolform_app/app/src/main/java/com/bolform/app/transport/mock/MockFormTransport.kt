package com.bolform.app.transport.mock

import com.bolform.app.data.db.FillJobDao
import com.bolform.app.data.entity.FillJob
import com.bolform.app.data.entity.FillJobStatus
import com.bolform.app.data.entity.FormProfile
import com.bolform.app.data.model.CanonicalRecord
import com.bolform.app.transport.FormTransport
import com.bolform.app.transport.TransportResult
import kotlinx.coroutines.delay

/**
 * Transport for Mock Form: Can execute locally or via AccessibilityService to demonstrate
 * one canonical record filling two distinct forms.
 */
class MockFormTransport(
    private val fillJobDao: FillJobDao
) : FormTransport {

    override val transportType: String = "MockFormTransport"

    override fun canHandle(targetPackage: String): Boolean {
        return targetPackage == "com.bolform.app.mock" || targetPackage == "com.bolform.app"
    }

    override suspend fun fillForm(
        job: FillJob,
        profile: FormProfile,
        record: CanonicalRecord
    ): TransportResult {
        val startTime = System.currentTimeMillis()

        fillJobDao.updateStatus(job.jobId, FillJobStatus.FILLING)
        delay(400) // Simulate UI field filling and interaction

        fillJobDao.updateStatus(job.jobId, FillJobStatus.VERIFYING)
        delay(200) // Simulate verification before save

        val fillDuration = System.currentTimeMillis() - startTime
        val verifyDuration = 150L

        fillJobDao.insertOrUpdate(
            job.copy(
                status = FillJobStatus.SAVED,
                fillMs = fillDuration,
                verifyMs = verifyDuration,
                updatedAt = System.currentTimeMillis()
            )
        )

        return TransportResult.Success(fillMs = fillDuration, verifyMs = verifyDuration)
    }
}
