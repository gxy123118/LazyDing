package com.gxy.bingtalk.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log
import com.gxy.bingtalk.ui.WakeLaunchActivity
import com.gxy.bingtalk.utils.AlarmScheduler
import com.gxy.bingtalk.utils.launchWithExpHandler
import kotlinx.coroutines.DelicateCoroutinesApi

class DingAlarmReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "DingAlarmReceiver"
        const val ACTION_DING_ALARM = "com.gxy.bingtalk.DING_ALARM"
        const val EXTRA_ALARM_TYPE = "alarm_type"
        const val EXTRA_TARGET_TIME = "target_time"
    }

    @OptIn(DelicateCoroutinesApi::class)
    override fun onReceive(context: Context, intent: Intent) {
        Log.d(TAG, "定时闹钟触发，准备启动钉钉")
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val alarmType = intent.getStringExtra(EXTRA_ALARM_TYPE) ?: "am"
        val targetTime = intent.getLongExtra(EXTRA_TARGET_TIME, System.currentTimeMillis())

        // 尽力点亮屏幕，真正的解锁和拉起钉钉交给 WakeLaunchActivity
        // （后台启动 Activity 需要悬浮窗权限，否则会被系统拦截）
        wakeScreen(context)
        try {
            context.startActivity(Intent(context, WakeLaunchActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                putExtra(WakeLaunchActivity.EXTRA_ALARM_TYPE, alarmType)
            })
        } catch (e: Exception) {
            Log.e(TAG, "拉起解锁界面失败，请检查悬浮窗权限", e)
        }

        launchWithExpHandler {
            try {
                if (AlarmScheduler.scheduleNextWorkday(appContext, alarmType, targetTime)) {
                    Log.d(TAG, "已续期下次闹钟")
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun wakeScreen(context: Context) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!pm.isInteractive) {
            val wakeLock = pm.newWakeLock(
                PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.SCREEN_BRIGHT_WAKE_LOCK,
                "autoDing:alarmWake"
            )
            wakeLock.acquire(15000)
        }
    }
}
