package com.cscec.sitestamp.core.data

import com.cscec.sitestamp.core.model.ContractFields
import com.cscec.sitestamp.core.model.PhotoRecord
import com.cscec.sitestamp.core.model.Project
import com.cscec.sitestamp.core.model.Template
import com.cscec.sitestamp.core.model.TemplateField
import com.cscec.sitestamp.core.model.WatermarkStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ProjectRepository(private val db: AppDatabase) {
    private val dao = db.projectDao()
    private val defaultMutex = Mutex()

    fun observeProjects(): Flow<List<Project>> =
        dao.observeAll().map { list -> list.map { it.toModel() } }

    /** 首启没有项目时自动建一个默认项目；没有默认时把第一个设为默认。 */
    suspend fun ensureDefaultProject(): Project = defaultMutex.withLock {
        dao.getDefault()?.let { return@withLock it.toModel() }
        dao.getFirst()?.let { first ->
            dao.setDefaultOnly(first.id)
            return@withLock first.copy(isDefault = true).toModel()
        }
        val now = System.currentTimeMillis()
        val id = dao.insert(ProjectEntity(name = "默认项目", company = "", isDefault = true, createdAt = now))
        Project(id = id, name = "默认项目", company = "", isDefault = true, createdAt = now)
    }

    suspend fun createProject(name: String, company: String): Long {
        val isFirst = dao.count() == 0
        val id = dao.insert(
            ProjectEntity(
                name = name.trim(),
                company = company.trim(),
                isDefault = isFirst,
                createdAt = System.currentTimeMillis()
            )
        )
        dao.setDefaultOnly(id)
        return id
    }

    suspend fun setDefault(id: Long) = dao.setDefaultOnly(id)

    suspend fun deleteProject(project: Project) {
        // 字段按模板子查询删除，必须在模板之前删，否则子查询查不到模板、字段残留
        db.fieldDao().deleteByProject(project.id)
        db.templateDao().deleteByProject(project.id)
        db.photoDao().deleteByProject(project.id)
        dao.getById(project.id)?.let { dao.delete(it) }
        // 删掉当前默认后，把剩下的第一个设为默认；删空了则重建一个默认项目，保证 App 始终可用
        if (dao.getDefault() == null) {
            dao.getFirst()?.let { dao.setDefaultOnly(it.id) }
        }
        if (dao.count() == 0) {
            dao.insert(ProjectEntity(name = "默认项目", company = "", isDefault = true, createdAt = System.currentTimeMillis()))
        }
    }

    suspend fun updateInfo(id: Long, name: String, company: String) =
        dao.updateInfo(id, name.trim(), company.trim())
}

class TemplateRepository(private val db: AppDatabase) {
    private val dao = db.templateDao()
    private val fieldDao = db.fieldDao()
    private val seedMutex = Mutex()

    private val defaultTemplateNames = listOf("日常巡查", "隐患整改", "施工进度", "专项检查", "通用模板")

    fun observeTemplates(projectId: Long): Flow<List<Template>> =
        dao.observeByProject(projectId).map { list -> list.map { it.toModel() } }

    fun observeFields(templateId: Long): Flow<List<TemplateField>> =
        fieldDao.observeByTemplate(templateId).map { list -> list.map { it.toModel() } }

    /** 新项目自动初始化 5 个默认模板（幂等：已有模板时不重复建）。 */
    suspend fun ensureTemplates(projectId: Long) {
        seedMutex.withLock {
            if (dao.countByProject(projectId) > 0) return@withLock
            val style = WatermarkStyle().toJson()
            defaultTemplateNames.forEachIndexed { index, name ->
                val id = dao.insert(
                    TemplateEntity(
                        projectId = projectId,
                        name = name,
                        styleConfig = style,
                        isDefault = index == 0,
                        sortOrder = index
                    )
                )
                fieldDao.insertAll(fixedFieldEntities(id))
            }
        }
    }

    suspend fun getDefault(projectId: Long): Template? = dao.getDefault(projectId)?.toModel()

    suspend fun addTemplate(projectId: Long, name: String): Long {
        val isFirst = dao.countByProject(projectId) == 0
        val id = dao.insert(
            TemplateEntity(
                projectId = projectId,
                name = name.trim(),
                styleConfig = WatermarkStyle().toJson(),
                isDefault = isFirst,
                sortOrder = dao.countByProject(projectId).toInt()
            )
        )
        fieldDao.insertAll(fixedFieldEntities(id))
        return id
    }

    suspend fun deleteTemplate(template: Template) {
        fieldDao.deleteByTemplate(template.id)
        dao.getById(template.id)?.let { dao.delete(it) }
        if (dao.getDefault(template.projectId) == null) {
            dao.getFirst(template.projectId)?.let { dao.setDefaultExclusive(template.projectId, it.id) }
        }
    }

    suspend fun setDefault(projectId: Long, templateId: Long) =
        dao.setDefaultExclusive(projectId, templateId)

    suspend fun updateStyle(templateId: Long, json: String) =
        dao.updateStyleConfig(templateId, json)

    /** 幂等补齐固定字段（老模板 / 手工导入的模板也适用）。 */
    suspend fun ensureFixedFields(templateId: Long) {
        seedMutex.withLock {
            val existing = fieldDao.getByTemplate(templateId)
            val existingKeys = existing.mapNotNull { it.contractKey }.toSet()
            val missing = ContractFields.INPUT_FIELDS
                .filter { it.key !in existingKeys }
                .map { def ->
                    FieldEntity(
                        templateId = templateId,
                        fieldKey = def.key,
                        label = def.label,
                        defaultValue = def.default,
                        fieldType = def.type,
                        options = def.options.takeIf { it.isNotEmpty() }?.joinToString(","),
                        sortOrder = def.order,
                        contractKey = def.key,
                        isFixed = true
                    )
                }
            if (missing.isNotEmpty()) fieldDao.insertAll(missing)
        }
    }

    private fun fixedFieldEntities(templateId: Long): List<FieldEntity> =
        ContractFields.INPUT_FIELDS.map { def ->
            FieldEntity(
                templateId = templateId,
                fieldKey = def.key,
                label = def.label,
                defaultValue = def.default,
                fieldType = def.type,
                options = def.options.takeIf { it.isNotEmpty() }?.joinToString(","),
                sortOrder = def.order,
                contractKey = def.key,
                isFixed = true
            )
        }
}

class PhotoRecordRepository(private val db: AppDatabase) {
    private val dao = db.photoDao()

    fun observeRecent(): Flow<List<PhotoRecord>> =
        dao.observeRecent().map { list -> list.map { it.toModel() } }

    suspend fun insert(record: PhotoRecordEntity): Long = dao.insert(record)
}
