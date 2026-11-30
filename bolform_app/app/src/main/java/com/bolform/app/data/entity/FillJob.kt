package com.bolform.app.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

enum class FillJobStatus {
    DRAFT,
    CONFIRMED,
    FILLING,
    VERIFYING,
    SAVED,
    NEEDS_ATTENTION,
    UNKNOWN
}

@Entity(tableName = "fill_jobs")
data class FillJob(
    @PrimaryKey
    val jobId: String = UUID.randomUUID().toString(),
    val visitId: String,
    val profileId: String,
    val status: FillJobStatus = FillJobStatus.DRAFT,
    val failedStep: String? = null,
    val attemptCount: Int = 0,
    val startedAt: Long = 0L,
    val fillMs: Long = 0L,
    val verifyMs: Long = 0L,
    val targetError: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)
