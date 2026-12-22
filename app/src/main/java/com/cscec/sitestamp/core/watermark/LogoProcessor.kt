package com.cscec.sitestamp.core.watermark
import android.graphics.Bitmap

/**
 * Logo 导入处理（T-005）：
 * 1) 去掉与图片边缘连通的近白背景（保留 logo 内部白色）
 * 2) 裁掉透明边（保留 6px 边距）
 * 3) 可选反白（保留 alpha，非透明像素刷白）
 */
object LogoProcessor {

    fun process(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= 0 || h <= 0) return source
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val bg = BooleanArray(w * h)
        val queue = ArrayDeque<Int>()

        fun nearWhite(p: Int): Boolean {
            val a = (p ushr 24) and 0xFF
            if (a == 0) return true
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val mx = maxOf(r, g, b)
            val mn = minOf(r, g, b)
            return mn >= 228 && (mx - mn) <= 26
        }

        fun push(idx: Int) {
            if (!bg[idx] && nearWhite(pixels[idx])) {
                bg[idx] = true
                queue.add(idx)
            }
        }

        for (x in 0 until w) {
            push(x)
            push((h - 1) * w + x)
        }
        for (y in 0 until h) {
            push(y * w)
            push(y * w + w - 1)
        }
        while (queue.isNotEmpty()) {
            val idx = queue.removeFirst()
            val x = idx % w
            val y = idx / w
            if (x > 0) push(idx - 1)
            if (x < w - 1) push(idx + 1)
            if (y > 0) push(idx - w)
            if (y < h - 1) push(idx + w)
        }

        // 边缘去白晕：紧邻透明区的偏亮像素做 2 轮收缩
        repeat(2) {
            val fringe = BooleanArray(w * h)
            for (i in 0 until w * h) {
                if (bg[i]) continue
                val p = pixels[i]
                val a = (p ushr 24) and 0xFF
                if (a == 0) continue
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val mx = maxOf(r, g, b)
                val mn = minOf(r, g, b)
                if (mn < 205 || (mx - mn) > 30) continue
                val x = i % w
                val y = i / w
                val adj = (x > 0 && bg[i - 1]) || (x < w - 1 && bg[i + 1]) ||
                    (y > 0 && bg[i - w]) || (y < h - 1 && bg[i + w])
                if (adj) fringe[i] = true
            }
            for (i in 0 until w * h) if (fringe[i]) bg[i] = true
        }
        for (i in 0 until w * h) {
            if (bg[i]) pixels[i] = pixels[i] and 0x00FFFFFF
        }

        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (((pixels[y * w + x] ushr 24) and 0xFF) > 8) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX) return source

        val pad = 6
        val left = maxOf(0, minX - pad)
        val top = maxOf(0, minY - pad)
        val right = minOf(w - 1, maxX + pad)
        val bottom = minOf(h - 1, maxY + pad)
        val outW = right - left + 1
        val outH = bottom - top + 1
        val out = IntArray(outW * outH)
        for (y in 0 until outH) {
            System.arraycopy(pixels, (top + y) * w + left, out, y * outW, outW)
        }
        val result = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        result.setPixels(out, 0, outW, 0, 0, outW, outH)
        return result
    }

    /** 反白版本：保留 alpha，非透明像素刷白。 */
    fun whiteVariant(source: Bitmap): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true) ?: return source
        val w = out.width
        val h = out.height
        val pixels = IntArray(w * h)
        out.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            val a = (pixels[i] ushr 24) and 0xFF
            if (a > 0) pixels[i] = (a shl 24) or 0x00FFFFFF
        }
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }
}
