package com.bolform.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.bolform.app.data.entity.FillJob
import com.bolform.app.data.entity.FillJobStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface FillJobDao {
    @Query("SELECT * FROM fill_jobs ORDER BY updatedAt DESC")
    fun getAllJobs(): Flow<List<FillJob>>

    @Query("SELECT * FROM fill_jobs WHERE visitId = :visitId")
    fun getJobsForVisit(visitId: String): Flow<List<FillJob>>

    @Query("SELECT * FROM fill_jobs WHERE jobId = :jobId LIMIT 1")
    suspend fun getJobById(jobId: String): FillJob?

    @Query("SELECT * FROM fill_jobs WHERE status = :status ORDER BY updatedAt ASC")
    suspend fun getJobsByStatus(status: FillJobStatus): List<FillJob>

    @Query("SELECT * FROM fill_jobs WHERE status IN ('CONFIRMED', 'FILLING') ORDER BY updatedAt ASC LIMIT 1")
    suspend fun getNextExecutableJob(): FillJob?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(job: FillJob)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(jobs: List<FillJob>)

    @Update
    suspend fun update(job: FillJob)

    @Query("UPDATE fill_jobs SET status = :newStatus, failedStep = :failedStep, updatedAt = :timestamp WHERE jobId = :jobId")
    suspend fun updateStatus(jobId: String, newStatus: FillJobStatus, failedStep: String? = null, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE fill_jobs SET status = 'NEEDS_ATTENTION', failedStep = 'Superseded', targetError = 'Replaced by newer visit submission', updatedAt = :timestamp WHERE status IN ('CONFIRMED', 'FILLING') AND visitId != :currentVisitId")
    suspend fun supersedeOldPendingJobs(currentVisitId: String, timestamp: Long = System.currentTimeMillis())

    @Query("SELECT * FROM fill_jobs WHERE status = 'FILLING'")
    suspend fun getStaleFillingJobs(): List<FillJob>

    @Query("SELECT * FROM fill_jobs WHERE status = 'VERIFYING'")
    suspend fun getStaleVerifyingJobs(): List<FillJob>
}
