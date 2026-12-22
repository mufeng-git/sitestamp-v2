package com.cscec.sitestamp

import android.graphics.Bitmap
import android.graphics.Color
import com.cscec.sitestamp.core.watermark.LogoProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LogoProcessorTest {

    @Test
    fun removesWhiteBackgroundAndTrims() {
        val src = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.WHITE)
        for (y in 40 until 60) {
            for (x in 40 until 60) {
                src.setPixel(x, y, Color.rgb(30, 76, 165))
            }
        }
        val out = LogoProcessor.process(src)
        assertTrue(out.width < 100 && out.height < 100)
        assertEquals(0, Color.alpha(out.getPixel(0, 0)))
        val c = out.getPixel(out.width / 2, out.height / 2)
        assertEquals(255, Color.alpha(c))
        assertEquals(
            Color.rgb(30, 76, 165),
            Color.rgb(Color.red(c), Color.green(c), Color.blue(c))
        )
    }

    @Test
    fun keepsTransparentInputAndDoesNotAddWhite() {
        val src = Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.TRANSPARENT)
        for (y in 10 until 30) {
            for (x in 20 until 60) {
                src.setPixel(x, y, Color.rgb(200, 30, 30))
            }
        }
        val out = LogoProcessor.process(src)
        assertEquals(0, Color.alpha(out.getPixel(0, 0)))
        assertEquals(52, out.width)
        assertEquals(32, out.height)
    }

    @Test
    fun whiteVariantMakesOpaquePixelsWhite() {
        val src = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.TRANSPARENT)
        src.setPixel(5, 5, Color.rgb(20, 40, 80))
        val out = LogoProcessor.whiteVariant(src)
        val c = out.getPixel(5, 5)
        assertEquals(255, Color.alpha(c))
        assertEquals(255, Color.red(c))
        assertEquals(255, Color.green(c))
        assertEquals(255, Color.blue(c))
    }
}
