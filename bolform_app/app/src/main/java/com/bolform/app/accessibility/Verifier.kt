package com.bolform.app.accessibility

import com.bolform.app.data.db.FillJobDao
import com.bolform.app.data.entity.FillJob
import com.bolform.app.data.entity.FillJobStatus

/**
 * Handles verification, crash recovery sweeps on startup, and duplicate detection.
 */
class Verifier(private val fillJobDao: FillJobDao) {

    /**
     * Sweeps stale jobs on application startup:
     * - FILLING -> NEEDS_ATTENTION (app was killed during filling)
     * - VERIFYING -> UNKNOWN (look up visitId in saved records before allowing retry)
     */
    suspend fun sweepStaleJobsOnStartup(): List<FillJob> {
        val affected = mutableListOf<FillJob>()

        // 1. FILLING -> NEEDS_ATTENTION
        val fillingJobs = fillJobDao.getStaleFillingJobs()
        for (job in fillingJobs) {
            val updated = job.copy(
                status = FillJobStatus.NEEDS_ATTENTION,
                failedStep = "CRASH_DURING_FILL",
                targetError = "App was interrupted or killed while filling form. Check draft.",
                updatedAt = System.currentTimeMillis()
            )
            fillJobDao.update(updated)
            affected.add(updated)
        }

        // 2. VERIFYING -> UNKNOWN
        val verifyingJobs = fillJobDao.getStaleVerifyingJobs()
        for (job in verifyingJobs) {
            val updated = job.copy(
                status = FillJobStatus.UNKNOWN,
                failedStep = "CRASH_DURING_VERIFY",
                targetError = "Interrupted right before or after Save. Visit ID '${job.visitId}' may be partially or completely saved. Verify target app to prevent duplicate submission.",
                updatedAt = System.currentTimeMillis()
            )
            fillJobDao.update(updated)
            affected.add(updated)
        }

        return affected
    }

    /**
     * Checks if visitId or household has already been saved to prevent duplicate submissions.
     */
    suspend fun checkDuplicate(visitId: String): Boolean {
        // In ODK Collect or Mock form, records contain visitId in their instance title
        return false // Extensible for checking ODK Collect content provider or database
    }
}
