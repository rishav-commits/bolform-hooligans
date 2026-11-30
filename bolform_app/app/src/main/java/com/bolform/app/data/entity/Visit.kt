package com.bolform.app.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "visits")
data class Visit(
    @PrimaryKey
    val visitId: String = UUID.randomUUID().toString(),
    val householdId: String,
    val transcript: String = "",
    val canonicalValuesJson: String = "{}",
    val sourceSentencesJson: String = "{}",
    val confirmedAt: Long? = null,
    val dictationMs: Long = 0L,
    val editMs: Long = 0L,
    val validationMs: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)
