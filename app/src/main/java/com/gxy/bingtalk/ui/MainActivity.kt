package com.gxy.bingtalk.ui

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.MenuItem
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.viewpager2.widget.ViewPager2
import com.afollestad.materialdialogs.MaterialDialog
import com.blankj.utilcode.util.IntentUtils
import com.blankj.utilcode.util.TimeUtils
import com.gyf.immersionbar.ImmersionBar
import com.gxy.bingtalk.AndroidxBaseActivity
import com.gxy.bingtalk.R
import com.gxy.bingtalk.actions.AttendanceNavigator
import com.gxy.bingtalk.actions.DingSignAction
import com.gxy.bingtalk.adapter.FragAdapter
import com.gxy.bingtalk.databinding.ActivityMainBinding
import com.gxy.bingtalk.service.BaseAccessibilityService
import com.gxy.bingtalk.ui.fragment.AutoDingDingFragment
import com.gxy.bingtalk.ui.fragment.SettingsFragment
import com.gxy.bingtalk.utils.Constant
import com.gxy.bingtalk.utils.MailSender
import com.gxy.bingtalk.utils.PermissionChecker
import com.gxy.bingtalk.utils.ScreenCapture
import com.gxy.bingtalk.utils.SendMailUtil
import com.gxy.bingtalk.utils.SendMailUtil.createMail
import com.gxy.bingtalk.utils.SendMailUtil.send
import com.gxy.bingtalk.utils.StatusBarColorUtil
import com.gxy.bingtalk.utils.Utils
import com.gxy.bingtalk.utils.launchWithExpHandler
import com.gxy.bingtalk.utils.toast
import kotlinx.coroutines.Job

class MainActivity : AndroidxBaseActivity<ActivityMainBinding?>() {
    private var menuItem: MenuItem? = null
    private var actionJob: Job? = null
    private val fragmentList: MutableList<Fragment> = ArrayList()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        this.window.addFlags(
            WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )
    }

    override fun setupTopBarLayout() {
        StatusBarColorUtil.setColor(this, ContextCompat.getColor(this, R.color.colorAppThemeLight))
        ImmersionBar.with(this).statusBarDarkFont(false).init()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        execAction(intent)
    }

    override fun initData() {
        execAction(intent)
        fragmentList.add(AutoDingDingFragment())
        fragmentList.add(SettingsFragment())
    }

    private fun execAction(intent: Intent) {
        val action = intent.getStringExtra(EXTRA_ACTION)
        if (ACTION_SEND_MAIL == action) {
            val emailAddress = Utils.readEmailAddress()
            Log.d("action", "sending email:$emailAddress")
            val emailMessage =
                "如果发送指令1分钟内收到，说明应用正常运行中。" + TimeUtils.getNowString()
            send(emailAddress, emailMessage)
        } else if (ACTION_LAUNCH_DING == action) {
            try {
                viewBinding!!.root.postDelayed({
                    Log.d("action", "trying to launch dingding")
                    startActivity(IntentUtils.getLaunchAppIntent(Constant.DINGDING))
                    AttendanceNavigator.triggerIfNeeded()
                }, 2000)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        } else if (ACTION_SCREENSHOT == action) {
            val emailAddress = Utils.readEmailAddress()
            ScreenCapture.capture(
                applicationContext, "remote_${System.currentTimeMillis()}.jpg"
            ) { file ->
                if (file == null) {
                    SendMailUtil.send(
                        emailAddress,
                        "远程截图失败：请确认已开启无障碍基础服务且系统为 Android 11 及以上"
                    )
                } else {
                    SendMailUtil.sendAttachFileEmail(emailAddress, file.absolutePath)
                }
            }
        } else if (ACTION_MANUAL_SIGN == action) {
            val dingAction = DingSignAction()
            if (actionJob?.isCompleted.let { it != null && !it }) {
                toast("有正在运行的任务")
                return
            } else if (!PermissionChecker.isAccessibilityServiceOn(
                    this, BaseAccessibilityService::class.java
                )
            ) {
                toast("未开启相应的辅助服务")
                return
            }
            actionJob = launchWithExpHandler {
                dingAction.run(this@MainActivity)
            }
            actionJob?.invokeOnCompletion {
                toast("执行结束")
                val emailAddress = Utils.readEmailAddress()
                val emailMessage = dingAction.message.toString()
                MailSender().sendTextMail(createMail(emailAddress, emailMessage))
            }
        }
    }

    public override fun initEvent() {
        viewBinding!!.bottomNavigation.setOnItemSelectedListener { item: MenuItem ->
            val itemId = item.itemId
            if (itemId == R.id.nav_auto_sign) {
                viewBinding!!.mViewPager.currentItem = 0
            } else if (itemId == R.id.nav_settings) {
                viewBinding!!.mViewPager.currentItem = 1
            }
            false
        }
        val fragmentAdapter = FragAdapter(this, fragmentList)
        viewBinding!!.mViewPager.adapter = fragmentAdapter
        viewBinding!!.mViewPager.offscreenPageLimit = fragmentList.size
        viewBinding!!.mViewPager.registerOnPageChangeCallback(object :
            ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                if (menuItem != null) {
                    menuItem!!.isChecked = false
                } else {
                    viewBinding!!.bottomNavigation.menu.getItem(0).isChecked = false
                }
                menuItem = viewBinding!!.bottomNavigation.menu.getItem(position)
                menuItem!!.isChecked = true
            }
        })
        if (!Utils.isAppAvailable(Constant.DINGDING)) {
            MaterialDialog(this).show {
                title(text = "温馨提醒")
                message(text = "手机没有安装钉钉软件，无法自动打卡")
                positiveButton(text = "退出") {
                    finish()
                }
            }
        } else if (!PermissionChecker.isOverlayGranted(this)) {
            MaterialDialog(this).show {
                title(text = "需要悬浮窗权限")
                message(text = "息屏或后台自动拉起钉钉必须开启悬浮窗权限，否则系统会拦截启动")
                positiveButton(text = "去开启") {
                    startActivity(PermissionChecker.overlaySettingsIntent(this@MainActivity))
                }
                negativeButton(text = "稍后")
            }
        }
    }

    @Deprecated("Deprecated in Java", ReplaceWith("moveTaskToBack(false)"))
    override fun onBackPressed() {
        val childFragment = supportFragmentManager.findFragmentById(R.id.fragmentContainer)
        if (childFragment != null) {
            supportFragmentManager.beginTransaction().remove(childFragment).commit()
            return
        }
        moveTaskToBack(false)
    }

    companion object {
        const val EXTRA_ACTION = "action"
        const val ACTION_SEND_MAIL = "sendMail"
        const val ACTION_LAUNCH_DING = "launchDing"
        const val ACTION_SCREENSHOT = "screenShot"
        const val ACTION_MANUAL_SIGN = "manualSign"
    }
}
