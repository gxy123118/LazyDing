package com.gxy.bingtalk.ui.fragment

import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.afollestad.materialdialogs.MaterialDialog
import com.blankj.utilcode.util.ToastUtils
import com.drake.channel.receiveEvent
import com.gxy.bingtalk.AndroidxBaseFragment
import com.gxy.bingtalk.R
import com.gxy.bingtalk.databinding.FragmentDayBinding
import com.gxy.bingtalk.ui.WelcomeActivity
import com.gxy.bingtalk.utils.AlarmScheduler
import com.gxy.bingtalk.utils.PermissionChecker
import com.gxy.bingtalk.utils.PermissionGuide
import com.gxy.bingtalk.utils.TimeOrDateUtil
import java.util.Calendar
import java.util.Locale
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
            pickDateTime("am", "上班打卡时间") { onDuty(it) }
        } else if (id == R.id.endLayoutView) {
            //设置下班时间
            pickDateTime("pm", "下班打卡时间") { offDuty(it) }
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
     * 单弹窗选日期 + 时间：日期是今天起 7 天的横排按钮，时间是两个数字输入框（24 小时制，北京时间）
     * 默认带上次设定的时间；今天该时间已过则默认选明天
     */
    private fun pickDateTime(type: String, title: String, onPicked: (Long) -> Unit) {
        val view = layoutInflater.inflate(R.layout.dialog_datetime_picker, null)
        val chipContainer = view.findViewById<LinearLayout>(R.id.dateChips)
        val hourInput = view.findViewById<EditText>(R.id.hourInput)
        val minuteInput = view.findViewById<EditText>(R.id.minuteInput)
        val preview = view.findViewById<TextView>(R.id.preview)

        val tz = TimeOrDateUtil.BEIJING
        val nowCal = Calendar.getInstance(tz)

        // 默认时间：上次设定的时间；没设过就给下一个整点
        val saved = AlarmScheduler.getSavedTime(requireContext(), type)
        val defaultTime = if (saved > 0) {
            Calendar.getInstance(tz).apply { timeInMillis = saved }
        } else {
            (nowCal.clone() as Calendar).apply {
                add(Calendar.HOUR_OF_DAY, 1)
                set(Calendar.MINUTE, 0)
            }
        }
        val defaultHour = defaultTime.get(Calendar.HOUR_OF_DAY)
        val defaultMinute = defaultTime.get(Calendar.MINUTE)
        hourInput.setText(String.format(Locale.CHINA, "%02d", defaultHour))
        minuteInput.setText(String.format(Locale.CHINA, "%02d", defaultMinute))

        val days = (0 until 7).map { offset ->
            (nowCal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, offset)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        }
        // 今天这个点还没过就选今天，否则选明天
        val todayTarget = (days[0].clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, defaultHour)
            set(Calendar.MINUTE, defaultMinute)
        }
        var selected = if (todayTarget.timeInMillis > System.currentTimeMillis()) 0 else 1
        val chips = mutableListOf<TextView>()

        fun updateChips() {
            chips.forEachIndexed { index, chip ->
                val on = index == selected
                chip.isSelected = on
                chip.setTextColor(requireContext().getColor(if (on) R.color.onSignal else R.color.textPrimary))
            }
        }

        fun targetTime(): Long? {
            val h = hourInput.text.toString().toIntOrNull()
            val m = minuteInput.text.toString().toIntOrNull()
            if (h == null || m == null || h !in 0..23 || m !in 0..59) return null
            return (days[selected].clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, h)
                set(Calendar.MINUTE, m)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        fun updatePreview() {
            val target = targetTime()
            preview.text = if (target == null) {
                "请输入 00:00 ~ 23:59 的时间"
            } else {
                "${TimeOrDateUtil.timestampToDate(target)}（北京时间）"
            }
        }

        days.forEachIndexed { index, cal ->
            val dayName = when (index) {
                0 -> "今天"
                1 -> "明天"
                2 -> "后天"
                else -> "周" + "日一二三四五六"[cal.get(Calendar.DAY_OF_WEEK) - 1]
            }
            val date = String.format(
                Locale.CHINA, "%d/%d", cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
            )
            val chip = TextView(requireContext()).apply {
                text = "$dayName\n$date"
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                setBackgroundResource(R.drawable.bg_chip)
                setOnClickListener {
                    selected = index
                    updateChips()
                    updatePreview()
                }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
            chipContainer.addView(chip, lp)
            chips.add(chip)
        }
        updateChips()
        updatePreview()

        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = updatePreview()
        }
        hourInput.addTextChangedListener(watcher)
        minuteInput.addTextChangedListener(watcher)

        val dialog = AlertDialog.Builder(requireActivity())
            .setTitle(title)
            .setView(view)
            .setNegativeButton("取消", null)
            .setPositiveButton("确定", null)
            .create()
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val target = targetTime()
            if (target == null) {
                ToastUtils.showShort("请输入 00:00 ~ 23:59 的时间")
                return@setOnClickListener
            }
            if (target <= System.currentTimeMillis()) {
                ToastUtils.showShort("时间不能早于当前时间")
                return@setOnClickListener
            }
            dialog.dismiss()
            onPicked(target)
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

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
                viewBinding?.startTimeView?.text = TimeOrDateUtil.formatDuration(remaining * 1000)
            } else {
                // 到点后闹钟会自动续期到下一个工作日，读续期后的时间继续显示
                val next = context?.let { AlarmScheduler.getSavedTime(it, "am") } ?: 0L
                if (next > now) {
                    amTargetTime = next
                    viewBinding?.amTime?.text = TimeOrDateUtil.timestampToTime(next)
                } else {
                    viewBinding?.startTimeView?.text = "--"
                    amTargetTime = 0
                }
            }
        }
        if (pmTargetTime > 0) {
            val remaining = (pmTargetTime - now) / 1000
            if (remaining > 0) {
                viewBinding?.endTimeView?.text = TimeOrDateUtil.formatDuration(remaining * 1000)
            } else {
                val next = context?.let { AlarmScheduler.getSavedTime(it, "pm") } ?: 0L
                if (next > now) {
                    pmTargetTime = next
                    viewBinding?.pmTime?.text = TimeOrDateUtil.timestampToTime(next)
                } else {
                    viewBinding?.endTimeView?.text = "--"
                    pmTargetTime = 0
                }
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
