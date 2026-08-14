package com.gxy.bingtalk.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.blankj.utilcode.util.ToastUtils
import com.gxy.bingtalk.utils.mainHandler
import pub.devrel.easypermissions.EasyPermissions
import pub.devrel.easypermissions.EasyPermissions.PermissionCallbacks

class WelcomeActivity : AppCompatActivity(), PermissionCallbacks {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        //Android 13+ 需要运行时申请通知权限，否则常驻通知和推送通知不显示
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !EasyPermissions.hasPermissions(this, Manifest.permission.POST_NOTIFICATIONS)
        ) {
            EasyPermissions.requestPermissions(
                this,
                "需要通知权限，用于显示打卡状态常驻通知",
                PERMISSION_REQUEST_CODE,
                Manifest.permission.POST_NOTIFICATIONS
            )
        } else {
            startMainActivity()
        }
    }

    private fun startMainActivity() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    override fun onPermissionsGranted(requestCode: Int, perms: List<String>) {
        startMainActivity()
    }

    override fun onPermissionsDenied(requestCode: Int, perms: List<String>) {
        //拒绝通知权限不影响远程打卡主链路，仅通知展示不可用，继续进入主界面
        ToastUtils.showShort("未授予通知权限，通知类功能将不可用")
        mainHandler.postDelayed({ startMainActivity() }, 500)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        //将请求结果传递EasyPermission库处理
        EasyPermissions.onRequestPermissionsResult(requestCode, permissions, grantResults, this)
    }

    companion object {
        private const val PERMISSION_REQUEST_CODE = 1001
    }
}