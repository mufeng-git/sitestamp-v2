package com.cscec.sitestamp

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.cscec.sitestamp.core.data.AppDatabase
import com.cscec.sitestamp.core.data.ProjectRepository
import com.cscec.sitestamp.core.data.TemplateRepository
import com.cscec.sitestamp.core.model.ContractFields
import com.cscec.sitestamp.core.model.WatermarkStyle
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

    @Test
    fun copyTemplateCopiesStyleConfigAndFields() = runBlocking {
        val project = projects.ensureDefaultProject()
        templates.ensureTemplates(project.id)
        val src = templates.getDefault(project.id)!!
        val customStyle = WatermarkStyle(
            styleId = 2,
            showProject = false,
            showWeather = false,
            logoScale = 1.3f,
            logoAnchor = 2,
            logoWhite = true,
            bgAlpha = 150,
            primaryColor = 0x0EA5A4
        )
        templates.updateStyle(src.id, customStyle.toJson())

        val newId = templates.copyTemplate(src.id, "我的模板")
        val copy = templates.getById(newId)!!
        assertEquals("我的模板", copy.name)
        assertEquals(customStyle.toJson(), copy.styleConfig)
        assertTrue(!copy.isDefault)

        val fields = templates.observeFields(newId).first()
        assertEquals(2, fields.size)
        assertTrue(fields.all { it.templateId == newId })

        // 改副本的开关不影响原模板
        templates.updateStyle(newId, customStyle.copy(showProject = true).toJson())
        assertEquals(customStyle.toJson(), templates.getById(src.id)!!.styleConfig)
    }

    @Test
    fun copyProjectCopiesAllTemplatesAndConfig() = runBlocking {
        val project = projects.ensureDefaultProject()
        templates.ensureTemplates(project.id)
        val srcTpl = templates.getDefault(project.id)!!
        val customStyle = WatermarkStyle(styleId = 3, showProject = false, logoAnchor = 1, bgAlpha = 200)
        templates.updateStyle(srcTpl.id, customStyle.toJson())

        val newProjectId = projects.copyProject(project.id, "项目副本")
        val all = projects.observeProjects().first()
        assertEquals(2, all.size)
        val newProject = all.first { it.id == newProjectId }
        assertEquals("项目副本", newProject.name)
        assertTrue(newProject.isDefault)

        val newTemplates = templates.observeTemplates(newProjectId).first()
        assertEquals(5, newTemplates.size)
        val copiedDefault = newTemplates.first { it.isDefault }
        assertEquals(customStyle.toJson(), copiedDefault.styleConfig)
        assertEquals(2, templates.observeFields(copiedDefault.id).first().size)
    }
}
