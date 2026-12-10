package com.gxy.bingtalk.utils

import com.blankj.utilcode.util.CacheDiskUtils
import com.blankj.utilcode.util.ToastUtils
import com.gxy.bingtalk.bean.MailInfo
import java.io.File

object SendMailUtil {
    fun send(
        toAddress: String?, emailMessage: String
    ) {
        if (toAddress.isNullOrEmpty()) {
            ToastUtils.showLong("未配置收件邮箱，请到设置-邮件配置中填写")
            return
        }
        val senderEmail = CacheDiskUtils.getInstance().getString("senderEmail", "")
        val senderAuth = CacheDiskUtils.getInstance().getString("senderAuth", "")
        if (senderEmail.isEmpty() || senderAuth.isEmpty()) {
            ToastUtils.showLong("未配置发件邮箱，请到设置-邮件配置中填写自己的QQ邮箱和授权码")
            return
        }
        Thread {
            try {
                MailSender().sendTextMail(
                    createMail(
                        toAddress,
                        emailMessage,
                        senderEmail,
                        senderAuth
                    )
                )
            } catch (e: Exception) {
                e.printStackTrace()
                ToastUtils.showLong("邮件发送失败：${e.message}")
            }
        }
            .start()
    }

    /**
     * 打卡结果邮件：有截图时作为附件一并发送，没有截图时退化为纯文本邮件
     */
    fun sendSignResult(toAddress: String?, emailMessage: String, screenshot: File?) {
        if (toAddress.isNullOrEmpty()) {
            ToastUtils.showLong("未配置收件邮箱，请到设置-邮件配置中填写")
            return
        }
        val senderEmail = CacheDiskUtils.getInstance().getString("senderEmail", "")
        val senderAuth = CacheDiskUtils.getInstance().getString("senderAuth", "")
        if (senderEmail.isEmpty() || senderAuth.isEmpty()) {
            ToastUtils.showLong("未配置发件邮箱，请到设置-邮件配置中填写自己的QQ邮箱和授权码")
            return
        }
        Thread {
            try {
                if (screenshot != null && screenshot.exists()) {
                    MailSender().sendAccessoryMail(
                        createAttachMail(
                            toAddress, screenshot, senderEmail, senderAuth,
                            "自动打卡通知", emailMessage
                        )
                    )
                } else {
                    MailSender().sendTextMail(
                        createMail(toAddress, emailMessage, senderEmail, senderAuth)
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
                ToastUtils.showLong("邮件发送失败：${e.message}")
            }
        }.start()
    }

    @JvmStatic
    fun sendAttachFileEmail(toAddress: String, filePath: String?) {
        val file = File(filePath)
        if (!file.exists()) {
            ToastUtils.showLong("打卡记录不存在，请检查")
            return
        }
        val senderEmail = CacheDiskUtils.getInstance().getString("senderEmail", "")
        val senderAuth = CacheDiskUtils.getInstance().getString("senderAuth", "")
        if (senderEmail.isEmpty() || senderAuth.isEmpty()) {
            ToastUtils.showLong("未配置发件邮箱，请到设置-邮件配置中填写自己的QQ邮箱和授权码")
            return
        }
        Thread {
            try {
                MailSender().sendAccessoryMail(
                    createAttachMail(
                        toAddress,
                        file,
                        senderEmail,
                        senderAuth
                    )
                )
            } catch (e: Exception) {
                e.printStackTrace()
                ToastUtils.showLong("邮件发送失败：${e.message}")
            }
        }.start()
    }

    fun createMail(
        toAddress: String?,
        emailMessage: String,
        senderEmail: String = "",
        senderAuth: String = ""
    ): MailInfo {
        val mailInfo = MailInfo()
        mailInfo.mailServerHost = "smtp.qq.com" //发送方邮箱服务器
        mailInfo.mailServerPort = "465" //发送方邮箱端口号
        mailInfo.isValidate = true
        mailInfo.userName = senderEmail // 发送者邮箱地址
        mailInfo.password = senderAuth //邮箱授权码，不是密码
        mailInfo.toAddress = toAddress // 接收者邮箱
        mailInfo.fromAddress = senderEmail // 发送者邮箱
        mailInfo.subject = "自动打卡通知" // 邮件主题
        if (emailMessage == "") {
            mailInfo.content =
                "未监听到打卡成功的通知，请手动登录检查" + TimeOrDateUtil.timestampToDate(System.currentTimeMillis()) // 邮件文本
        } else {
            mailInfo.content = emailMessage // 邮件文本
        }
        return mailInfo
    }

    fun createAttachMail(
        toAddress: String,
        file: File,
        senderEmail: String = "",
        senderAuth: String = "",
        subject: String = "打卡记录",
        content: String = ""
    ): MailInfo {
        val mailInfo = MailInfo()
        mailInfo.mailServerHost = "smtp.qq.com" //发送方邮箱服务器
        mailInfo.mailServerPort = "465" //发送方邮箱端口号
        mailInfo.isValidate = true
        mailInfo.userName = senderEmail // 发送者邮箱地址
        mailInfo.password = senderAuth //邮箱授权码，不是密码
        mailInfo.toAddress = toAddress // 接收者邮箱
        mailInfo.fromAddress = senderEmail // 发送者邮箱
        mailInfo.subject = subject // 邮件主题
        mailInfo.content = content // 邮件文本
        mailInfo.attachFile = file
        return mailInfo
    }
}
