package com.cscec.sitestamp

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import com.cscec.sitestamp.core.model.WatermarkStyle
import com.cscec.sitestamp.core.watermark.WatermarkRenderer
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * 在 JVM 上真实渲染 3 款水印样张（Robolectric native graphics + 系统中文），
 * 输出到 `app/build/reports/watermark/`，改样式时先看图再交付。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "zh-rCN-w1080dp-h1440dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WatermarkRenderTest {

    private fun loadFont(): Typeface? {
        val candidates = listOf(
            "C:/Windows/Fonts/msyh.ttc",
            "C:/Windows/Fonts/simhei.ttf",
            "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
            "/usr/share/fonts/truetype/noto/NotoSansCJK-Regular.ttc",
            "/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc"
        )
        for (path in candidates) {
            val f = File(path)
            if (f.exists()) return Typeface.createFromFile(f)
        }
        return null
    }

    private fun samplePhoto(w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(196, 194, 190))
        val shade = Paint().apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(Color.rgb(214, 212, 208), Color.rgb(178, 176, 172)),
                null, Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), shade)
        val streak = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(20, 96, 98, 102)
            strokeWidth = 3f
        }
        var x = 0f
        while (x < w) {
            val len = (h * (0.35f + (x % 7) / 14f))
            c.drawLine(x, 0f, x, len, streak)
            x += 23f
        }
        return bmp
    }

    private fun data(style: Int) = WatermarkRenderer.WatermarkData(
        projectName = "乌兹别克斯坦国家博物馆项目",
        company = "中建国际建设有限公司",
        fields = listOf("检查类型" to "质量验收", "施工内容" to "梁板钢筋绑扎"),
        captureTime = "2026-12-21 22:10",
        gpsText = "GPS：41.305769, 69.242995 (±4m)",
        addressText = "地址：乌兹别克斯坦, Tashkent, Bobur ko'chasi 174",
        latitude = 41.305769,
        longitude = 69.242995,
        weatherText = "晴 6℃",
        style = style,
        logo = null,
        bgArgb = Color.argb(255, 244, 245, 247),
        primaryColor = Color.rgb(47, 123, 246),
        textColor = null,
        showCoords = false,
        showGps = false,
        showTime = true,
        showAddress = true
    )

    @Test
    fun renderAllStyles() {
        WatermarkRenderer.customTypeface = loadFont()
        val w = 1200
        val h = 1600
        val outDir = File("build/reports/watermark").apply { mkdirs() }
        val base = samplePhoto(w, h)

        val names = mapOf(
            1 to "block_三段式",
            2 to "card_极简时间",
            3 to "white_白卡"
        )
        var produced = 0
        for (style in 1..3) {
            val overlay = WatermarkRenderer.renderOverlay(w, h, data(style))
            val composed = base.copy(Bitmap.Config.ARGB_8888, true)
            Canvas(composed).drawBitmap(overlay, 0f, 0f, null)
            val file = File(outDir, "style_${style}_${names[style]}.png")
            FileOutputStream(file).use { composed.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val probe = composed.getPixel(w / 2, h / 2)
            require(probe != Color.BLACK) { "style $style 渲染为纯黑，图形模式未生效" }
            overlay.recycle()
            composed.recycle()
            produced++
            println("rendered -> ${file.absolutePath} (${file.length()} bytes, center=${Integer.toHexString(probe)})")
        }
        base.recycle()
        assertTrue("应渲染出 3 张样张，实际 $produced", produced == 3)
    }

    private fun darken(color: Int, factor: Float): Int {
        val r = (((color shr 16) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val g = (((color shr 8) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val b = ((color and 0xFF) * factor).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    @Test
    fun blockStyleTopAndBottomSameBrandBlue() {
        val w = 1200
        val h = 1600
        val data = data(WatermarkStyle.STYLE_BLOCK).copy(
            bgArgb = Color.argb(255, 244, 245, 247),
            primaryColor = 0x00A0E9,
            fields = listOf("检查类型" to "质量验收", "施工内容" to "梁板钢筋绑扎"),
            weatherText = "晴 6℃",
            addressText = "地址：乌兹别克斯坦, Tashkent"
        )
        val overlay = WatermarkRenderer.renderOverlay(w, h, data)
        val primary = 0xFF00A0E9.toInt()
        val bg = 0xFFF4F5F7.toInt()
        val oldFooter = darken(primary, 0.72f)
        var cP = 0
        var cB = 0
        var cOldFooter = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                when (overlay.getPixel(x, y)) {
                    primary -> cP++
                    bg -> cB++
                    oldFooter -> cOldFooter++
                }
            }
        }
        overlay.recycle()
        assertTrue("标题条+落款条主色像素应 > 100000，实际 $cP", cP > 100_000)
        assertTrue("字段区底色像素应 > 50000，实际 $cB", cB > 50_000)
        assertTrue("上下条应同为主色，不应再出现压暗落款色，实际 $cOldFooter", cOldFooter == 0)
        assertTrue("主色与底色应不同", primary != bg)
    }

    @Test
    fun whiteStyleAccentBarIsOpaquePrimary() {
        val w = 1200
        val h = 1600
        val data = data(WatermarkStyle.STYLE_WHITE).copy(
            bgArgb = Color.argb(250, 255, 255, 255),
            primaryColor = 0x00A0E9
        )
        val overlay = WatermarkRenderer.renderOverlay(w, h, data)
        val primary = 0xFF00A0E9.toInt()
        var count = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (overlay.getPixel(x, y) == primary) count++
            }
        }
        overlay.recycle()
        assertTrue("白卡强调条/时间应为不透明主色，实际像素 $count", count > 1_000)
    }

    @Test
    fun cardStyleHasWhiteTextOnDarkCard() {
        val w = 1200
        val h = 1600
        val data = data(WatermarkStyle.STYLE_CARD).copy(
            bgArgb = Color.argb(186, 8, 11, 15),
            primaryColor = 0x00A0E9
        )
        val overlay = WatermarkRenderer.renderOverlay(w, h, data)
        var cDark = 0
        var cWhite = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                val p = overlay.getPixel(x, y)
                val a = (p ushr 24) and 0xFF
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                if (a > 150 && r < 40 && g < 40 && b < 40) cDark++
                if (p == Color.WHITE) cWhite++
            }
        }
        overlay.recycle()
        assertTrue("极简时间卡底应为深色，实际 $cDark", cDark > 50_000)
        assertTrue("极简时间卡应有白色文字，实际 $cWhite", cWhite > 1_000)
    }

    @Test
    fun whiteCardHasDarkTextOnWhiteCard() {
        val w = 1200
        val h = 1600
        val data = data(WatermarkStyle.STYLE_WHITE).copy(
            bgArgb = Color.argb(250, 255, 255, 255),
            primaryColor = 0x00A0E9
        )
        val overlay = WatermarkRenderer.renderOverlay(w, h, data)
        val ink = Color.rgb(24, 26, 30)
        var cBg = 0
        var cInk = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                val p = overlay.getPixel(x, y)
                val a = (p ushr 24) and 0xFF
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                if (a >= 240 && r >= 250 && g >= 250 && b >= 250) cBg++
                if (p == ink) cInk++
            }
        }
        overlay.recycle()
        assertTrue("白卡底应为白色，实际 $cBg", cBg > 50_000)
        assertTrue("白卡正文应为深色，实际 $cInk", cInk > 1_000)
    }

    @Test
    fun legacyStylesStillRenderWithOpaqueAccent() {
        val w = 1200
        val h = 1600
        val primary = 0xFF00A0E9.toInt()
        for (style in listOf(WatermarkStyle.STYLE_TIMEBAR, WatermarkStyle.STYLE_COMPACT)) {
            val data = data(style).copy(
                bgArgb = Color.argb(205, 10, 14, 20),
                primaryColor = 0x00A0E9
            )
            val overlay = WatermarkRenderer.renderOverlay(w, h, data)
            var cP = 0
            var cInk = 0
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val p = overlay.getPixel(x, y)
                    if (p == primary) cP++
                    if (p == Color.WHITE) cInk++
                }
            }
            overlay.recycle()
            assertTrue("样式 $style 应有不透明主色强调条，实际 $cP", cP > 100)
            assertTrue("样式 $style 应有浅色文字，实际 $cInk", cInk > 500)
        }
    }

    private fun opaqueHeight(bmp: Bitmap): Int {
        var top = -1
        var bottom = -1
        for (y in 0 until bmp.height) {
            var has = false
            for (x in 0 until bmp.width) {
                if (((bmp.getPixel(x, y) ushr 24) and 0xFF) > 8) {
                    has = true
                    break
                }
            }
            if (has) {
                if (top < 0) top = y
                bottom = y
            }
        }
        return if (top < 0) 0 else bottom - top + 1
    }

    @Test
    fun showProjectOffRemovesProjectTitleAndShrinksCard() {
        val w = 1200
        val h = 1600
        val primary = 0xFF00A0E9.toInt()
        for (style in 1..3) {
            val on = data(style).copy(
                showProject = true,
                bgArgb = Color.argb(255, 244, 245, 247),
                primaryColor = 0x00A0E9
            )
            val off = on.copy(showProject = false)
            val o1 = WatermarkRenderer.renderOverlay(w, h, on)
            val o2 = WatermarkRenderer.renderOverlay(w, h, off)
            val h1 = opaqueHeight(o1)
            val h2 = opaqueHeight(o2)
            var primaryOn = 0
            var primaryOff = 0
            if (style == WatermarkStyle.STYLE_BLOCK) {
                for (y in 0 until h) {
                    for (x in 0 until w) {
                        if (o1.getPixel(x, y) == primary) primaryOn++
                        if (o2.getPixel(x, y) == primary) primaryOff++
                    }
                }
            }
            o1.recycle()
            o2.recycle()
            assertTrue("样式 $style 关闭项目后水印高度应变小：on=$h1 off=$h2", h2 < h1)
            if (style == WatermarkStyle.STYLE_BLOCK) {
                assertTrue("三段式主色像素应 > 50000，实际 $primaryOn", primaryOn > 50_000)
                assertTrue(
                    "关闭项目后标题条应消失，仅剩同色落款条：off=$primaryOff on=$primaryOn",
                    primaryOff in 1 until primaryOn
                )
            }
        }
    }

    @Test
    fun allStylesShareSameWatermarkSizeAndPosition() {
        val w = 1200
        val h = 1600
        val boxes = ArrayList<Triple<Int, Int, Int>>()
        for (style in 1..3) {
            val data = data(style).copy(
                bgArgb = Color.argb(255, 244, 245, 247),
                primaryColor = 0x00A0E9
            )
            val overlay = WatermarkRenderer.renderOverlay(w, h, data)
            var left = Int.MAX_VALUE
            var right = -1
            var bottom = -1
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val p = overlay.getPixel(x, y)
                    if (((p ushr 24) and 0xFF) > 128) {
                        if (x < left) left = x
                        if (x > right) right = x
                        if (y > bottom) bottom = y
                    }
                }
            }
            overlay.recycle()
            boxes.add(Triple(left, right, bottom))
        }
        val (l1, r1, b1) = boxes[0]
        for (i in 1 until boxes.size) {
            val (l, r, b) = boxes[i]
            assertTrue("样式 ${i + 1} 左边距应与三段式一致：$l vs $l1", kotlin.math.abs(l - l1) <= 2)
            assertTrue("样式 ${i + 1} 右边界应与三段式一致：$r vs $r1", kotlin.math.abs(r - r1) <= 2)
            assertTrue("样式 ${i + 1} 底边应与三段式一致：$b vs $b1", kotlin.math.abs(b - b1) <= 2)
        }
    }

    @Test
    fun watermarkScaleShrinksWatermarkAnchoredBottomLeft() {
        val w = 1200
        val h = 1600
        val base = data(WatermarkStyle.STYLE_BLOCK).copy(
            bgArgb = Color.argb(255, 244, 245, 247),
            primaryColor = 0x00A0E9
        )
        fun box(scale: Float): Triple<Int, Int, Int> {
            val o = WatermarkRenderer.renderOverlay(w, h, base.copy(watermarkScale = scale))
            var left = Int.MAX_VALUE
            var right = -1
            var bottom = -1
            for (y in 0 until h) {
                for (x in 0 until w) {
                    if (((o.getPixel(x, y) ushr 24) and 0xFF) > 128) {
                        if (x < left) left = x
                        if (x > right) right = x
                        if (y > bottom) bottom = y
                    }
                }
            }
            o.recycle()
            return Triple(left, right, bottom)
        }
        val full = box(1f)
        val small = box(0.7f)
        assertTrue("缩小后卡片应更窄：${small.second} vs ${full.second}", small.second < full.second)
        assertTrue("底边应基本不动：${small.third} vs ${full.third}", kotlin.math.abs(small.third - full.third) <= 4)
        assertTrue("左边应基本不动：${small.first} vs ${full.first}", kotlin.math.abs(small.first - full.first) <= 4)
    }

    @Test
    fun logoRenderedOnWhiteSquareWithOriginalColor() {
        val w = 1200
        val h = 1600
        val logoColor = Color.rgb(0, 174, 239)
        val logo = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
        logo.eraseColor(logoColor)
        val data = data(WatermarkStyle.STYLE_BLOCK).copy(
            bgArgb = Color.argb(255, 244, 245, 247),
            primaryColor = 0x00A0E9,
            logo = logo,
            logoWhite = false
        )
        val overlay = WatermarkRenderer.renderOverlay(w, h, data)
        var white = 0
        var logoPx = 0
        // 扫描区域放宽到整个标题条带：不同平台字体宽度不同，卡片顶部位置会有差异
        for (y in 800 until 1200) {
            for (x in 40 until 220) {
                val p = overlay.getPixel(x, y)
                if (p == Color.WHITE) white++
                if (p == (0xFF000000.toInt() or logoColor)) logoPx++
            }
        }
        overlay.recycle()
        assertTrue("logo 应有白色方底，实际白像素 $white", white > 800)
        assertTrue("方底内应为原色 logo，实际 $logoPx", logoPx > 1_500)
    }

    @Test
    fun textColorFollowsBackground() {
        val w = 1200
        val h = 1600
        val light = data(WatermarkStyle.STYLE_BLOCK).copy(
            bgArgb = Color.argb(255, 244, 245, 247),
            primaryColor = 0x00A0E9
        )
        val dark = light.copy(bgArgb = Color.argb(255, 8, 11, 15))
        val o1 = WatermarkRenderer.renderOverlay(w, h, light)
        val o2 = WatermarkRenderer.renderOverlay(w, h, dark)
        val ink = 0xFF181A1E.toInt()
        var inkOnLight = 0
        var whiteOnDark = 0
        for (y in 1300 until 1600) {
            for (x in 40 until 900) {
                if (o1.getPixel(x, y) == ink) inkOnLight++
                if (o2.getPixel(x, y) == Color.WHITE) whiteOnDark++
            }
        }
        o1.recycle()
        o2.recycle()
        assertTrue("浅色背景应用深色字，实际 $inkOnLight", inkOnLight > 500)
        assertTrue("深色背景应用浅色字，实际 $whiteOnDark", whiteOnDark > 500)
    }

    @Test
    fun landscapePhotoWatermarkStaysBottomLeftAndSameSizeAcrossStyles() {
        val w = 1600
        val h = 1200
        val boxes = ArrayList<Triple<Int, Int, Int>>()
        for (style in 1..3) {
            val data = data(style).copy(
                bgArgb = Color.argb(255, 244, 245, 247),
                primaryColor = 0x00A0E9
            )
            val overlay = WatermarkRenderer.renderOverlay(w, h, data)
            var left = Int.MAX_VALUE
            var right = -1
            var bottom = -1
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val p = overlay.getPixel(x, y)
                    if (((p ushr 24) and 0xFF) > 128) {
                        if (x < left) left = x
                        if (x > right) right = x
                        if (y > bottom) bottom = y
                    }
                }
            }
            overlay.recycle()
            boxes.add(Triple(left, right, bottom))
            assertTrue("横屏左边距应为 0.034w：$left", kotlin.math.abs(left - w * 0.034f) <= 3)
            assertTrue("横屏右边应为 0.694w：$right", kotlin.math.abs(right - w * 0.694f) <= 4)
            assertTrue("横屏底边应为 0.97h：$bottom", kotlin.math.abs(bottom - h * 0.97f) <= 3)
        }
        val (l1, r1, b1) = boxes[0]
        for (i in 1 until boxes.size) {
            val (l, r, b) = boxes[i]
            assertTrue("横屏样式 ${i + 1} 左边应一致：$l vs $l1", kotlin.math.abs(l - l1) <= 2)
            assertTrue("横屏样式 ${i + 1} 右边应一致：$r vs $r1", kotlin.math.abs(r - r1) <= 2)
            assertTrue("横屏样式 ${i + 1} 底边应一致：$b vs $b1", kotlin.math.abs(b - b1) <= 2)
        }
    }
}
