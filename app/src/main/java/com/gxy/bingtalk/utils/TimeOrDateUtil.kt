package com.gxy.bingtalk.utils

import com.blankj.utilcode.util.ToastUtils
import java.text.SimpleDateFormat
import java.util.*

object TimeOrDateUtil {
    /** 统一按北京时间显示与计算，与设备时区无关 */
    val BEIJING: TimeZone = TimeZone.getTimeZone("Asia/Shanghai")

    private fun format(pattern: String, millis: Long): String =
        SimpleDateFormat(pattern, Locale.CHINA).apply { timeZone = BEIJING }.format(Date(millis))

    /**
     * 时间戳转日期
     */
    fun rTimestampToDate(millSeconds: Long): String = format("yyyy-MM-dd", millSeconds)

    /**
     * 时间戳转时间（北京时间）
     */
    fun timestampToTime(millSeconds: Long): String = format("HH:mm:ss", millSeconds)

    /**
     * 时间戳转详细日期时间（北京时间）
     */
    fun timestampToDate(millSeconds: Long): String = format("yyyy-MM-dd HH:mm:ss", millSeconds)

    /**
     * 把时长格式化成 HH:mm:ss，与时区无关
     */
    fun formatDuration(millis: Long): String {
        val total = millis.coerceAtLeast(0) / 1000
        return String.format(
            Locale.CHINA, "%02d:%02d:%02d", total / 3600, (total % 3600) / 60, total % 60
        )
    }

    /**
     * 计算时间差
     *
     * @param fixedTime 结束时间
     */
    fun deltaTime(fixedTime: Long): Long {
        val currentTime = System.currentTimeMillis() / 1000
        if (fixedTime > currentTime) {
            return fixedTime - currentTime
        } else {
            ToastUtils.showLong("时间设置异常")
        }
        return 0L
    }
}
