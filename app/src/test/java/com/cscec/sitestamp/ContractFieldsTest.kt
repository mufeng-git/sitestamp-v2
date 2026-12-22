package com.cscec.sitestamp

import com.cscec.sitestamp.core.model.ContractFields
import com.cscec.sitestamp.core.model.TemplateField
import com.cscec.sitestamp.core.model.WatermarkStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ContractFieldsTest {

    @Test
    fun registryHasSevenContractFields() {
        assertEquals(7, ContractFields.ALL.size)
        assertEquals(
            listOf(
                ContractFields.LOGO,
                ContractFields.COMPANY,
                ContractFields.PROJECT,
                ContractFields.MATTER,
                ContractFields.CONTENT,
                ContractFields.LOCATION,
                ContractFields.WEATHER_TIME
            ),
            ContractFields.ALL.map { it.key }
        )
    }

    @Test
    fun inputFieldsAreMatterAndContent() {
        assertEquals(
            listOf(ContractFields.MATTER, ContractFields.CONTENT),
            ContractFields.INPUT_FIELDS.map { it.key }
        )
        assertNotNull(ContractFields.def(ContractFields.MATTER))
        assertEquals("质量验收", ContractFields.def(ContractFields.MATTER)?.default)
    }

    @Test
    fun optionsForFieldCombinesSelectOptionsAndQuickChips() {
        val matter = TemplateField(templateId = 1, fieldKey = ContractFields.MATTER, label = "检查类型", contractKey = ContractFields.MATTER)
        val content = TemplateField(templateId = 1, fieldKey = ContractFields.CONTENT, label = "施工内容", contractKey = ContractFields.CONTENT)
        assertTrue(ContractFields.optionsFor(matter).contains("安全巡检"))
        assertTrue(ContractFields.optionsFor(content).contains("混凝土浇筑"))
        assertTrue(ContractFields.optionsFor(TemplateField(templateId = 1, fieldKey = "x", label = "x")).isEmpty())
    }

    @Test
    fun watermarkStyleJsonKeepsProjectToggleAndLogoConfig() {
        val style = WatermarkStyle(
            styleId = 2,
            showProject = false,
            logoScale = 1.3f,
            logoAnchor = 2,
            logoWhite = true,
            bgAlpha = 120,
            showWeather = false
        )
        val back = WatermarkStyle.fromJson(style.toJson())
        assertEquals(false, back.showProject)
        assertEquals(1.3f, back.logoScale)
        assertEquals(2, back.logoAnchor)
        assertEquals(true, back.logoWhite)
        assertEquals(120, back.bgAlpha)
        assertEquals(false, back.showWeather)
    }
}
