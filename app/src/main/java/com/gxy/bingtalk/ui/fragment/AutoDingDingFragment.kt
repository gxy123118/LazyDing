package com.gxy.bingtalk.ui.fragment

import android.content.Intent
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import com.blankj.utilcode.util.ToastUtils
import com.drake.channel.receiveEvent
import com.jzxiang.pickerview.TimePickerDialog
import com.jzxiang.pickerview.data.Type
import com.gxy.bingtalk.AndroidxBaseFragment
import com.gxy.bingtalk.R
import com.gxy.bingtalk.databinding.FragmentDayBinding
import com.gxy.bingtalk.net.RetrofitManager
import com.gxy.bingtalk.net.api.WorkDayApi
import com.gxy.bingtalk.ui.WelcomeActivity
import com.gxy.bingtalk.utils.AlarmScheduler
import com.gxy.bingtalk.utils.Constant
import com.gxy.bingtalk.utils.SendMailUtil
import com.gxy.bingtalk.utils.TimeOrDateUtil
import com.gxy.bingtalk.utils.Utils
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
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
        receiveEvent<String> {
            val intent = Intent(context, WelcomeActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            context?.startActivity(intent)
            val emailAddress = Utils.readEmailAddress()
            if (emailAddress == "") {
                Log.d("receive event", "邮箱地址为空")
                ToastUtils.showShort("收件邮箱未设置")
            } else {
                if (it.isNotEmpty()){
                    SendMailUtil.send(emailAddress, it)
                }
            }

        }
    }

    override fun initEvent() {}

    override fun onClick(v: View) {
        val id = v.id
        if (id == R.id.startLayoutView) {
            //设置上班时间
            TimePickerDialog.Builder().setThemeColor(Color.BLUE)
                .setWheelItemTextSize(15)
                .setCyclic(false)
                .setMinMillseconds(System.currentTimeMillis())
                .setMaxMillseconds(System.currentTimeMillis() + Constant.ONE_WEEK)
                .setType(Type.ALL)
                .setCallBack { timePickerView: TimePickerDialog?, millSeconds: Long ->
                    viewBinding!!.amTime.text = TimeOrDateUtil.timestampToDate(millSeconds)
                    //计算时间差
                    onDuty(millSeconds)
                }.build().show(childFragmentManager, "year_month_day_hour_minute")
        } else if (id == R.id.endLayoutView) {
            //设置下班时间
            TimePickerDialog.Builder().setThemeColor(Color.BLUE)
                .setWheelItemTextSize(15)
                .setCyclic(false)
                .setMinMillseconds(System.currentTimeMillis())
                .setMaxMillseconds(System.currentTimeMillis() + Constant.ONE_WEEK)
                .setType(Type.ALL)
                .setCallBack { timePickerView: TimePickerDialog?, millSeconds: Long ->
                    viewBinding!!.pmTime.text = TimeOrDateUtil.timestampToDate(millSeconds)
                    //计算时间差
                    offDuty(millSeconds)
                }.build().show(childFragmentManager, "year_month_day_hour_minute")
        } else if (id == R.id.endAmDuty) {
            if (amTargetTime > 0) {
                AlarmScheduler.cancel(requireContext(), "am")
                amTargetTime = 0
                viewBinding!!.startTimeView.text = "--"
            }
        } else if (id == R.id.endPmDuty) {
            if (pmTargetTime > 0) {
                AlarmScheduler.cancel(requireContext(), "pm")
                pmTargetTime = 0
                viewBinding!!.endTimeView.text = "--"
            }
        }
    }

    private fun onDuty(millSeconds: Long) {
        val deltaTime = TimeOrDateUtil.deltaTime(millSeconds / 1000)
        if (deltaTime == 0L) return
        viewBinding!!.amTime.text = TimeOrDateUtil.timestampToDate(millSeconds)
        if (amTargetTime > 0) {
            ToastUtils.showShort("已有任务在进行中")
            return
        }
        amTargetTime = millSeconds
        AlarmScheduler.schedule(requireContext(), "am", millSeconds)
        startCountdownDisplay()
        setNextPeriod(millSeconds) { nextTime ->
            amTargetTime = nextTime
            AlarmScheduler.schedule(requireContext(), "am", nextTime)
        }
    }

    private fun offDuty(millSeconds: Long) {
        val deltaTime = TimeOrDateUtil.deltaTime(millSeconds / 1000)
        if (deltaTime == 0L) return
        viewBinding!!.pmTime.text = TimeOrDateUtil.timestampToDate(millSeconds)
        if (pmTargetTime > 0) {
            ToastUtils.showShort("已有任务在进行中")
            return
        }
        pmTargetTime = millSeconds
        AlarmScheduler.schedule(requireContext(), "pm", millSeconds)
        startCountdownDisplay()
        setNextPeriod(millSeconds) { nextTime ->
            pmTargetTime = nextTime
            AlarmScheduler.schedule(requireContext(), "pm", nextTime)
        }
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
                viewBinding?.startTimeView?.text = remaining.toString()
            } else {
                viewBinding?.startTimeView?.text = "--"
                amTargetTime = 0
            }
        }
        if (pmTargetTime > 0) {
            val remaining = (pmTargetTime - now) / 1000
            if (remaining > 0) {
                viewBinding?.endTimeView?.text = remaining.toString()
            } else {
                viewBinding?.endTimeView?.text = "--"
                pmTargetTime = 0
            }
        }
    }

    private fun restoreAlarmState() {
        val ctx = requireContext()
        val savedAm = AlarmScheduler.getSavedTime(ctx, "am")
        val savedPm = AlarmScheduler.getSavedTime(ctx, "pm")
        if (savedAm > System.currentTimeMillis()) {
            amTargetTime = savedAm
            viewBinding!!.amTime.text = TimeOrDateUtil.timestampToDate(savedAm)
            startCountdownDisplay()
        }
        if (savedPm > System.currentTimeMillis()) {
            pmTargetTime = savedPm
            viewBinding!!.pmTime.text = TimeOrDateUtil.timestampToDate(savedPm)
            startCountdownDisplay()
        }
    }

    @OptIn(DelicateCoroutinesApi::class)
    private fun setNextPeriod(millSeconds: Long, block: (timeStamp:Long)->Unit){
        val retrofit = RetrofitManager.workdayClient
        val api = retrofit.create(WorkDayApi::class.java)
        GlobalScope.launch(Dispatchers.Main) {
            val nextWorkdayCal = withContext(Dispatchers.IO){
                val resp = api.getNextWorkday()
                resp.workday?.date?.let {
                    val curCal = Calendar.getInstance()
                    curCal.timeInMillis = millSeconds

                    val df = SimpleDateFormat("yyyy-MM-dd", Locale.CHINESE)
                    val nextWorkdayCal = Calendar.getInstance()
                    nextWorkdayCal.time = df.parse(it)!!
                    nextWorkdayCal.set(Calendar.HOUR_OF_DAY, curCal.get(Calendar.HOUR_OF_DAY))
                    nextWorkdayCal.set(Calendar.MINUTE, curCal.get(Calendar.MINUTE))
                    nextWorkdayCal.set(Calendar.SECOND, curCal.get(Calendar.SECOND))
                    nextWorkdayCal
                }
            }
            if (nextWorkdayCal != null) {
                block.invoke(nextWorkdayCal.timeInMillis)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        restoreAlarmState()
    }

    override fun onDestroyView() {
        handler.removeCallbacks(countdownRunnable)
        if (timer != null) {
            timer!!.cancel()
        }
        super.onDestroyView()
    }
}