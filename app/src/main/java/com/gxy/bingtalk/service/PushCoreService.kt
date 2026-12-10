package com.gxy.bingtalk.service

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Build
import android.util.Log
import cn.jpush.android.api.CustomMessage
import cn.jpush.android.api.JPushInterface
import cn.jpush.android.service.JPushMessageService
import com.blankj.utilcode.util.AppUtils
import com.blankj.utilcode.util.CacheDiskUtils
import com.blankj.utilcode.util.DeviceUtils
import com.blankj.utilcode.util.ScreenUtils
import com.gxy.bingtalk.AndroidxBaseActivity
import com.gxy.bingtalk.bean.BodyMsg
import com.gxy.bingtalk.bean.PushAudience
import com.gxy.bingtalk.bean.PushMessage
import com.gxy.bingtalk.net.RetrofitManager
import com.gxy.bingtalk.net.api.PushApi
import com.gxy.bingtalk.ui.MainActivity
import com.gxy.bingtalk.ui.WakeLaunchActivity
import com.gxy.bingtalk.utils.SendMailUtil
import com.gxy.bingtalk.utils.Utils
import com.gxy.bingtalk.utils.launchWithExpHandler
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PushCoreService : JPushMessageService() {
    override fun onMessage(context: Context, customMessage: CustomMessage) {
        Log.d(TAG, customMessage.message)
        val senderRegId = customMessage.title
        if (MSG_MAIL_CHECK == customMessage.message) {
            wakeAndLaunch(context, MainActivity.ACTION_SEND_MAIL)
            reply(senderRegId)
        } else if (MSG_SIGN == customMessage.message) {
            wakeAndLaunch(context, MainActivity.ACTION_LAUNCH_DING)
        } else if (MSG_STATUS_REPORT == customMessage.message) {
            val emailAddress = Utils.readEmailAddress()
            val manager = context.getSystemService(AndroidxBaseActivity.BATTERY_SERVICE) as BatteryManager
            val charging = manager.isCharging
            val curBattery = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)///当前电量百分比
            val regId = JPushInterface.getRegistrationID(context)
            val screenLock = ScreenUtils.isScreenLock()
            val androidAPI = Build.VERSION.SDK_INT
            val manufacturer = Build.MANUFACTURER
            val model = DeviceUtils.getModel()
            val appInfo = AppUtils.getAppInfo()
            val message = "注册ID: $regId ${if (screenLock) "是" else "未"}锁屏 " +
                    "当前${if (charging) "正在" else "未"}充电： 当前电量百分比：$curBattery %," +
                    "安卓版本:${androidAPI}, 厂商:${manufacturer},型号：$model, 应用版本${appInfo.versionName}"
            SendMailUtil.send(emailAddress, message)
        } else if (MSG_SCREEN_SHOT == customMessage.message) {
            wakeAndLaunch(context, MainActivity.ACTION_SCREENSHOT)
        } else if (MSG_SLEEP == customMessage.message) {
            val ifLock = ScreenUtils.isScreenLock()
            if (ifLock.not()) {
                //TODO turn off screen
            }
        } else if (MSG_MANUAL_SIGN == customMessage.message) {
            wakeAndLaunch(context, MainActivity.ACTION_MANUAL_SIGN)
        }
        super.onMessage(context, customMessage)
    }

    /**
     * 拉起解锁界面，由 WakeLaunchActivity 负责亮屏、解除锁屏后再执行对应动作
     */
    private fun wakeAndLaunch(context: Context, action: String) {
        try {
            context.startActivity(Intent(context, WakeLaunchActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                putExtra(WakeLaunchActivity.EXTRA_ACTION, action)
            })
        } catch (e: Exception) {
            Log.e(TAG, "拉起解锁界面失败，请检查悬浮窗权限", e)
        }
    }

    @OptIn(DelicateCoroutinesApi::class)
    private fun reply(targetRegId: String) {
        launchWithExpHandler {
            withContext(Dispatchers.IO) {
                val api = RetrofitManager.retrofitClient.create(PushApi::class.java)
                val pushMessage = PushMessage()
                pushMessage.audience = PushAudience().apply {
                    registration_id = mutableListOf(targetRegId)
                }
                pushMessage.message = BodyMsg().apply {
                    msg_content = MSG_REPLY
                    title = CacheDiskUtils.getInstance().getString("pushRegId")
                }
                api.pushMsg(pushMessage)
            }
        }
    }

    companion object {
        private const val TAG = "MyReceiver"
        const val MSG_MAIL_CHECK = "check"
        const val MSG_SIGN = "sign"
        const val MSG_STATUS_REPORT = "statusReport"
        const val MSG_SCREEN_SHOT = "screenShot"
        const val MSG_SLEEP = "goToSleep"
        const val MSG_MANUAL_SIGN = "manualSign"
        const val MSG_REPLY = "reply"
    }
}
