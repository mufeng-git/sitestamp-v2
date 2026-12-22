package com.cscec.sitestamp.feature.capture

import android.content.Context
import android.util.Log
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.io.File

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
                    .setTargetAspectRatio(androidx.camera.core.AspectRatio.RATIO_4_3)
                    .build()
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

    fun unbind() {
        provider?.unbindAll()
        camera = null
        imageCapture = null
    }
}
