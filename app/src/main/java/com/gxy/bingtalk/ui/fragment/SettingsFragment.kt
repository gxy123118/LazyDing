package com.gxy.bingtalk.ui.fragment

import android.content.*
import android.content.pm.PackageManager
import android.provider.Settings
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.core.app.NotificationManagerCompat
import cn.jpush.android.api.JPushInterface
import com.blankj.utilcode.util.CacheDiskUtils
import com.blankj.utilcode.util.IntentUtils
import com.blankj.utilcode.util.ToastUtils
import com.gxy.bingtalk.AndroidxBaseFragment
import com.gxy.bingtalk.BaseApplication.Companion.daoSession
import com.gxy.bingtalk.BuildConfig
import com.gxy.bingtalk.R
import com.gxy.bingtalk.actions.AttendanceNavigator
import com.gxy.bingtalk.actions.DingSignAction
import com.gxy.bingtalk.databinding.FragmentSettingsBinding
import com.gxy.bingtalk.service.NotificationMonitorService
import com.gxy.bingtalk.ui.HistoryRecordActivity
import com.gxy.bingtalk.ui.fragment.PushFragment.Companion.newInstance
import com.gxy.bingtalk.utils.Constant
import com.gxy.bingtalk.utils.Utils
import com.gxy.bingtalk.utils.launchWithExpHandler
import com.gxy.bingtalk.utils.toast
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Job

class SettingsFragment : AndroidxBaseFragment<FragmentSettingsBinding?>(), View.OnClickListener {
    private var actionJob: Job? = null

    override fun initData() {
        refreshData()
    }

    private fun refreshData() {
        val binding = viewBinding ?: return
        val emailAddress = Utils.readEmailAddress()
        if (emailAddress != "") {
            binding.emailTextView.text = emailAddress
        }
        binding.recordSize.text = daoSession!!.historyRecordBeanDao.loadAll().size.toString()
        binding.appVersion.text = BuildConfig.VERSION_NAME
        val savedRegId = CacheDiskUtils.getInstance().getString("regId")
        if (savedRegId != null) binding.pushTextView.text = savedRegId
        binding.noticeCheckBox.isChecked = isNotificationEnable
        binding.punchModeValue.text =
            if (AttendanceNavigator.isAttendanceMode()) "考勤页自动打卡" else "极速打卡"
    }

    private val settingsLauncher =
        registerForActivityResult(StartActivityForResult()) {
            if (isNotificationEnable) {
                startNotificationMonitorService()
            }
        }

    //检测通知监听服务是否被授权
    private val isNotificationEnable: Boolean
        get() {
            val packageNames =
                NotificationManagerCompat.getEnabledListenerPackages(requireContext())
            return packageNames.contains(context?.packageName)
        }

    override fun initEvent() {
        if (isNotificationEnable) {
            startNotificationMonitorService()
        }
        val regId = JPushInterface.getRegistrationID(context)
        viewBinding!!.tvRegValue.text = when {
            !regId.isNullOrEmpty() -> regId
            // 没填极光凭证时说明"用不到"，避免空卡片让人以为配置出错
            BuildConfig.JPUSH_APPKEY.isEmpty() -> "未配置推送（仅定时打卡不需要）"
            else -> regId
        }
        viewBinding!!.btnCopy.setOnClickListener(this)
        viewBinding!!.btnTestLaunchDing.setOnClickListener(this)
        viewBinding!!.emailLayout.setOnClickListener(this)
        viewBinding!!.historyLayout.setOnClickListener(this)
        viewBinding!!.introduceLayout.setOnClickListener(this)
        viewBinding!!.pushLayout.setOnClickListener(this)
        viewBinding!!.testLayout.setOnClickListener(this)
        viewBinding!!.rlVersion.setOnClickListener(this)
        viewBinding!!.permissionLayout.setOnClickListener(this)
        viewBinding!!.noticeLayout.setOnClickListener(this)
        viewBinding!!.attendanceNavLayout.setOnClickListener(this)
    }

    override fun onResume() {
        super.onResume()
        refreshData()
    }

    //切换通知监听器服务
    private fun startNotificationMonitorService() {
        //创建常住通知栏
        Utils.createNotification()
        val pm = requireContext().packageManager
        pm.setComponentEnabledSetting(
            ComponentName(requireContext(), NotificationMonitorService::class.java),
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP
        )
        pm.setComponentEnabledSetting(
            ComponentName(requireContext(), NotificationMonitorService::class.java),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP
        )
        viewBinding?.noticeCheckBox?.isChecked = isNotificationEnable
    }

    @OptIn(DelicateCoroutinesApi::class)
    override fun onClick(v: View) {
        when (v.id) {
            R.id.emailLayout -> {
                parentFragmentManager
                    .beginTransaction()
                    .replace(R.id.fragmentContainer, MailConfFragment())
                    .commit()
            }
            R.id.historyLayout -> {
                startActivity(Intent(context, HistoryRecordActivity::class.java))
            }
            R.id.introduceLayout -> {
                Utils.showAlertDialog(
                    activity,
                    "功能介绍",
                    context?.getString(R.string.about),
                    "看完了",
                    true
                )
            }
            R.id.noticeLayout -> {
                try {
                    settingsLauncher.launch(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            R.id.attendanceNavLayout -> {
                val toAttendance = !AttendanceNavigator.isAttendanceMode()
                AttendanceNavigator.setMode(
                    if (toAttendance) AttendanceNavigator.MODE_ATTENDANCE
                    else AttendanceNavigator.MODE_QUICK
                )
                viewBinding?.punchModeValue?.text =
                    if (toAttendance) "考勤页自动打卡" else "极速打卡"
                toast(if (toAttendance) "打开钉钉后进入考勤页并点击打卡" else "只打开钉钉，交给极速打卡")
            }
            R.id.btnCopy -> {
                val clipboardManager = context
                    ?.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboardManager.setPrimaryClip(
                    ClipData.newPlainText(
                        null,
                        JPushInterface.getRegistrationID(context)
                    )
                )
                ToastUtils.showShort("已复制")
            }
            R.id.btnTestLaunchDing -> {
                activity?.startActivity(IntentUtils.getLaunchAppIntent(Constant.DINGDING))
            }
            R.id.pushLayout -> {
                parentFragmentManager
                    .beginTransaction()
                    .replace(R.id.fragmentContainer, newInstance())
                    .commit()
            }
            R.id.rlVersion -> {
                // undone
            }
            R.id.testLayout -> {
                val action = DingSignAction()
                if (actionJob?.isCompleted.let { it != null && !it }) {
                    toast("有正在运行的任务")
                    return
                }
                actionJob = launchWithExpHandler {
                    activity?.let { action.run(it) }
                }
                actionJob?.invokeOnCompletion {
                    Utils.showAlertDialog(activity, "执行日志", action.message.toString(),
                        "确定", true)
                }
            }
            R.id.permissionLayout -> {
                parentFragmentManager
                    .beginTransaction()
                    .replace(R.id.fragmentContainer, PermissionFragment())
                    .commit()
            }
        }
    }

    override fun setupTopBarLayout() {
    }
}
