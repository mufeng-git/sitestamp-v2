package com.cscec.sitestamp.core.watermark
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * 水印渲染核心。
 *
 * 样式为现场内业通用的"卡片式"信息块：左下角圆角卡片 + 左侧品牌色竖条，
 * 分三组（项目 / 要素 / 时空）用细线分隔，字段两栏对齐，标签全中文。
 * 尺寸全部按照片高度归一化，保证 1200 万到 4800 万像素输出比例一致。
 *
 * 铁律：必须在原始高分辨率图上绘制，严禁先缩到预览尺寸再放大。
 */
object WatermarkRenderer {

    data class WatermarkData(
        val projectName: String,
        val company: String,
        val fields: List<Pair<String, String>>, // 中文标签 -> 值
        val captureTime: String,
        val gpsText: String,
        val addressText: String,
        val latitude: Double? = null,
        val longitude: Double? = null,
        val showGps: Boolean = true,
        val showAddress: Boolean = true,
        val showProject: Boolean = true,
        val showTime: Boolean = true,
        val brandColor: Int = DEFAULT_BRAND,
        val weatherText: String = "",
        /** 1 三段式 2 深色卡片 3 白卡极简 4 大时间条 5 紧凑角标 */
        val style: Int = STYLE_BLOCK,
        val logo: Bitmap? = null,
        val logoScale: Float = 1f,
        val logoAnchor: Int = 0, // 0 左 / 1 中 / 2 右
        val logoWhite: Boolean = false,
        val watermarkScale: Float = 1f,
        /** 字段区底色（已含用户设定的透明度）。 */
        val bgArgb: Int = Color.argb(186, 8, 11, 15),
        /** 标题条 / 落款 / 强调块颜色。 */
        val primaryColor: Int = Color.rgb(0, 160, 233),
        /** 正文颜色；null = 按底色亮度自动取黑或白。 */
        val textColor: Int? = null,
        /** 是否在水印里显示经纬度。 */
        val showCoords: Boolean = false
    )

    /**
     * 可注入字体。JVM 端（Robolectric 样张渲染）没有中文字体，必须由外部喂一个；
     * App 内保持 null，走系统 sans-serif。
     */
    @Volatile
    var customTypeface: Typeface? = null

    @Volatile
    private var boldAppFont: Typeface? = null

    @Volatile
    private var regularAppFont: Typeface? = null

    /**
     * 加载随包中文标准字：思源黑体（Noto Sans SC）Variable 子集，
     * 粗体 wght=700、正文 wght=400；缺失字形由系统字体回退。
     */
    fun initTypeface(context: Context) {
        try {
            val am = context.assets
            boldAppFont = Typeface.Builder(am, "fonts/NotoSansSC-VF.ttf")
                .setFontVariationSettings("'wght' 700")
                .build()
            regularAppFont = Typeface.Builder(am, "fonts/NotoSansSC-VF.ttf")
                .setFontVariationSettings("'wght' 400")
                .build()
            android.util.Log.d(
                "SiteStamp",
                "typeface loaded: bold=${boldAppFont != null} regular=${regularAppFont != null}"
            )
        } catch (_: Throwable) {
            boldAppFont = null
            regularAppFont = null
            android.util.Log.w("SiteStamp", "typeface load failed, fallback to system sans-serif")
        }
    }

    private fun face(bold: Boolean): Typeface = customTypeface
        ?: (if (bold) boldAppFont else regularAppFont)
        ?: Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)

    private val boldFace: Typeface get() = face(true)
    private val normalFace: Typeface get() = face(false)

    private const val DEFAULT_BRAND = 0xFF00A0E9.toInt()

    /** 水印卡片统一尺寸 / 位置：三款样式共用同一套比例，切换样式时大小与位置不跳变。 */
    private const val CARD_WIDTH_RATIO = 0.66f
    private const val CARD_MARGIN_X_RATIO = 0.034f
    private const val CARD_MARGIN_BOTTOM_RATIO = 0.030f
    private const val CARD_RADIUS_RATIO = 0.030f

    /** 细线（分隔线 / 高光边）。 */
    private fun linePaint(color: Int, width: Float): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            strokeWidth = width
        }

    /** 三段式（蓝标题条 / 字段区 / 蓝落款 + 透明 logo），默认样式。 */
        const val STYLE_BLOCK = 1

        /** 深色圆角卡片（半透明，遮挡最小）。 */
        const val STYLE_CARD = 2

        /** 白卡极简（浅底深字，适合汇报材料）。 */
        const val STYLE_WHITE = 3

        /** 通栏大时间条（远看醒目）。 */
        const val STYLE_TIMEBAR = 4

        /** 紧凑角标（信息最少）。 */
        const val STYLE_COMPACT = 5

    private const val KIND_TITLE = 0
    private const val KIND_SUB = 1
    private const val KIND_DIVIDER = 2
    private const val KIND_FIELD = 3
    private const val KIND_TIME = 4
    private const val KIND_META = 5

    private val SECONDARY = Color.argb(255, 196, 204, 214)

    private data class Row(
        val kind: Int,
        val label: String = "",
        val text: String = "",
        val size: Float = 0f,
        val color: Int = Color.WHITE
    )

    /**
     * 合成水印照片。
     * @param originalFile 原图文件
     * @param outputFile 输出文件（水印图）
     */
    fun render(originalFile: File, outputFile: File, data: WatermarkData) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(originalFile.path, bounds)
        val opts = BitmapFactory.Options().apply {
            // 上限 5120 长边：12MP / 16MP 原图不降采样，48MP 输出降一档到 12MP，兼顾像素与内存
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, 5120)
            // 直接解码成可写位图，省掉一次整图 copy（无旋转时可直接落笔）
            inMutable = true
        }
        val decoded = BitmapFactory.decodeFile(originalFile.path, opts)
            ?: throw IllegalStateException("无法解码原图：${originalFile.path}")
        val bitmap = rotateByExif(decoded, originalFile)
        if (bitmap !== decoded) decoded.recycle()

        drawByStyle(Canvas(bitmap), bitmap.width, bitmap.height, data)

        FileOutputStream(outputFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, fos)
        }
        bitmap.recycle()

        // 写入拍摄时间与 GPS（EXIF 度分秒有理数格式）
        writeExif(outputFile, data)
    }

    /**
     * 透明底水印层：拍摄界面实时叠加用。
     *
     * 与成品走同一个 [drawByStyle]，只要预览区与照片同比例（4:3 的 EXACT_FIT），
     * 位置、字号、行距、配色就完全一致——这是"界面所见 = 拍出来"的唯一可靠做法。
     */
    fun renderOverlay(width: Int, height: Int, data: WatermarkData): Bitmap {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        drawByStyle(Canvas(bmp), w, h, data)
        return bmp
    }

    private fun drawByStyle(canvas: Canvas, w: Int, h: Int, data: WatermarkData) {
        // 颜色配置里主色只存 RGB（无 alpha），直接当 Paint.color 会变全透明，这里统一补成不透明
        val safe = if ((data.primaryColor ushr 24) == 0) {
            data.copy(primaryColor = data.primaryColor or 0xFF000000.toInt())
        } else {
            data
        }
        // 水印整体缩放：以卡片左下角为锚点，大小可调、位置不飘
        val scale = safe.watermarkScale.coerceIn(0.6f, 1.4f)
        if (scale != 1f) {
            val pivotX = w * CARD_MARGIN_X_RATIO
            val pivotY = h * (1f - CARD_MARGIN_BOTTOM_RATIO)
            canvas.save()
            canvas.scale(scale, scale, pivotX, pivotY)
            drawStyle(canvas, w, h, safe)
            canvas.restore()
        } else {
            drawStyle(canvas, w, h, safe)
        }
    }

    private fun drawStyle(canvas: Canvas, w: Int, h: Int, data: WatermarkData) {
        when (data.style) {
            STYLE_CARD -> drawCard(canvas, w, h, data)
            STYLE_WHITE -> drawWhite(canvas, w, h, data)
            STYLE_TIMEBAR -> drawTimeBar(canvas, w, h, data)
            STYLE_COMPACT -> drawCompact(canvas, w, h, data)
            else -> drawBlock(canvas, w, h, data)
        }
    }

    // ------------------------------------------------------------------ 三段式（默认样式）

    private val BLOCK_BLUE = Color.rgb(46, 109, 181)
    private val BLOCK_GRAY = Color.rgb(192, 192, 192)
    private val BLOCK_INK = Color.rgb(32, 32, 32)
    private val BLOCK_LOGO_BLUE = Color.rgb(0, 125, 180)
    private val BLOCK_LOGO_BG = Color.rgb(250, 250, 250)

    /** 底亮用深字、底暗用白字，避免用户把底色调成浅色后字看不见。 */
    private fun inkOn(bgArgb: Int, override: Int?): Int {
        if (override != null) return override
        val r = (bgArgb shr 16) and 0xFF
        val g = (bgArgb shr 8) and 0xFF
        val b = bgArgb and 0xFF
        val lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
        return if (lum > 0.62) Color.rgb(24, 26, 30) else Color.WHITE
    }

    private fun secondaryOn(text: Int): Int = Color.argb(
        170,
        (text shr 16) and 0xFF,
        (text shr 8) and 0xFF,
        text and 0xFF
    )

    /** 两字标签用全角空格撑成四字宽，冒号位置才对得齐。 */
    private fun spreadLabel(label: String): String {
        val t = label.trim().trimEnd('：', ':')
        return if (t.length == 2) t[0] + "\u3000\u3000" + t[1] else t
    }

    /**
     * 中建三段式水印：蓝标题条（透明 logo 直接叠加，无白底托）+ 灰字段区 + 蓝落款条。
     * 结构照现场通用的工程水印模板，直角、不透明，缩略图里也一眼能认出。
     */
    private fun drawBlock(canvas: Canvas, w: Int, h: Int, data: WatermarkData) {
        // 尺寸全部按卡片宽度归一化：换画幅时版式比例不变
        val cardW = w * CARD_WIDTH_RATIO
        val marginX = w * CARD_MARGIN_X_RATIO
        val marginBottom = h * CARD_MARGIN_BOTTOM_RATIO
        val showProject = data.showProject && data.projectName.isNotBlank()
        val headerH = if (showProject) cardW * 0.165f else 0f
        val footH = cardW * 0.082f
        val rowH = cardW * 0.085f
        val padIn = cardW * 0.030f
        val radius = cardW * CARD_RADIUS_RATIO

        val titleS = headerH * 0.46f
        // 标签与值同字号同基线，整块才能"一条线"对齐
        val bodyS = rowH * 0.45f
        val labelS = bodyS
        val footS = footH * 0.50f

        val boldFace = face(true)
        val normalFace = face(false)
        val measure = Paint(Paint.ANTI_ALIAS_FLAG)

        // ---- 行内容
        val rows = ArrayList<Pair<String, String>>()
        data.fields.filter { it.second.isNotBlank() }
            .forEach { rows.add(spreadLabel(it.first) to it.second.trim()) }
        if (data.showTime) {
            val t = cleanTime(data.captureTime)
            if (t.isNotEmpty()) rows.add("拍摄时间" to t)
        }
        if (data.weatherText.isNotBlank()) rows.add("天\u3000气" to data.weatherText.trim())
        if (data.showCoords) {
            val c = cleanGps(data.gpsText)
            if (c.isNotEmpty()) rows.add("位\u3000置" to c)
        }
        val addr = if (data.showAddress) cleanAddress(data.addressText) else ""
        if (addr.isNotEmpty()) rows.add("地\u3000点" to addr)
        if (rows.isEmpty()) return

        // 左侧白底方块：与标题条等高，占据卡片左上角一整块（原色 logo 居中）
        val logoBox = if (showProject && data.logo != null) headerH else 0f
        val contentX = if (logoBox > 0f) marginX + logoBox + padIn else marginX + padIn
        val blockTitleMaxW = marginX + cardW - padIn - contentX

        var labelW = 0f
        measure.textSize = labelS
        measure.typeface = boldFace
        for ((label, _) in rows) labelW = max(labelW, measure.measureText(label))
        labelW += cardW * 0.020f
        val valueMaxW = max(cardW - padIn * 2f - labelW, cardW * 0.30f)

        measure.typeface = normalFace
        val laid = ArrayList<Pair<String, List<String>>>()
        var bodyContentH = 0f
        for ((label, value) in rows) {
            measure.textSize = bodyS
            val lines = wrap(value, valueMaxW, measure)
            laid.add(label to lines)
            bodyContentH += rowH * lines.size
        }

        val bodyH = padIn * 2.5f + bodyContentH
        val cardH = headerH + bodyH + footH
        val cardRight = marginX + cardW
        val cardBottom = h - marginBottom
        val cardTop = cardBottom - cardH
        val cardRect = RectF(marginX, cardTop, cardRight, cardBottom)

        // ---- 投影（先落影，再画卡面）
        canvas.drawRoundRect(
            cardRect, radius, radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.TRANSPARENT
                setShadowLayer(radius * 1.8f, 0f, radius * 0.42f, Color.argb(72, 0, 0, 0))
            }
        )

        // ---- 圆角底板：三段色统一裁进圆角
        canvas.save()
        val clip = Path().apply {
            addRoundRect(cardRect, radius, radius, Path.Direction.CW)
        }
        canvas.clipPath(clip)
        // 三段：标题条与落款条同为主色（上下同色），字段区用底色
        val primary = data.primaryColor or 0xFF000000.toInt()
        val footerColor = primary
        canvas.drawRect(cardRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = data.bgArgb })
        canvas.drawRect(
            RectF(marginX, cardTop, cardRight, cardTop + headerH),
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primary }
        )
        if (logoBox > 0f) {
            canvas.drawRect(
                RectF(marginX, cardTop, marginX + logoBox, cardTop + logoBox),
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            )
        }
        canvas.drawRect(
            RectF(marginX, cardTop + headerH + bodyH, cardRight, cardBottom),
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = footerColor }
        )
        canvas.restore()

        // 标题条 / 落款条的细高光边，卡片更立体
        val edgeW = max(1f, cardW * 0.0018f)
        if (showProject) {
            canvas.drawLine(
                marginX, cardTop + headerH - edgeW / 2f, cardRight, cardTop + headerH - edgeW / 2f,
                linePaint(Color.argb(44, 255, 255, 255), edgeW)
            )
        }
        canvas.drawLine(
            marginX, cardTop + headerH + bodyH, cardRight, cardTop + headerH + bodyH,
            linePaint(Color.argb(56, 255, 255, 255), edgeW)
        )

        val ink = inkOn(data.bgArgb, null)
        val headInk = inkOn(primary, null)
        val footInk = inkOn(footerColor, null)

        if (logoBox > 0f && data.logo != null) {
            val inner = logoBox * 0.78f
            val scale = minOf(inner / data.logo.width, inner / data.logo.height)
            val dw = data.logo.width * scale
            val dh = data.logo.height * scale
            val dl = marginX + (logoBox - dw) / 2f
            val dt = cardTop + (logoBox - dh) / 2f
            canvas.drawBitmap(
                data.logo, null, RectF(dl, dt, dl + dw, dt + dh),
                Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            )
        }

        // ---- 标题（超长自动缩字号，右侧永远留出 padIn，不贴边不裁字）
        val text = Paint(Paint.ANTI_ALIAS_FLAG)
        text.typeface = boldFace
        text.color = headInk
        if (showProject) {
            val projectTitle = data.projectName.trim()
            val titleMaxW = blockTitleMaxW
            var drawTitleS = titleS
            text.textSize = drawTitleS
            while (text.measureText(projectTitle) > titleMaxW && drawTitleS > titleS * 0.55f) {
                drawTitleS *= 0.94f
                text.textSize = drawTitleS
            }
            text.letterSpacing = 0.02f
            canvas.drawText(
                fitText(projectTitle, titleMaxW, text), contentX,
                cardTop + headerH / 2f + drawTitleS * 0.36f, text
            )
            text.letterSpacing = 0f
        }

        // ---- 字段区（标签弱化 + 行间细分隔线）
        var y = cardTop + headerH + padIn
        val rowDivider = linePaint(Color.argb(22, 0, 0, 0), max(1f, cardW * 0.0016f))
        for ((index, item) in laid.withIndex()) {
            val (label, lines) = item
            text.textSize = labelS
            text.typeface = boldFace
            text.color = secondaryOn(ink)
            canvas.drawText(label, marginX + padIn, y + rowH * 0.52f + labelS * 0.36f, text)

            text.textSize = bodyS
            text.typeface = normalFace
            text.color = ink
            var vy = y + rowH * 0.52f + bodyS * 0.36f
            for (line in lines) {
                canvas.drawText(line, marginX + padIn + labelW, vy, text)
                vy += rowH
            }
            y += rowH * lines.size
            if (index < laid.size - 1) {
                canvas.drawLine(marginX + padIn, y, cardRight - padIn, y, rowDivider)
            }
        }

        // ---- 落款
        val builder = data.company.trim()
        val footText =
            if (builder.isEmpty()) "施工单位：中建国际建设有限公司" else "施工单位：$builder"
        text.textSize = footS
        text.typeface = normalFace
        text.color = footInk
        text.letterSpacing = 0.01f
        canvas.drawText(
            footText, marginX + padIn,
            cardTop + headerH + bodyH + footH / 2f + footS * 0.36f, text
        )
        text.letterSpacing = 0f
    }

    /**
     * 画 logo（透明底，无白底托）。null 时不画。
     * 在 [bandLeft, bandRight] 内按 logoAnchor 水平定位，centerY 垂直居中，baseHeight 按 logoScale 缩放。
     * @return 实际绘制的 logo 宽度（未画时为 0）
     */
    private fun drawLogo(
        canvas: Canvas,
        logo: Bitmap?,
        bandLeft: Float,
        bandRight: Float,
        centerY: Float,
        baseHeight: Float,
        data: WatermarkData
    ): Float {
        if (logo == null) return 0f
        // 白色方底 + 原色 logo 居中，尺寸沿用原预设（baseHeight × logoScale）
        val side = baseHeight * data.logoScale.coerceIn(0.5f, 1.5f)
        val left = when (data.logoAnchor.coerceIn(0, 2)) {
            0 -> bandLeft
            1 -> bandLeft + (bandRight - bandLeft - side) / 2f
            else -> bandRight - side
        }
        val top = centerY - side / 2f
        canvas.drawRect(
            RectF(left, top, left + side, top + side),
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        )
        val inner = side * 0.84f
        val scale = minOf(inner / logo.width, inner / logo.height)
        val dw = logo.width * scale
        val dh = logo.height * scale
        val dl = left + (side - dw) / 2f
        val dt = top + (side - dh) / 2f
        canvas.drawBitmap(
            logo, null, RectF(dl, dt, dl + dw, dt + dh),
            Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        )
        return side
    }

    /** 单行截断（超宽加 …），用于极简卡片的单行文本。 */
    private fun fitText(text: String, maxWidth: Float, paint: Paint): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) end--
        return text.substring(0, end) + "…"
    }

    /** 通用 logo 徽标（白卡/深色卡/时间条/角标用）：等比绘制，没素材就画蓝块占位。 */
    private fun drawLogoBadge(canvas: Canvas, left: Float, top: Float, size: Float, logo: Bitmap?) {
        if (logo != null) {
            val scale = minOf(size / logo.width, size / logo.height)
            val dw = logo.width * scale
            val dh = logo.height * scale
            val dl = left + (size - dw) / 2f
            val dt = top + (size - dh) / 2f
            canvas.drawBitmap(
                logo, null, RectF(dl, dt, dl + dw, dt + dh),
                Paint(Paint.FILTER_BITMAP_FLAG)
            )
        } else {
            canvas.drawRect(
                RectF(left, top, left + size, top + size),
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BLOCK_LOGO_BLUE }
            )
        }
    }

    // ------------------------------------------------------------------ 白卡 / 时间条 / 角标

    /** 天气 + 坐标 + 地址合成一行次要信息。 */
    private fun buildMeta(data: WatermarkData): String {
        val parts = ArrayList<String>()
        if (data.weatherText.isNotBlank()) parts.add(data.weatherText.trim())
        if (data.showCoords) {
            val c = cleanGps(data.gpsText)
            if (c.isNotEmpty()) parts.add(c)
        }
        if (data.showAddress) {
            val a = cleanAddress(data.addressText)
            if (a.isNotEmpty()) parts.add(a)
        }
        return parts.joinToString("   ")
    }

    /** C 白卡极简：浅底圆角卡 + 顶部主色细条 + 主色大字时间。 */
    private fun drawWhite(canvas: Canvas, w: Int, h: Int, data: WatermarkData) {
        val cardW = w * CARD_WIDTH_RATIO
        // 按卡片宽度取基准：横屏 / 竖屏切换时水印相对大小一致
        val unit = cardW * 0.0394f
        val pad = cardW * 0.0526f
        val mx = w * CARD_MARGIN_X_RATIO
        val mb = h * CARD_MARGIN_BOTTOM_RATIO
        val radius = cardW * CARD_RADIUS_RATIO
        val titleS = unit * 1.30f
        val labelS = unit * 0.80f
        val valueS = unit * 0.94f
        val timeS = unit * 1.20f
        val accentH = unit * 0.55f
        val showProject = data.showProject && data.projectName.isNotBlank()
        val hasTitleRow = showProject || data.logo != null

        val ink = inkOn(data.bgArgb, null)
        val sub = secondaryOn(ink)
        val boldFace = face(true)
        val normalFace = face(false)
        val measure = Paint(Paint.ANTI_ALIAS_FLAG)

        val rows = ArrayList<Pair<String, String>>()
        data.fields.filter { it.second.isNotBlank() }
            .forEach { rows.add(spreadLabel(it.first) to it.second.trim()) }

        var labelW = 0f
        measure.textSize = labelS
        measure.typeface = normalFace
        for ((label, _) in rows) labelW = max(labelW, measure.measureText(label))
        if (labelW > 0f) labelW += unit * 1.0f
        val valueMaxW = max(cardW - pad * 2f - labelW, cardW * 0.30f)

        val laid = ArrayList<Pair<String, List<String>>>()
        var contentH = 0f
        for ((label, value) in rows) {
            measure.textSize = valueS
            val lines = wrap(value, valueMaxW, measure)
            laid.add(label to lines)
            contentH += valueS * 1.55f * lines.size
        }

        val meta = buildMeta(data)
        var cardH = accentH + pad * 2f + (if (hasTitleRow) titleS * 1.5f else 0f) + timeS * 1.6f + contentH
        if (meta.isNotEmpty()) cardH += labelS * 1.6f

        val top = h - mb - cardH
        val right = mx + cardW
        // 柔和投影
        canvas.drawRoundRect(
            RectF(mx, top, right, top + cardH), radius, radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.TRANSPARENT
                setShadowLayer(radius * 1.6f, 0f, radius * 0.35f, Color.argb(52, 0, 0, 0))
            }
        )
        canvas.save()
        val clip = Path().apply {
            addRoundRect(RectF(mx, top, right, top + cardH), radius, radius, Path.Direction.CW)
        }
        canvas.clipPath(clip)
        canvas.drawRect(RectF(mx, top, right, top + cardH), Paint().apply { color = data.bgArgb })
        canvas.drawRect(RectF(mx, top, right, top + accentH), Paint().apply { color = data.primaryColor })
        canvas.restore()
        // 细描边
        canvas.drawRoundRect(
            RectF(mx, top, right, top + cardH), radius, radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(1f, cardW * 0.0016f)
                color = Color.argb(20, 0, 0, 0)
            }
        )

        val logoH = titleS * 1.15f
        val logoW = drawLogo(
            canvas, data.logo, mx + pad, right - pad,
            top + accentH + pad + titleS * 0.75f, logoH, data
        )
        val titleX = if (data.logo != null && data.logoAnchor == 0) mx + pad + logoW + pad * 0.4f else mx + pad
        val logoLeft = when (data.logoAnchor.coerceIn(0, 2)) {
            0 -> mx + pad
            1 -> mx + pad + (cardW - pad * 2f - logoW) / 2f
            else -> right - pad - logoW
        }
        val titleMax = if (data.logo != null && data.logoAnchor != 0) {
            max(logoLeft - pad * 0.4f - titleX, cardW * 0.20f)
        } else {
            cardW - pad * 2f
        }

        val text = Paint(Paint.ANTI_ALIAS_FLAG)
        var y = top + accentH + pad
        if (showProject) {
            text.textSize = titleS
            text.typeface = boldFace
            text.color = ink
            text.letterSpacing = 0.02f
            canvas.drawText(fitText(data.projectName.trim(), titleMax, text), titleX, y + titleS, text)
            text.letterSpacing = 0f
        }
        if (hasTitleRow) y += titleS * 1.5f

        text.textSize = timeS
        text.typeface = boldFace
        text.color = ink
        text.letterSpacing = -0.01f
        canvas.drawText(cleanTime(data.captureTime), mx + pad, y + timeS, text)
        text.letterSpacing = 0f
        y += timeS * 1.6f

        val rowDivider = linePaint(Color.argb(16, 0, 0, 0), max(1f, cardW * 0.0016f))
        for ((index, item) in laid.withIndex()) {
            val (label, lines) = item
            text.textSize = labelS
            text.typeface = normalFace
            text.color = sub
            canvas.drawText(label, mx + pad, y + valueS * 0.78f, text)
            text.textSize = valueS
            text.typeface = boldFace
            text.color = ink
            var vy = y + valueS * 0.78f
            for (line in lines) {
                canvas.drawText(line, mx + pad + labelW, vy, text)
                vy += valueS * 1.55f
            }
            y += valueS * 1.55f * lines.size
            if (index < laid.size - 1) {
                canvas.drawLine(mx + pad, y, right - pad, y, rowDivider)
            }
        }
        if (meta.isNotEmpty()) {
            text.textSize = labelS
            text.typeface = normalFace
            text.color = sub
            canvas.drawText(meta, mx + pad, y + labelS, text)
        }
    }

    /** D 通栏大时间条：整条通栏，时间超大，右侧显示首个字段值（区域号）。 */
    private fun drawTimeBar(canvas: Canvas, w: Int, h: Int, data: WatermarkData) {
        val barH = h * 0.150f
        val top = h - h * 0.032f - barH
        canvas.drawRect(
            RectF(0f, top, w.toFloat(), top + barH),
            Paint().apply { color = data.bgArgb }
        )
        canvas.drawRect(
            RectF(0f, top, w * 0.012f, top + barH),
            Paint().apply { color = data.primaryColor }
        )

        val ink = inkOn(data.bgArgb, null)
        val sub = secondaryOn(ink)
        val timeS = h * 0.043f
        val subS = h * 0.017f
        var padX = w * 0.045f
        val boldFace = face(true)
        val normalFace = face(false)

        val barBadge = barH * 0.40f
        if (data.logo != null) {
            drawLogoBadge(canvas, padX, top + (barH - barBadge) / 2f, barBadge, data.logo)
            padX += barBadge + w * 0.014f
        }

        val text = Paint(Paint.ANTI_ALIAS_FLAG)
        text.textSize = timeS
        text.typeface = boldFace
        text.color = ink
        canvas.drawText(
            cleanTime(data.captureTime), padX,
            top + barH * 0.42f + timeS * 0.36f, text
        )

        val parts = ArrayList<String>()
        if (data.showProject && data.projectName.isNotBlank()) parts.add(data.projectName.trim())
        if (data.weatherText.isNotBlank()) parts.add(data.weatherText.trim())
        if (data.showAddress) {
            val a = cleanAddress(data.addressText)
            if (a.isNotEmpty()) parts.add(a)
        }
        text.textSize = subS
        text.typeface = normalFace
        text.color = sub
        canvas.drawText(
            parts.joinToString(" · "), padX,
            top + barH * 0.80f + subS * 0.36f, text
        )

        val badge = data.fields.firstOrNull { it.second.isNotBlank() }?.second?.trim()
        if (!badge.isNullOrEmpty()) {
            text.textAlign = Paint.Align.RIGHT
            text.textSize = h * 0.030f
            text.typeface = boldFace
            text.color = ink
            canvas.drawText(
                badge, w - w * 0.03f,
                top + barH * 0.42f + h * 0.030f * 0.36f, text
            )
            text.textAlign = Paint.Align.LEFT
        }
    }

    /** E 紧凑角标：三行小卡，几乎不挡画面。 */
    private fun drawCompact(canvas: Canvas, w: Int, h: Int, data: WatermarkData) {
        val unit = h * 0.0195f
        val pad = h * 0.020f
        val s1 = unit * 1.05f
        val s2 = unit * 0.82f
        val ink = inkOn(data.bgArgb, null)
        val sub = secondaryOn(ink)
        val boldFace = face(true)
        val normalFace = face(false)
        val measure = Paint(Paint.ANTI_ALIAS_FLAG)

        val line1 = buildString {
            append(cleanTime(data.captureTime))
            if (data.weatherText.isNotBlank()) append("   ").append(data.weatherText.trim())
        }
        val fieldPart = data.fields.filter { it.second.isNotBlank() }
            .joinToString(" · ") { it.second.trim() }
        val line2 = listOf(if (data.showProject) data.projectName.trim() else "", fieldPart)
            .filter { it.isNotEmpty() }.joinToString(" · ")
        val line3 = data.company.trim()

        measure.textSize = s1
        val w1 = measure.measureText(line1)
        measure.textSize = s2
        val w2 = max(measure.measureText(line2), measure.measureText(line3))
        val logoB = s1 * 1.35f
        val logoGap = if (data.logo != null) logoB + pad * 0.8f else 0f
        val boxW = minOf(max(w1, w2) + pad * 2f + logoGap, w - w * 0.056f)
        val boxH = pad * 2f + s1 * 1.6f + s2 * 1.5f * 2f
        val mx = w * 0.028f
        val mb = h * 0.030f
        val top = h - mb - boxH
        val radius = w * 0.012f

        canvas.save()
        val clip = Path().apply {
            addRoundRect(RectF(mx, top, mx + boxW, top + boxH), radius, radius, Path.Direction.CW)
        }
        canvas.clipPath(clip)
        canvas.drawRect(RectF(mx, top, mx + boxW, top + boxH), Paint().apply { color = data.bgArgb })
        canvas.drawRect(
            RectF(mx, top + boxH * 0.12f, mx + w * 0.006f, top + boxH * 0.88f),
            Paint().apply { color = data.primaryColor }
        )
        canvas.restore()

        if (data.logo != null) {
            drawLogoBadge(
                canvas,
                mx + boxW - pad - logoB,
                top + (boxH - logoB) / 2f,
                logoB,
                data.logo
            )
        }

        val text = Paint(Paint.ANTI_ALIAS_FLAG)
        var y = top + pad
        text.textSize = s1
        text.typeface = boldFace
        text.color = ink
        canvas.drawText(line1, mx + pad, y + s1, text)
        y += s1 * 1.6f
        text.textSize = s2
        text.typeface = normalFace
        text.color = sub
        if (line2.isNotEmpty()) canvas.drawText(line2, mx + pad, y + s2, text)
        y += s2 * 1.5f
        if (line3.isNotEmpty()) canvas.drawText(line3, mx + pad, y + s2, text)
    }

    // ------------------------------------------------------------------ 卡片绘制

    /** B 极简时间：深色半透明卡 + 大号时间 + 日期天气 + 地点 + 小 logo。 */
    private fun drawCard(canvas: Canvas, w: Int, h: Int, data: WatermarkData) {
        val cardW = w * CARD_WIDTH_RATIO
        val mx = w * CARD_MARGIN_X_RATIO
        val mb = h * CARD_MARGIN_BOTTOM_RATIO
        val pad = cardW * 0.042f
        val radius = cardW * CARD_RADIUS_RATIO
        val x0 = mx
        val x1 = mx + cardW

        val boldFace = face(true)
        val normalFace = face(false)
        val ink = inkOn(data.bgArgb, null)
        val sub = secondaryOn(ink)

        val rawTime = cleanTime(data.captureTime)
        val timePart = if (rawTime.contains(' ')) rawTime.substringAfterLast(' ') else rawTime
        val datePart = if (rawTime.contains(' ')) rawTime.substringBefore(' ') else ""
        val weather = data.weatherText.trim()
        val dateLine = listOf(datePart, weather).filter { it.isNotEmpty() }.joinToString(" · ")

        val locParts = ArrayList<String>()
        if (data.projectName.isNotBlank()) locParts.add(data.projectName.trim())
        data.fields.firstOrNull { it.second.isNotBlank() }?.let { locParts.add(it.second.trim()) }
        val addr = if (data.showAddress) cleanAddress(data.addressText) else ""
        if (addr.isNotEmpty()) locParts.add(addr)
        val locLine = locParts.joinToString(" · ")
        val company = data.company.trim()

        val showProject = data.showProject && data.projectName.isNotBlank()
        val hasTopRow = showProject || data.logo != null
        val timeS = cardW * 0.145f
        val subS = cardW * 0.031f
        val topRowH = if (hasTopRow) cardW * 0.050f else 0f
        val topGap = if (hasTopRow) cardW * 0.020f else 0f
        val gap = cardW * 0.020f
        val divGap = cardW * 0.026f

        var cardH = pad * 2f + topRowH + topGap + timeS + gap * 0.4f + subS
        if (locLine.isNotEmpty()) cardH += divGap * 2f + 2f + subS
        if (company.isNotEmpty()) cardH += subS * 0.9f + cardW * 0.014f

        val y1 = h - mb
        val y0 = y1 - cardH

        canvas.drawRoundRect(
            RectF(x0, y0, x1, y1), radius, radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.TRANSPARENT
                setShadowLayer(radius * 1.5f, 0f, radius * 0.5f, Color.argb(110, 0, 0, 0))
            }
        )

        canvas.save()
        val clip = Path().apply {
            addRoundRect(RectF(x0, y0, x1, y1), radius, radius, Path.Direction.CW)
        }
        canvas.clipPath(clip)
        canvas.drawRect(RectF(x0, y0, x1, y1), Paint().apply { color = data.bgArgb })
        // 顶部微高光渐变，提升玻璃质感
        val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, y0, 0f, y1,
                intArrayOf(Color.argb(18, 255, 255, 255), Color.argb(0, 255, 255, 255)),
                null, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(RectF(x0, y0, x1, y1), glass)
        canvas.restore()
        canvas.drawRoundRect(
            RectF(x0, y0, x1, y1), radius, radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(1.5f, cardW * 0.0022f)
                color = Color.argb(36, 255, 255, 255)
            }
        )

        // 左侧主色竖条（质感）
        val spineW = max(2f, cardW * 0.005f)
        canvas.drawRoundRect(
            RectF(x0 + pad * 0.42f, y0 + pad * 1.1f, x0 + pad * 0.42f + spineW, y1 - pad * 1.1f),
            spineW / 2f, spineW / 2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = data.primaryColor }
        )

        val text = Paint(Paint.ANTI_ALIAS_FLAG)
        val textMaxW = cardW - pad * 2f
        var y = y0 + pad
        val logoH = topRowH * 0.92f
        val logoW = drawLogo(
            canvas, data.logo, x0 + pad, x1 - pad,
            y + topRowH / 2f, logoH, data
        )
        if (showProject) {
            val titleX = if (data.logo != null && data.logoAnchor == 0) x0 + pad + logoW + cardW * 0.018f else x0 + pad
            val logoLeft = when (data.logoAnchor.coerceIn(0, 2)) {
                0 -> x0 + pad
                1 -> x0 + pad + (textMaxW - logoW) / 2f
                else -> x1 - pad - logoW
            }
            val titleMax = if (data.logo != null && data.logoAnchor != 0) {
                max(logoLeft - cardW * 0.012f - titleX, cardW * 0.2f)
            } else {
                max(textMaxW - (titleX - (x0 + pad)), cardW * 0.2f)
            }
            text.textSize = topRowH * 0.58f
            text.typeface = boldFace
            text.letterSpacing = 0.02f
            val title = fitText(data.projectName.trim(), titleMax, text)
            text.color = ink
            canvas.drawText(title, titleX, y + topRowH / 2f + text.textSize * 0.36f, text)
            text.letterSpacing = 0f
        }
        y += topRowH + topGap

        text.textSize = timeS
        text.typeface = boldFace
        text.color = ink
        text.letterSpacing = -0.02f
        canvas.drawText(timePart, x0 + pad, y + timeS * 0.86f, text)
        text.letterSpacing = 0f
        y += timeS + gap * 0.4f

        if (dateLine.isNotEmpty()) {
            text.textSize = subS
            text.typeface = normalFace
            text.color = sub
            canvas.drawText(fitText(dateLine, textMaxW, text), x0 + pad, y + subS * 0.9f, text)
        }
        y += subS

        if (locLine.isNotEmpty()) {
            y += divGap
            canvas.drawLine(
                x0 + pad, y, x1 - pad, y,
                linePaint(Color.argb(30, 255, 255, 255), max(1f, cardW * 0.0016f))
            )
            y += divGap
            text.textSize = subS
            text.typeface = normalFace
            text.color = ink
            canvas.drawText(fitText(locLine, textMaxW, text), x0 + pad, y + subS * 0.9f, text)
            y += subS
        }
        if (company.isNotEmpty()) {
            y += cardW * 0.014f
            text.textSize = subS * 0.86f
            text.typeface = normalFace
            text.color = sub
            canvas.drawText(fitText(company, textMaxW, text), x0 + pad, y + subS * 0.86f * 0.9f, text)
        }
    }

    // ------------------------------------------------------------------ 文本工具

    /** 中文没有词边界，按字符贪心断行；英文与标点处优先断开。 */
    private fun wrap(text: String, maxWidth: Float, paint: Paint): List<String> {
        if (text.isEmpty()) return listOf("")
        if (paint.measureText(text) <= maxWidth) return listOf(text)
        val out = ArrayList<String>()
        var start = 0
        while (start < text.length) {
            var end = start + 1
            var last = start + 1
            while (end <= text.length && paint.measureText(text.substring(start, end)) <= maxWidth) {
                val ch = text[end - 1]
                if (ch == ' ' || ch == '，' || ch == ',' || ch == '·' || ch == '/') last = end
                end++
            }
            if (end > text.length && paint.measureText(text.substring(start)) <= maxWidth) {
                out.add(text.substring(start))
                break
            }
            if (last <= start) last = max(start + 1, end - 1)
            out.add(text.substring(start, last).trim())
            start = last
            if (out.size > 12) break
        }
        if (out.isEmpty()) out.add(text)
        return out
    }

    internal fun cleanTime(raw: String): String =
        raw.replace("拍摄时间：", "").replace("拍摄时间:", "").trim()

    internal fun cleanGps(raw: String): String {
        val text = raw.replace("GPS：", "").replace("GPS:", "").trim()
        return if (text.isEmpty() || text == "定位未获取") "" else "位置 $text"
    }

    internal fun cleanAddress(raw: String): String {
        val text = raw
            .replace("地址：", "")
            .replace("地址:", "")
            .replace("乌兹别克斯坦塔什干", "乌兹别克斯坦 塔什干 ")
            .trim()
        return if (text.isEmpty() || text == "不可用") "" else text
    }

    // ------------------------------------------------------------------ EXIF

    private fun writeExif(file: File, data: WatermarkData) {
        try {
            val exif = ExifInterface(file.absolutePath)
            val dateTime = toExifDateTime(data.captureTime)
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, dateTime)
            exif.setAttribute(ExifInterface.TAG_DATETIME, dateTime)
            val lat = data.latitude
            val lng = data.longitude
            if (lat != null && lng != null) {
                exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, toDmsRational(lat))
                exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, if (lat >= 0) "N" else "S")
                exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, toDmsRational(lng))
                exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, if (lng >= 0) "E" else "W")
            }
            exif.setAttribute(ExifInterface.TAG_MAKE, "SiteStamp")
            exif.saveAttributes()
        } catch (_: Exception) {
            // EXIF 写入失败不影响照片本身已成功保存
        }
    }

    internal fun toExifDateTime(captureTime: String): String {
        val outFormat = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)
        val patterns = listOf("yyyy.MM.dd HH:mm", "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm")
        for (p in patterns) {
            try {
                val parsed = SimpleDateFormat(p, Locale.getDefault()).parse(captureTime)
                if (parsed != null) return outFormat.format(parsed)
            } catch (_: ParseException) {
                // 当前 pattern 不匹配，跳过继续尝试下一个
            }
        }
        return outFormat.format(Date())
    }

    /** 十进制度转 EXIF 度/分/秒，形如 "31/1,14/1,5000/1000"。 */
    internal fun toDmsRational(value: Double): String {
        val totalMillis = (abs(value) * 3_600_000).roundToLong()
        val degrees = totalMillis / 3_600_000
        val minutes = (totalMillis % 3_600_000) / 60_000
        val secondsMillis = totalMillis % 60_000
        return "$degrees/1,$minutes/1,$secondsMillis/1000"
    }

    internal fun calculateInSampleSize(w: Int, h: Int, max: Int): Int {
        var sample = 1
        while (w / sample > max || h / sample > max) sample *= 2
        return sample
    }

    private fun rotateByExif(bitmap: Bitmap, file: File): Bitmap {
        file.inputStream().use { input ->
            val exif = ExifInterface(input)
            val orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.preScale(-1f, 1f) }
                ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(270f); matrix.preScale(-1f, 1f) }
            }
            if (matrix.isIdentity) return bitmap
            return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }
    }

    /** 现场口径：2026.11.10 07:34（点分、到分钟，与工程水印习惯一致）。 */
    fun nowTime(): String =
        SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.getDefault()).format(Date())
}
