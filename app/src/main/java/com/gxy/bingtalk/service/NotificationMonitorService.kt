package com.gxy.bingtalk.service

import android.app.Notification
import android.content.ComponentName
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.drake.channel.sendEvent
import com.gxy.bingtalk.BaseApplication
import com.gxy.bingtalk.bean.HistoryRecordBean
import com.gxy.bingtalk.greendao.HistoryRecordBeanDao
import com.gxy.bingtalk.utils.ScreenCapture
import com.gxy.bingtalk.utils.SendMailUtil
import com.gxy.bingtalk.utils.TimeOrDateUtil
import com.gxy.bingtalk.utils.Utils
import com.gxy.bingtalk.utils.launchWithExpHandler
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.delay
import java.util.*

class NotificationMonitorService : NotificationListenerService() {

    // 进程被重建后 onListenerConnected 可能晚于通知到达，这里每次按需获取
    private val recordBeanDao: HistoryRecordBeanDao?
        get() = BaseApplication.daoSession?.historyRecordBeanDao

    private var lastKey: String? = null
    private var lastText: String? = null
    private var lastHandledAt = 0L

    /**
     * 钉钉会更新同一条通知，onNotificationPosted 会重复回调，
     * 同一通知（相同 key 或相同文案）在去重窗口内只处理一次
     */
    private fun isDuplicate(sbn: StatusBarNotification, text: String): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastHandledAt < DEDUP_WINDOW_MS && (sbn.key == lastKey || text == lastText)) {
            return true
        }
        lastKey = sbn.key
        lastText = text
        lastHandledAt = now
        return false
    }

    /**
     * 当有新通知到来时会回调
     */
    @OptIn(DelicateCoroutinesApi::class)
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val extras = sbn.notification.extras
        // 获取接收消息APP的包名
        val packageName = sbn.packageName
        // 获取接收消息的内容
        val notificationText = extras.getString(Notification.EXTRA_TEXT)
        if (packageName == "com.alibaba.android.rimet") {
            if (notificationText == null || notificationText == "") {
                return
            }
            if (notificationText.contains("考勤打卡")) {
                if (isDuplicate(sbn, notificationText)) return
                //保存打卡记录
                val bean = HistoryRecordBean()
                bean.uuid = UUID.randomUUID().toString()
                bean.date = TimeOrDateUtil.timestampToDate(System.currentTimeMillis())
                bean.message = notificationText
                recordBeanDao?.save(bean)
                //通知更新界面
                sendEvent(notificationText)
                //等打卡结果页渲染完再截屏，连同打卡结果一起邮件通知
                val emailAddress = Utils.readEmailAddress()
                launchWithExpHandler {
                    delay(CAPTURE_DELAY_MS)
                    ScreenCapture.capture(
                        applicationContext, "sign_${System.currentTimeMillis()}.jpg"
                    ) { screenshot ->
                        SendMailUtil.sendSignResult(emailAddress, notificationText, screenshot)
                    }
                }
            }
        }
    }

    /**
     * 当有通知移除时会回调
     */
    override fun onNotificationRemoved(sbn: StatusBarNotification) {}
    override fun onListenerDisconnected() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            // 通知侦听器断开连接 - 请求重新绑定
            requestRebind(ComponentName(this, NotificationListenerService::class.java))
        }
    }

    companion object {
        // 通知到达不代表结果页已渲染，延迟截屏避开"正在提交"画面
        private const val CAPTURE_DELAY_MS = 1500L
        private const val DEDUP_WINDOW_MS = 60_000L
    }
}
