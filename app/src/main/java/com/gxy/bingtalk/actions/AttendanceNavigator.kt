package com.gxy.bingtalk.actions

import android.util.Log
import cn.vove7.andro_accessibility_api.requireBaseAccessibility
import cn.vove7.auto.core.viewfinder.SF
import cn.vove7.auto.core.viewfinder.containsText
import com.blankj.utilcode.util.CacheDiskUtils
import com.gxy.bingtalk.utils.launchWithExpHandler
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.delay

/**
 * 钉钉打卡方式：
 * - 考勤页打卡（默认）：打开钉钉 → 工作台 → 考勤与管理 → 点击打卡按钮
 * - 极速打卡：只打开钉钉，交给钉钉自己的极速打卡
 */
object AttendanceNavigator {
    private const val TAG = "AttendanceNav"
    private const val KEY_MODE = "dingPunchMode"

    const val MODE_ATTENDANCE = "attendance"
    const val MODE_QUICK = "quick"

    const val PUNCH_AM = "上班打卡"
    const val PUNCH_PM = "下班打卡"

    fun mode(): String =
        CacheDiskUtils.getInstance().getString(KEY_MODE, MODE_ATTENDANCE) ?: MODE_ATTENDANCE

    fun isAttendanceMode(): Boolean = mode() == MODE_ATTENDANCE

    fun setMode(mode: String) {
        CacheDiskUtils.getInstance().put(KEY_MODE, mode)
    }

    /**
     * @param punchType 优先点击的按钮文案，如「上班打卡」；未知时传 null
     */
    @OptIn(DelicateCoroutinesApi::class)
    fun triggerIfNeeded(punchType: String? = null) {
        if (!isAttendanceMode()) return
        launchWithExpHandler { navigateAndPunch(punchType) }
    }

    suspend fun navigateAndPunch(punchType: String?): Boolean {
        requireBaseAccessibility(true)
        delay(6000)

        val workbench = SF.containsText("工作台").findFirst(false)
        if (workbench == null || !workbench.tryClick()) {
            Log.w(TAG, "未找到或无法点击「工作台」")
            return false
        }
        delay(2500)

        // 钉钉不同版本入口文案不一样，逐个尝试
        val entered = listOf("考勤与管理", "考勤打卡", "考勤").any { name ->
            val entry = SF.containsText(name).findFirst(false) ?: return@any false
            entry.tryClick()
        }
        if (!entered) {
            Log.w(TAG, "未找到考勤入口")
            return false
        }
        // 考勤页多为 H5，留足加载时间
        delay(3500)

        val candidates = buildList {
            if (!punchType.isNullOrEmpty()) add(punchType)
            addAll(listOf(PUNCH_AM, PUNCH_PM, "打卡"))
        }.distinct()
        for (name in candidates) {
            val button = SF.containsText(name).findFirst(false) ?: continue
            if (button.tryClick()) {
                Log.d(TAG, "已点击「$name」")
                return true
            }
        }
        Log.w(TAG, "未找到打卡按钮")
        return false
    }
}
