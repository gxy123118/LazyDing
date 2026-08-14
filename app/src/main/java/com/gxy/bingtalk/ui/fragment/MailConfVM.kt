package com.gxy.bingtalk.ui.fragment


import com.gxy.bingtalk.base.BaseViewModel
import com.gxy.bingtalk.utils.MailSender
import com.gxy.bingtalk.utils.SendMailUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MailConfVM : BaseViewModel() {

    fun sendMail(fromEmail: String, fromAuth: String, toEmail: String) = launch {
        withContext(Dispatchers.IO) {
            MailSender().sendTextMail(
                SendMailUtil.createMail(
                    toEmail,
                    "测试邮件",
                    fromEmail,
                    fromAuth
                )
            )
        }
    }
}