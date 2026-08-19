package com.gxy.bingtalk.receiver

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.util.Log
import com.blankj.utilcode.util.ActivityUtils
import com.gxy.bingtalk.net.RetrofitManager
import com.gxy.bingtalk.net.api.WorkDayApi
import com.gxy.bingtalk.utils.AlarmScheduler
import com.gxy.bingtalk.utils.Constant
import com.gxy.bingtalk.utils.Utils
import com.gxy.bingtalk.utils.launchWithExpHandler
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class DingAlarmReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "DingAlarmReceiver"
        const val ACTION_DING_ALARM = "com.gxy.bingtalk.DING_ALARM"
    }

    @OptIn(DelicateCoroutinesApi::class)
    override fun onReceive(context: Context, intent: Intent) {
        Log.d(TAG, "定时闹钟触发，准备启动钉钉")
        val pendingResult = goAsync()

        // 1. 亮屏
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        @Suppress("DEPRECATION")
        val wakeLock = pm.newWakeLock(
            PowerManager.FULL_WAKE_LOCK or 0x10000000, // ACQUIRE_CAUSES_WAKELOCK
            "autoDing:alarmWake"
        )
        wakeLock.acquire(15000)

        // 2. 解锁
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (km.isKeyguardLocked) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                km.requestDismissKeyguard(ActivityUtils.getTopActivity(), object : KeyguardManager.KeyguardDismissCallback() {})
            } else {
                @Suppress("DEPRECATION")
                km.newKeyguardLock("autoDing").disableKeyguard()
            }
        }

        // 3. 启动钉钉
        Utils.openDingDing(Constant.DINGDING)

        // 4. 查询下一个工作日并设定下次闹钟
        val alarmType = intent.getStringExtra("alarm_type") ?: "am"
        val currentTime = intent.getLongExtra("target_time", System.currentTimeMillis())
        launchWithExpHandler {
            withContext(Dispatchers.IO) {
                try {
                    val api = RetrofitManager.workdayClient.create(WorkDayApi::class.java)
                    val resp = api.getNextWorkday()
                    resp.workday?.date?.let { dateStr ->
                        val curCal = Calendar.getInstance().apply { timeInMillis = currentTime }
                        val nextCal = Calendar.getInstance().apply {
                            time = SimpleDateFormat("yyyy-MM-dd", Locale.CHINESE).parse(dateStr)!!
                            set(Calendar.HOUR_OF_DAY, curCal.get(Calendar.HOUR_OF_DAY))
                            set(Calendar.MINUTE, curCal.get(Calendar.MINUTE))
                            set(Calendar.SECOND, curCal.get(Calendar.SECOND))
                        }
                        AlarmScheduler.schedule(context, alarmType, nextCal.timeInMillis)
                        Log.d(TAG, "已设定下次闹钟: $dateStr")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "查询下一工作日失败", e)
                }
            }
            pendingResult.finish()
        }
    }
}
