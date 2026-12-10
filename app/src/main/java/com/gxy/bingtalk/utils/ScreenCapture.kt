package com.gxy.bingtalk.utils

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.util.Log
import android.view.Display
import com.gxy.bingtalk.service.BaseAccessibilityService
import java.io.File
import java.io.FileOutputStream

/**
 * 通过无障碍服务截取当前屏幕（Android 11+），无需用户额外授权
 */
object ScreenCapture {
    private const val TAG = "ScreenCapture"
    private const val MAX_KEEP = 20

    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    /**
     * @param onResult 截图文件，失败时为 null
     */
    fun capture(context: Context, fileName: String, onResult: (File?) -> Unit) {
        val service = BaseAccessibilityService.instance
        if (!isSupported() || service == null) {
            Log.w(TAG, "无法截图：系统低于 Android 11 或未开启无障碍基础服务")
            onResult(null)
            return
        }
        val appContext = context.applicationContext
        try {
            service.takeScreenshot(
                Display.DEFAULT_DISPLAY,
                appContext.mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                        val file = save(screenshot, appContext, fileName)
                        onResult(file)
                    }

                    override fun onFailure(errorCode: Int) {
                        Log.e(TAG, "截图失败，errorCode=$errorCode")
                        onResult(null)
                    }
                })
        } catch (e: Exception) {
            Log.e(TAG, "发起截图失败", e)
            onResult(null)
        }
    }

    private fun save(
        screenshot: AccessibilityService.ScreenshotResult,
        context: Context,
        fileName: String
    ): File? {
        val bitmap = Bitmap.wrapHardwareBuffer(screenshot.hardwareBuffer, screenshot.colorSpace)
        try {
            if (bitmap == null) {
                Log.e(TAG, "截图内容为空")
                return null
            }
            val dir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir,
                "DingShots"
            )
            if (!dir.exists()) {
                dir.mkdirs()
            }
            val file = File(dir, fileName)
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
            }
            keepLatestShots(dir)
            Log.d(TAG, "截图已保存: ${file.absolutePath}")
            return file
        } catch (e: Exception) {
            Log.e(TAG, "保存截图失败", e)
            return null
        } finally {
            screenshot.hardwareBuffer.close()
        }
    }

    private fun keepLatestShots(dir: File) {
        val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        files.drop(MAX_KEEP).forEach { it.delete() }
    }
}
