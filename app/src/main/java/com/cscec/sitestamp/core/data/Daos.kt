package com.cscec.sitestamp.core.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY isDefault DESC, createdAt ASC")
    fun observeAll(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE isDefault = 1 LIMIT 1")
    suspend fun getDefault(): ProjectEntity?

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ProjectEntity?

    @Query("SELECT * FROM projects ORDER BY isDefault DESC, createdAt ASC LIMIT 1")
    suspend fun getFirst(): ProjectEntity?

    @Query("SELECT COUNT(*) FROM projects")
    suspend fun count(): Int

    @Insert
    suspend fun insert(entity: ProjectEntity): Long

    @Query("UPDATE projects SET isDefault = CASE WHEN id = :id THEN 1 ELSE 0 END")
    suspend fun setDefaultOnly(id: Long)

    @Delete
    suspend fun delete(entity: ProjectEntity)

    @Query("UPDATE projects SET name = :name, company = :company WHERE id = :id")
    suspend fun updateInfo(id: Long, name: String, company: String)
}

@Dao
interface TemplateDao {
    @Query("SELECT * FROM templates WHERE projectId = :projectId ORDER BY sortOrder ASC, id ASC")
    fun observeByProject(projectId: Long): Flow<List<TemplateEntity>>

    @Query("SELECT * FROM templates WHERE projectId = :projectId ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllByProject(projectId: Long): List<TemplateEntity>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM templates WHERE projectId = :projectId")
    suspend fun maxSortOrder(projectId: Long): Int

    @Query("SELECT * FROM templates WHERE projectId = :projectId AND isDefault = 1 LIMIT 1")
    suspend fun getDefault(projectId: Long): TemplateEntity?

    @Query("SELECT * FROM templates WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TemplateEntity?

    @Query("SELECT * FROM templates WHERE projectId = :projectId ORDER BY sortOrder ASC, id ASC LIMIT 1")
    suspend fun getFirst(projectId: Long): TemplateEntity?

    @Query("SELECT COUNT(*) FROM templates WHERE projectId = :projectId")
    suspend fun countByProject(projectId: Long): Int

    @Insert
    suspend fun insert(entity: TemplateEntity): Long

    @Delete
    suspend fun delete(entity: TemplateEntity)

    @Query("DELETE FROM templates WHERE projectId = :projectId")
    suspend fun deleteByProject(projectId: Long)

    @Query("UPDATE templates SET isDefault = CASE WHEN id = :id THEN 1 ELSE 0 END WHERE projectId = :projectId")
    suspend fun setDefaultExclusive(projectId: Long, id: Long)

    @Query("UPDATE templates SET styleConfig = :json WHERE id = :id")
    suspend fun updateStyleConfig(id: Long, json: String)
}

@Dao
interface FieldDao {
    @Query("SELECT * FROM template_fields WHERE templateId = :templateId ORDER BY sortOrder ASC")
    fun observeByTemplate(templateId: Long): Flow<List<FieldEntity>>

    @Query("SELECT * FROM template_fields WHERE templateId = :templateId ORDER BY sortOrder ASC")
    suspend fun getByTemplate(templateId: Long): List<FieldEntity>

    @Insert
    suspend fun insertAll(fields: List<FieldEntity>)

    @Query("DELETE FROM template_fields WHERE templateId = :templateId")
    suspend fun deleteByTemplate(templateId: Long)

    @Query("DELETE FROM template_fields WHERE templateId IN (SELECT id FROM templates WHERE projectId = :projectId)")
    suspend fun deleteByProject(projectId: Long)
}

@Dao
interface PhotoRecordDao {
    @Query("SELECT * FROM photo_records ORDER BY capturedAt DESC LIMIT 100")
    fun observeRecent(): Flow<List<PhotoRecordEntity>>

    @Insert
    suspend fun insert(entity: PhotoRecordEntity): Long

    @Query("DELETE FROM photo_records WHERE projectId = :projectId")
    suspend fun deleteByProject(projectId: Long)
}
