package com.bolform.app.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class WidgetType {
    TEXT,
    NUMBER,
    DROPDOWN,
    CHOICE,
    DATE
}

data class FieldDefinition(
    val fieldId: String,
    val labelText: String,
    val canonicalField: String, // Maps to CanonicalRecord property name
    val widgetType: WidgetType,
    val required: Boolean = false,
    val safeDefault: String? = null, // for non-visit/non-health fields only
    val transformRule: String? = null, // e.g. "SPLIT_BP_SYS", "SPLIT_BP_DIA", "DATE_DD_MM_YYYY", "ENUM_MAP:F->Female,M->Male"
    val options: List<String> = emptyList() // Options for DROPDOWN / CHOICE
)

@Entity(tableName = "form_profiles")
data class FormProfile(
    @PrimaryKey
    val profileId: String,
    val targetPackage: String,
    val testedVersionCode: Long,
    val formTitle: String,
    val fieldsJson: String // Serialized List<FieldDefinition>
)
