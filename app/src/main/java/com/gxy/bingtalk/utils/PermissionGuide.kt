package com.gxy.bingtalk.utils

import android.content.Context
import android.content.Intent
import com.gxy.bingtalk.R
import com.gxy.bingtalk.service.BaseAccessibilityService
import com.gxy.bingtalk.service.GestureService

/**
 * 首页配置引导与权限检查页共用的权限项定义，按重要性排序
 */
class GuideItem(
    val title: String,
    val desc: String,
    val intent: Intent,
    val isGranted: (Context) -> Boolean
)

object PermissionGuide {

    fun allItems(context: Context): List<GuideItem> = listOf(
        GuideItem(
            context.getString(R.string.guide_overlay_title),
            context.getString(R.string.guide_overlay_desc),
            PermissionChecker.overlaySettingsIntent(context)
        ) { PermissionChecker.isOverlayGranted(it) },
        GuideItem(
            context.getString(R.string.guide_base_a11y_title),
            context.getString(R.string.guide_base_a11y_desc),
            PermissionChecker.accessibilitySettingsIntent()
        ) { PermissionChecker.isAccessibilityServiceOn(it, BaseAccessibilityService::class.java) },
        GuideItem(
            context.getString(R.string.guide_exact_alarm_title),
            context.getString(R.string.guide_exact_alarm_desc),
            PermissionChecker.exactAlarmSettingsIntent(context)
                ?: PermissionChecker.appDetailsSettingsIntent(context)
        ) { PermissionChecker.canScheduleExactAlarms(it) },
        GuideItem(
            context.getString(R.string.guide_notification_listener_title),
            context.getString(R.string.guide_notification_listener_desc),
            PermissionChecker.notificationListenerSettingsIntent()
        ) { PermissionChecker.isNotificationListenerOn(it) },
        GuideItem(
            context.getString(R.string.guide_gesture_a11y_title),
            context.getString(R.string.guide_gesture_a11y_desc),
            PermissionChecker.accessibilitySettingsIntent()
        ) { PermissionChecker.isAccessibilityServiceOn(it, GestureService::class.java) },
        GuideItem(
            context.getString(R.string.guide_battery_title),
            context.getString(R.string.guide_battery_desc),
            PermissionChecker.batteryOptimizationSettingsIntent(context)
        ) { PermissionChecker.isIgnoringBatteryOptimizations(it) },
        GuideItem(
            context.getString(R.string.guide_notification_title),
            context.getString(R.string.guide_notification_desc),
            PermissionChecker.notificationSettingsIntent(context)
        ) { PermissionChecker.hasNotificationPermission(it) },
        GuideItem(
            context.getString(R.string.guide_bg_start_title),
            context.getString(R.string.guide_bg_start_desc),
            PermissionChecker.appDetailsSettingsIntent(context)
        ) { RomUtils.isBackgroundStartAllowed(it) }
    )

    fun missingItems(context: Context): List<GuideItem> =
        allItems(context).filterNot { it.isGranted(context) }
}
