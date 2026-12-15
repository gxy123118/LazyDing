package com.gxy.bingtalk.utils

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.gxy.bingtalk.net.RetrofitManager
import com.gxy.bingtalk.net.api.WorkDayApi
import com.gxy.bingtalk.receiver.DingAlarmReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object AlarmScheduler {
    private const val TAG = "AlarmScheduler"
    private const val PREF_NAME = "ding_alarm"
    private const val KEY_AM_TIME = "am_target_time"
    private const val KEY_PM_TIME = "pm_target_time"

    private fun getAlarmPendingIntent(
        context: Context, type: String, targetTimeMillis: Long
    ): PendingIntent {
        val intent = Intent(context, DingAlarmReceiver::class.java).apply {
            action = DingAlarmReceiver.ACTION_DING_ALARM
            putExtra(DingAlarmReceiver.EXTRA_ALARM_TYPE, type)
            putExtra(DingAlarmReceiver.EXTRA_TARGET_TIME, targetTimeMillis)
        }
        return PendingIntent.getBroadcast(
            context, type.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * @return 是否设置成功，Android 12+ 未授予“闹钟和提醒”权限时返回 false
     */
    fun schedule(context: Context, type: String, targetTimeMillis: Long): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            Log.e(TAG, "未授予精确闹钟权限，无法设置闹钟")
            return false
        }
        alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, targetTimeMillis,
            getAlarmPendingIntent(context, type, targetTimeMillis)
        )
        saveTime(context, type, targetTimeMillis)
        return true
    }

    fun cancel(context: Context, type: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(getAlarmPendingIntent(context, type, 0))

        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(if (type == "am") KEY_AM_TIME else KEY_PM_TIME).apply()
    }

    fun getSavedTime(context: Context, type: String): Long {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return if (type == "am") prefs.getLong(KEY_AM_TIME, 0) else prefs.getLong(KEY_PM_TIME, 0)
    }

    private fun saveTime(context: Context, type: String, targetTimeMillis: Long) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().putLong(if (type == "am") KEY_AM_TIME else KEY_PM_TIME, targetTimeMillis).apply()
    }

    /**
     * 按 baseTimeMillis 的时分秒，续期到下一个工作日；查询失败时退化为次日同一时间
     */
    suspend fun scheduleNextWorkday(context: Context, type: String, baseTimeMillis: Long): Boolean =
        withContext(Dispatchers.IO) {
            val base = Calendar.getInstance(TimeOrDateUtil.BEIJING).apply { timeInMillis = baseTimeMillis }
            val nextWorkday = try {
                val api = RetrofitManager.workdayClient.create(WorkDayApi::class.java)
                val dateStr = api.getNextWorkday().workday?.date
                if (dateStr.isNullOrEmpty()) null else Calendar.getInstance(TimeOrDateUtil.BEIJING).apply {
                    time = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).apply {
                        timeZone = TimeOrDateUtil.BEIJING
                    }.parse(dateStr)!!
                    set(Calendar.HOUR_OF_DAY, base.get(Calendar.HOUR_OF_DAY))
                    set(Calendar.MINUTE, base.get(Calendar.MINUTE))
                    set(Calendar.SECOND, base.get(Calendar.SECOND))
                }
            } catch (e: Exception) {
                Log.e(TAG, "查询下一工作日失败，退化为次日同一时间", e)
                null
            }
            val target = nextWorkday ?: Calendar.getInstance(TimeOrDateUtil.BEIJING).apply {
                timeInMillis = baseTimeMillis
                add(Calendar.DAY_OF_YEAR, 1)
            }
            while (target.timeInMillis <= System.currentTimeMillis()) {
                target.add(Calendar.DAY_OF_YEAR, 1)
            }
            schedule(context, type, target.timeInMillis)
        }

    /**
     * 开机后恢复已保存的闹钟，错过触发时间的按原时分秒续期到下一工作日
     */
    suspend fun restore(context: Context) = withContext(Dispatchers.IO) {
        for (type in listOf("am", "pm")) {
            val saved = getSavedTime(context, type)
            if (saved <= 0) continue
            if (saved > System.currentTimeMillis()) {
                schedule(context, type, saved)
            } else {
                scheduleNextWorkday(context, type, saved)
            }
        }
    }
}
