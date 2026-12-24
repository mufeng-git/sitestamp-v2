package com.cscec.sitestamp.feature.capture

import android.content.Context
import android.util.Size
import android.util.Log
import android.view.Surface
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.io.File
import java.util.concurrent.TimeUnit

/** CameraX 会话封装：绑定 / 切换镜头 / 闪光灯 / 拍照。 */
class CameraController(private val context: Context) {

    private var provider: ProcessCameraProvider? = null
    private var imageCapture: ImageCapture? = null
    private var camera: Camera? = null
    private var lensFacing = CameraSelector.LENS_FACING_BACK

    var flashOn: Boolean = false
        private set

    fun bind(previewView: PreviewView, lifecycleOwner: LifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                val p = future.get()
                provider = p
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setResolutionSelector(highResSelector())
                    .setJpegQuality(92)
                    .build()
                // 按当前屏幕方向设置照片旋转，横屏/竖屏拍出来都是正方向
                capture.targetRotation = previewView.display?.rotation ?: Surface.ROTATION_0
                imageCapture = capture
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
                p.unbindAll()
                camera = p.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                applyTorch()
            } catch (e: Exception) {
                Log.e("SiteStamp", "bindCamera failed", e)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun switchLens(previewView: PreviewView?, lifecycleOwner: LifecycleOwner?) {
        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }
        if (previewView != null && lifecycleOwner != null) bind(previewView, lifecycleOwner)
    }

    /** 4:3 优先，尽量拿高像素：目标 4032×3024（约 12MP），设备不支持时取最接近的较低档。 */
    private fun highResSelector(): ResolutionSelector =
        ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(
                ResolutionStrategy(
                    Size(4032, 3024),
                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                )
            )
            .build()

    fun toggleFlash(): Boolean {
        flashOn = !flashOn
        applyTorch()
        return flashOn
    }

    private fun applyTorch() {
        val c = camera ?: return
        if (!c.cameraInfo.hasFlashUnit()) return
        try {
            c.cameraControl.enableTorch(flashOn)
        } catch (e: Exception) {
            Log.e("SiteStamp", "enableTorch failed", e)
        }
    }

    fun takePhoto(file: File, onSaved: () -> Unit, onError: (String) -> Unit) {
        val capture = imageCapture
        if (capture == null) {
            onError("相机尚未就绪")
            return
        }
        capture.flashMode = if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        capture.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) = onSaved()
                override fun onError(exc: ImageCaptureException) {
                    onError("拍摄失败：" + (exc.message ?: "未知错误"))
                }
            }
        )
    }

    /** 点按预览手动对焦 + 测光；x/y 为预览视图内的像素坐标。 */
    fun focus(previewView: PreviewView, x: Float, y: Float) {
        val c = camera ?: return
        try {
            val point = previewView.meteringPointFactory.createPoint(x, y)
            val action = FocusMeteringAction.Builder(
                point,
                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
            ).setAutoCancelDuration(3, TimeUnit.SECONDS).build()
            c.cameraControl.startFocusAndMetering(action)
        } catch (e: Exception) {
            Log.w("SiteStamp", "focus failed: ${e.message}")
        }
    }

    fun unbind() {
        provider?.unbindAll()
        camera = null
        imageCapture = null
    }
}
