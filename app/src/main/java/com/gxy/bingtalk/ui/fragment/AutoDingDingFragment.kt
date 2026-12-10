package com.gxy.bingtalk.ui.fragment

import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.TextView
import com.afollestad.materialdialogs.MaterialDialog
import com.blankj.utilcode.util.ToastUtils
import com.drake.channel.receiveEvent
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointForward
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import com.gxy.bingtalk.AndroidxBaseFragment
import com.gxy.bingtalk.R
import com.gxy.bingtalk.databinding.FragmentDayBinding
import com.gxy.bingtalk.ui.WelcomeActivity
import com.gxy.bingtalk.utils.AlarmScheduler
import com.gxy.bingtalk.utils.Constant
import com.gxy.bingtalk.utils.PermissionChecker
import com.gxy.bingtalk.utils.PermissionGuide
import com.gxy.bingtalk.utils.TimeOrDateUtil
import java.util.Calendar
import java.util.TimeZone
import java.util.Timer
import java.util.TimerTask

class AutoDingDingFragment : AndroidxBaseFragment<FragmentDayBinding?>(), View.OnClickListener {
    private var amTargetTime: Long = 0
    private var pmTargetTime: Long = 0
    private var timer: Timer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val countdownRunnable = object : Runnable {
        override fun run() {
            updateCountdownDisplay()
            handler.postDelayed(this, 1000)
        }
    }
    override fun setupTopBarLayout() {}
    override fun initData() {
        timer = Timer()
        timer!!.schedule(object : TimerTask() {
            override fun run() {
                val systemTime = TimeOrDateUtil.timestampToTime(System.currentTimeMillis())
                viewBinding!!.currentTime.post {
                    viewBinding?.currentTime?.text = systemTime
                }
            }
        }, 0, 1000)
        viewBinding!!.startLayoutView.setOnClickListener(this)
        viewBinding!!.endLayoutView.setOnClickListener(this)
        viewBinding!!.endAmDuty.setOnClickListener(this)
        viewBinding!!.endPmDuty.setOnClickListener(this)
        // 恢复已设定的闹钟状态
        restoreAlarmState()
        refreshGuide()
        refreshStatus()
        receiveEvent<String> {
            //打卡结果邮件已由通知监听服务发送（含截图），这里只负责刷新界面
            val intent = Intent(context, WelcomeActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            context?.startActivity(intent)
        }
    }

    /**
     * 未完成的配置项以卡片形式展示在首页，点击直接跳转对应系统设置
     */
    private fun refreshGuide() {
        val binding = viewBinding ?: return
        val missing = PermissionGuide.missingItems(requireContext())
        binding.guideCard.visibility = if (missing.isEmpty()) View.GONE else View.VISIBLE
        binding.guideCardTitle.text = getString(R.string.guide_card_title, missing.size)
        binding.guideContainer.removeAllViews()
        missing.forEach { item ->
            val row = layoutInflater.inflate(R.layout.item_guide, binding.guideContainer, false)
            row.findViewById<TextView>(R.id.guideTitle).text = item.title
            row.findViewById<TextView>(R.id.guideDesc).text = item.desc
            row.setOnClickListener {
                try {
                    startActivity(item.intent)
                } catch (e: Exception) {
                    ToastUtils.showShort("无法打开对应的系统设置页")
                }
            }
            binding.guideContainer.addView(row)
        }
    }

    /**
     * 悬浮窗权限是息屏自动拉起钉钉的前提，未开启时先引导授权
     */
    private fun checkOverlayBeforeSchedule(onPass: () -> Unit) {
        if (PermissionChecker.isOverlayGranted(requireContext())) {
            onPass()
            return
        }
        MaterialDialog(requireActivity()).show {
            title(text = "悬浮窗权限未开启")
            message(text = "未开启时，闹钟到点后系统会拦截钉钉的自动拉起，打卡不会生效")
            positiveButton(text = "去开启") {
                startActivity(PermissionChecker.overlaySettingsIntent(requireContext()))
            }
            negativeButton(text = "仍然设置") {
                onPass()
            }
        }
    }

    override fun initEvent() {}

    override fun onClick(v: View) {
        val id = v.id
        if (id == R.id.startLayoutView) {
            //设置上班时间
            pickDateTime { onDuty(it) }
        } else if (id == R.id.endLayoutView) {
            //设置下班时间
            pickDateTime { offDuty(it) }
        } else if (id == R.id.endAmDuty) {
            if (amTargetTime > 0) {
                AlarmScheduler.cancel(requireContext(), "am")
                amTargetTime = 0
                viewBinding!!.startTimeView.text = "--"
                viewBinding!!.amTime.text = "未设定"
                refreshStatus()
            }
        } else if (id == R.id.endPmDuty) {
            if (pmTargetTime > 0) {
                AlarmScheduler.cancel(requireContext(), "pm")
                pmTargetTime = 0
                viewBinding!!.endTimeView.text = "--"
                viewBinding!!.pmTime.text = "未设定"
                refreshStatus()
            }
        }
    }

    /**
     * 先选日期再选时间，范围是今天到五天后
     */
    private fun pickDateTime(onPicked: (Long) -> Unit) {
        val todayUtc = MaterialDatePicker.todayInUtcMilliseconds()
        val constraints = CalendarConstraints.Builder()
            .setStart(todayUtc)
            .setEnd(todayUtc + Constant.ONE_WEEK)
            .setValidator(DateValidatorPointForward.now())
            .build()
        val datePicker = MaterialDatePicker.Builder.datePicker()
            .setCalendarConstraints(constraints)
            .setSelection(todayUtc)
            .build()
        datePicker.addOnPositiveButtonClickListener { utcDate ->
            // MaterialDatePicker 返回的是 UTC 零点，需要换算成本地日期再拼时间
            val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcDate }
            val local = Calendar.getInstance().apply {
                set(
                    utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH),
                    get(Calendar.HOUR_OF_DAY), get(Calendar.MINUTE), 0
                )
                set(Calendar.MILLISECOND, 0)
            }
            // 默认给下一个整点，避免打开就是已经过去的时间
            val defaultTime = Calendar.getInstance().apply {
                add(Calendar.HOUR_OF_DAY, 1)
                set(Calendar.MINUTE, 0)
            }
            val timePicker = MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_24H)
                .setHour(defaultTime.get(Calendar.HOUR_OF_DAY))
                .setMinute(defaultTime.get(Calendar.MINUTE))
                .build()
            timePicker.addOnPositiveButtonClickListener {
                local.set(Calendar.HOUR_OF_DAY, timePicker.hour)
                local.set(Calendar.MINUTE, timePicker.minute)
                onPicked(local.timeInMillis)
            }
            timePicker.show(childFragmentManager, "time_picker")
        }
        datePicker.show(childFragmentManager, "date_picker")
    }

    private fun onDuty(millSeconds: Long) {
        val deltaTime = TimeOrDateUtil.deltaTime(millSeconds / 1000)
        if (deltaTime == 0L) return
        if (amTargetTime > 0) {
            ToastUtils.showShort("已有任务在进行中")
            return
        }
        checkOverlayBeforeSchedule { scheduleAlarm("am", millSeconds) }
    }

    private fun offDuty(millSeconds: Long) {
        val deltaTime = TimeOrDateUtil.deltaTime(millSeconds / 1000)
        if (deltaTime == 0L) return
        if (pmTargetTime > 0) {
            ToastUtils.showShort("已有任务在进行中")
            return
        }
        checkOverlayBeforeSchedule { scheduleAlarm("pm", millSeconds) }
    }

    private fun scheduleAlarm(type: String, millSeconds: Long) {
        if (!AlarmScheduler.schedule(requireContext(), type, millSeconds)) {
            toastExactAlarmPermission()
            return
        }
        if (type == "am") {
            amTargetTime = millSeconds
            viewBinding!!.amTime.text = TimeOrDateUtil.timestampToTime(millSeconds)
        } else {
            pmTargetTime = millSeconds
            viewBinding!!.pmTime.text = TimeOrDateUtil.timestampToTime(millSeconds)
        }
        startCountdownDisplay()
        refreshStatus()
    }

    private fun toastExactAlarmPermission() {
        ToastUtils.showLong("未授予「闹钟和提醒」权限，无法设置定时打卡")
        PermissionChecker.exactAlarmSettingsIntent(requireContext())?.let {
            try {
                startActivity(it)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /**
     * 顶部状态：是否已就绪、下一次打卡是什么时候
     */
    private fun refreshStatus() {
        val binding = viewBinding ?: return
        val now = System.currentTimeMillis()
        val armed = amTargetTime > now || pmTargetTime > now
        binding.statusLamp.setBackgroundResource(
            if (armed) R.drawable.bg_dot_success else R.drawable.bg_dot_signal
        )
        binding.statusText.text = if (armed) "已就绪" else "未设定闹钟"
        val next = listOf(amTargetTime, pmTargetTime).filter { it > now }.minOrNull()
        binding.nextSummary.text = if (next == null) {
            "暂无打卡计划，点击下方卡片设定时间"
        } else {
            val label = if (next == amTargetTime) "上班" else "下班"
            "下次打卡 · $label · ${TimeOrDateUtil.timestampToDate(next)}"
        }
        binding.amHint.text = if (amTargetTime > now) {
            "${TimeOrDateUtil.rTimestampToDate(amTargetTime)} · 到点自动亮屏并打开钉钉"
        } else {
            "点击设定上班打卡时间"
        }
        binding.pmHint.text = if (pmTargetTime > now) {
            "${TimeOrDateUtil.rTimestampToDate(pmTargetTime)} · 到点自动亮屏并打开钉钉"
        } else {
            "点击设定下班打卡时间"
        }
        binding.endAmDuty.visibility = if (amTargetTime > now) View.VISIBLE else View.INVISIBLE
        binding.endPmDuty.visibility = if (pmTargetTime > now) View.VISIBLE else View.INVISIBLE
    }

    private fun startCountdownDisplay() {
        handler.removeCallbacks(countdownRunnable)
        handler.post(countdownRunnable)
    }

    private fun updateCountdownDisplay() {
        val now = System.currentTimeMillis()
        if (amTargetTime > 0) {
            val remaining = (amTargetTime - now) / 1000
            if (remaining > 0) {
                viewBinding?.startTimeView?.text = TimeOrDateUtil.timestampToTime(remaining * 1000)
            } else {
                viewBinding?.startTimeView?.text = "--"
                amTargetTime = 0
            }
        }
        if (pmTargetTime > 0) {
            val remaining = (pmTargetTime - now) / 1000
            if (remaining > 0) {
                viewBinding?.endTimeView?.text = TimeOrDateUtil.timestampToTime(remaining * 1000)
            } else {
                viewBinding?.endTimeView?.text = "--"
                pmTargetTime = 0
            }
        }
        refreshStatus()
    }

    private fun restoreAlarmState() {
        val ctx = requireContext()
        val savedAm = AlarmScheduler.getSavedTime(ctx, "am")
        val savedPm = AlarmScheduler.getSavedTime(ctx, "pm")
        if (savedAm > System.currentTimeMillis()) {
            amTargetTime = savedAm
            viewBinding!!.amTime.text = TimeOrDateUtil.timestampToTime(savedAm)
            // 进程被杀或权限被收回后闹钟可能已失效，这里补设一次
            AlarmScheduler.schedule(ctx, "am", savedAm)
            startCountdownDisplay()
        }
        if (savedPm > System.currentTimeMillis()) {
            pmTargetTime = savedPm
            viewBinding!!.pmTime.text = TimeOrDateUtil.timestampToTime(savedPm)
            AlarmScheduler.schedule(ctx, "pm", savedPm)
            startCountdownDisplay()
        }
    }

    override fun onStart() {
        super.onStart()
        restoreAlarmState()
    }

    override fun onResume() {
        super.onResume()
        //从系统设置返回后刷新引导卡片
        refreshGuide()
        refreshStatus()
    }

    override fun onDestroyView() {
        handler.removeCallbacks(countdownRunnable)
        if (timer != null) {
            timer!!.cancel()
        }
        super.onDestroyView()
    }
}
