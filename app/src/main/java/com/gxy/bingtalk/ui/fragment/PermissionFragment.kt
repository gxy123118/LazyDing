package com.gxy.bingtalk.ui.fragment

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.gxy.bingtalk.R
import com.gxy.bingtalk.base.BaseVmFragment
import com.gxy.bingtalk.databinding.PermissionFragmentBinding
import com.gxy.bingtalk.service.BaseAccessibilityService
import com.gxy.bingtalk.service.GestureService
import com.gxy.bingtalk.utils.PermissionChecker
import com.gxy.bingtalk.utils.RomUtils
import com.gxy.bingtalk.utils.clickNoRepeat
import com.gxy.bingtalk.utils.toast

class PermissionFragment : BaseVmFragment<PermissionFragmentBinding>() {
    private lateinit var viewModel: PermissionVM
    override fun getLayoutId() = R.layout.permission_fragment

    override fun init(savedInstanceState: Bundle?) {
        initView()
    }

    override fun initViewModel() {
        viewModel = getFragmentViewModel(PermissionVM::class.java)
    }

    override fun initView() {
        binding.vm = viewModel
    }

    override fun onClick() {
        binding.ivBack.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .hide(this)
                .commit()
        }
        binding.rlBaseAccessibility.clickNoRepeat {
            open(PermissionChecker.accessibilitySettingsIntent())
        }
        binding.rlGestureAccessibility.clickNoRepeat {
            open(PermissionChecker.accessibilitySettingsIntent())
        }
        binding.rlOverlay.clickNoRepeat {
            open(PermissionChecker.overlaySettingsIntent(requireContext()))
        }
        binding.rlNotificationListener.clickNoRepeat {
            open(PermissionChecker.notificationListenerSettingsIntent())
        }
        binding.rlBattery.clickNoRepeat {
            open(PermissionChecker.batteryOptimizationSettingsIntent(requireContext()))
        }
        binding.rlExactAlarm.clickNoRepeat {
            PermissionChecker.exactAlarmSettingsIntent(requireContext())?.let { open(it) }
        }
        binding.rlNotification.clickNoRepeat {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                requestPermissions(
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS), NOTIFICATION_REQUEST_CODE
                )
            }
        }
        binding.rlBgStart.clickNoRepeat {
            open(PermissionChecker.appDetailsSettingsIntent(requireContext()))
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden) {
            refresh()
        }
    }

    private fun refresh() {
        val ctx = context ?: return
        viewModel.baseAccessibilityEnable.set(
            PermissionChecker.isAccessibilityServiceOn(ctx, BaseAccessibilityService::class.java)
        )
        viewModel.gestureAccessibilityEnable.set(
            PermissionChecker.isAccessibilityServiceOn(ctx, GestureService::class.java)
        )
        viewModel.overlayEnable.set(PermissionChecker.isOverlayGranted(ctx))
        viewModel.notificationListenerEnable.set(PermissionChecker.isNotificationListenerOn(ctx))
        viewModel.batteryOptimizationEnable.set(PermissionChecker.isIgnoringBatteryOptimizations(ctx))
        viewModel.exactAlarmEnable.set(PermissionChecker.canScheduleExactAlarms(ctx))
        viewModel.notificationEnable.set(PermissionChecker.hasNotificationPermission(ctx))
        viewModel.bgStartEnable.set(RomUtils.isBackgroundStartAllowed(ctx))
    }

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: Exception) {
            toast("无法打开对应的系统设置页")
        }
    }

    companion object {
        private const val NOTIFICATION_REQUEST_CODE = 1002
    }
}
