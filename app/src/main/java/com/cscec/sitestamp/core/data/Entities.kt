package com.cscec.sitestamp.core.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.cscec.sitestamp.core.model.PhotoRecord
import com.cscec.sitestamp.core.model.Project
import com.cscec.sitestamp.core.model.Template
import com.cscec.sitestamp.core.model.TemplateField

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val company: String,
    val logoPath: String? = null,
    val isDefault: Boolean = false,
    val createdAt: Long = 0L
)

@Entity(tableName = "templates")
data class TemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val name: String,
    val styleConfig: String = "{}",
    val isDefault: Boolean = false,
    val sortOrder: Int = 0
)

@Entity(tableName = "template_fields")
data class FieldEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val templateId: Long,
    val fieldKey: String,
    val label: String,
    val defaultValue: String? = null,
    val fieldType: String = "text",
    val options: String? = null,
    val isVisible: Boolean = true,
    val sortOrder: Int = 0,
    val contractKey: String? = null,
    val isFixed: Boolean = false
)

@Entity(tableName = "photo_records")
data class PhotoRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val templateId: Long,
    val originalUri: String,
    val watermarkedUri: String,
    val capturedAt: Long,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracy: Float? = null,
    val fieldSnapshot: String = ""
)

fun ProjectEntity.toModel() = Project(id, name, company, logoPath, isDefault, createdAt)
fun TemplateEntity.toModel() = Template(id, projectId, name, styleConfig, isDefault, sortOrder)
fun FieldEntity.toModel() = TemplateField(
    id, templateId, fieldKey, label, defaultValue, fieldType, options,
    isVisible, sortOrder, contractKey, isFixed
)
fun PhotoRecordEntity.toModel() = PhotoRecord(
    id, projectId, templateId, originalUri, watermarkedUri, capturedAt,
    latitude, longitude, accuracy, fieldSnapshot
)
