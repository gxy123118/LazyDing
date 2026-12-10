package com.gxy.bingtalk.ui.fragment

import androidx.databinding.ObservableBoolean
import com.gxy.bingtalk.base.BaseViewModel

class PermissionVM : BaseViewModel() {
    val baseAccessibilityEnable = ObservableBoolean()
    val gestureAccessibilityEnable = ObservableBoolean()
    val overlayEnable = ObservableBoolean()
    val notificationListenerEnable = ObservableBoolean()
    val batteryOptimizationEnable = ObservableBoolean()
    val exactAlarmEnable = ObservableBoolean()
    val notificationEnable = ObservableBoolean()
    val bgStartEnable = ObservableBoolean()
}
