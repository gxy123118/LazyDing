package com.gxy.bingtalk.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import com.gxy.bingtalk.actions.AttendanceNavigator
import com.gxy.bingtalk.utils.Constant
import com.gxy.bingtalk.utils.Utils

/**
 * 息屏/锁屏状态下由闹钟或推送拉起：点亮屏幕 -> 请求解除锁屏 -> 启动目标界面。
 * Android 10+ 后台启动 Activity 会被系统拦截，需要已授予悬浮窗权限（SYSTEM_ALERT_WINDOW）。
 */
class WakeLaunchActivity : Activity() {
    private var launched = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                        WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && keyguardManager.isKeyguardLocked) {
            keyguardManager.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {
                        launchTarget()
                    }

                    override fun onDismissError() {
                        Log.w(TAG, "解除锁屏失败，仍尝试启动目标")
                        launchTarget()
                    }

                    override fun onDismissCancelled() {
                        Log.w(TAG, "解除锁屏被取消，仍尝试启动目标")
                        launchTarget()
                    }
                })
        } else {
            launchTarget()
        }
    }

    private fun launchTarget() {
        if (launched) return
        launched = true
        val action = intent?.getStringExtra(EXTRA_ACTION)
        val alarmType = intent?.getStringExtra(EXTRA_ALARM_TYPE)
        try {
            if (action.isNullOrEmpty()) {
                if (!Utils.startPackageLauncherIntent(Constant.DINGDING)) {
                    Log.e(TAG, "未安装钉钉，无法启动")
                } else {
                    val punch = when (alarmType) {
                        "am" -> AttendanceNavigator.PUNCH_AM
                        "pm" -> AttendanceNavigator.PUNCH_PM
                        else -> null
                    }
                    AttendanceNavigator.triggerIfNeeded(punch)
                }
            } else {
                startActivity(Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    putExtra(MainActivity.EXTRA_ACTION, action)
                })
            }
        } catch (e: Exception) {
            Log.e(TAG, "启动目标失败", e)
        }
        finish()
        overridePendingTransition(0, 0)
    }

    companion object {
        private const val TAG = "WakeLaunchActivity"
        const val EXTRA_ACTION = "wake_action"
        const val EXTRA_ALARM_TYPE = "alarm_type"
    }
}
