package com.cscec.sitestamp.core.model

data class Project(
    val id: Long = 0,
    val name: String,
    val company: String,
    val logoPath: String? = null,
    val isDefault: Boolean = false,
    val createdAt: Long = 0L
)

data class Template(
    val id: Long = 0,
    val projectId: Long,
    val name: String,
    val styleConfig: String = "{}",
    val isDefault: Boolean = false,
    val sortOrder: Int = 0
)

data class TemplateField(
    val id: Long = 0,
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

data class PhotoRecord(
    val id: Long = 0,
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
