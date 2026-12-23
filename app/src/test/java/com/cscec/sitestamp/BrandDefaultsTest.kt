package com.cscec.sitestamp

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import com.cscec.sitestamp.core.model.WatermarkStyle
import com.cscec.sitestamp.core.watermark.WatermarkRenderer
import com.cscec.sitestamp.ui.theme.BrandColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BrandDefaultsTest {

    @Test
    fun themeUsesCscecYellowAndRed() {
        assertEquals(0xFFFFF000.toInt(), BrandColors.Accent.toArgb())
        assertEquals(0xFFE50011.toInt(), BrandColors.Danger.toArgb())
    }

    @Test
    fun defaultStyleUsesBrandBlueAndPresetLogoWhite() {
        val style = WatermarkStyle()
        assertEquals(WatermarkStyle.BRAND_BLUE, style.primaryColor)
        assertTrue("默认样式预设 logo 在品牌蓝标题条上应反白", style.logoWhite)
        assertEquals(0x00A0E9, style.primaryColor)
        assertTrue(WatermarkStyle.PRIMARY_PRESETS.any { it.first == 0xFFF000 })
        assertTrue(WatermarkStyle.PRIMARY_PRESETS.any { it.first == 0xE50011 })
        assertTrue(WatermarkStyle.defaultLogoWhiteFor(WatermarkStyle.STYLE_BLOCK))
        assertTrue(WatermarkStyle.defaultLogoWhiteFor(WatermarkStyle.STYLE_CARD))
        assertTrue(!WatermarkStyle.defaultLogoWhiteFor(WatermarkStyle.STYLE_WHITE))
    }

    @Test
    fun legacyStyleJsonWithPresetLogoBecomesWhiteOnBrandBlue() {
        val legacy = """{"styleId":1,"bgColor":16053751,"bgAlpha":255,"primaryColor":6394075,"textColor":0,"logoPath":"","logoWhite":false}"""
        val style = WatermarkStyle.fromJson(legacy)
        assertEquals(WatermarkStyle.BRAND_BLUE, style.primaryColor)
        assertTrue(style.logoWhite)
    }

    @Test
    fun presetLogoAndFontAreBundled() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val logo = context.assets.open("default_logo.png").use { BitmapFactory.decodeStream(it) }
        assertNotNull("预设 logo 应能解码", logo)
        assertTrue("预设 logo 应已裁掉白边", logo!!.width in 100..2000 && logo.height in 100..2000)
        val fontBytes = context.assets.open("fonts/NotoSansSC-VF.ttf").use { it.readBytes() }
        assertTrue("随包字体应大于 1MB，实际 ${fontBytes.size}", fontBytes.size > 1_000_000)
        WatermarkRenderer.initTypeface(context)
    }
}
