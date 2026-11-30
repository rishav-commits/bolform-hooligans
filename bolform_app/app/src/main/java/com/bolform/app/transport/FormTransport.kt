package com.bolform.app.transport

import com.bolform.app.data.entity.FillJob
import com.bolform.app.data.entity.FormProfile
import com.bolform.app.data.model.CanonicalRecord

sealed class TransportResult {
    data class Success(val fillMs: Long, val verifyMs: Long) : TransportResult()
    data class NeedsAttention(val failedStep: String, val errorReason: String) : TransportResult()
    data class Unknown(val reason: String, val possibleDuplicate: Boolean) : TransportResult()
}

/**
 * Transport Abstraction:
 * Decouples form submission mechanism (AccessibilityService vs direct Intent/API)
 * from the data and validation layers.
 */
interface FormTransport {
    val transportType: String
    fun canHandle(targetPackage: String): Boolean
    suspend fun fillForm(job: FillJob, profile: FormProfile, record: CanonicalRecord): TransportResult
}
