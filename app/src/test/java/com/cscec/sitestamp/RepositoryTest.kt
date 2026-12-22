package com.cscec.sitestamp

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.cscec.sitestamp.core.data.AppDatabase
import com.cscec.sitestamp.core.data.ProjectRepository
import com.cscec.sitestamp.core.data.TemplateRepository
import com.cscec.sitestamp.core.model.ContractFields
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class RepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var projects: ProjectRepository
    private lateinit var templates: TemplateRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        projects = ProjectRepository(db)
        templates = TemplateRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun ensureDefaultProjectIsIdempotent() = runBlocking {
        val first = projects.ensureDefaultProject()
        val second = projects.ensureDefaultProject()
        assertEquals(first.id, second.id)
        assertEquals(1, projects.observeProjects().first().size)
    }

    @Test
    fun ensureTemplatesSeedsFiveTemplatesWithFixedFields() = runBlocking {
        val project = projects.ensureDefaultProject()
        templates.ensureTemplates(project.id)
        templates.ensureTemplates(project.id)

        val list = templates.observeTemplates(project.id).first()
        assertEquals(listOf("日常巡查", "隐患整改", "施工进度", "专项检查", "通用模板"), list.map { it.name })
        assertTrue(list.first().isDefault)

        val fields = templates.observeFields(list.first().id).first()
        assertEquals(
            listOf(ContractFields.MATTER, ContractFields.CONTENT),
            fields.map { it.contractKey }
        )
        assertTrue(fields.all { it.isFixed })
    }

    @Test
    fun ensureFixedFieldsIsIdempotent() = runBlocking {
        val project = projects.ensureDefaultProject()
        templates.ensureTemplates(project.id)
        val template = templates.getDefault(project.id)!!

        templates.ensureFixedFields(template.id)
        templates.ensureFixedFields(template.id)

        val fields = templates.observeFields(template.id).first()
        assertEquals(2, fields.size)
    }

    @Test
    fun deleteProjectCascadesTemplatesFieldsAndRecords() = runBlocking {
        val project = projects.ensureDefaultProject()
        templates.ensureTemplates(project.id)
        val template = templates.getDefault(project.id)!!
        db.photoDao().insert(
            com.cscec.sitestamp.core.data.PhotoRecordEntity(
                projectId = project.id,
                templateId = template.id,
                originalUri = "o",
                watermarkedUri = "w",
                capturedAt = 1L
            )
        )

        projects.deleteProject(project)

        // 旧项目的模板 / 字段 / 记录全部级联清理；删空后自动重建一个默认项目
        assertTrue(templates.observeTemplates(project.id).first().isEmpty())
        assertTrue(templates.observeFields(template.id).first().isEmpty())
        assertTrue(db.photoDao().observeRecent().first().isEmpty())
        val remaining = projects.observeProjects().first()
        assertEquals(1, remaining.size)
        assertEquals("默认项目", remaining.first().name)
        assertNotNull(projects.ensureDefaultProject())
    }
}
