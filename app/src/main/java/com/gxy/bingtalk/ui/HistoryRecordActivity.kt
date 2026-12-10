package com.gxy.bingtalk.ui

import android.os.CountDownTimer
import android.os.Environment
import android.view.View
import androidx.core.content.ContextCompat
import com.afollestad.materialdialogs.MaterialDialog
import com.blankj.utilcode.util.SizeUtils
import com.blankj.utilcode.util.ToastUtils
import com.gyf.immersionbar.ImmersionBar
import com.gxy.bingtalk.AndroidxBaseActivity
import com.gxy.bingtalk.BaseApplication.Companion.daoSession
import com.gxy.bingtalk.R
import com.gxy.bingtalk.adapter.HistoryRecordAdapter
import com.gxy.bingtalk.bean.HistoryRecordBean
import com.gxy.bingtalk.databinding.ActivityHistoryBinding
import com.gxy.bingtalk.greendao.HistoryRecordBeanDao
import com.gxy.bingtalk.utils.ExcelUtils
import com.gxy.bingtalk.utils.StatusBarColorUtil
import com.gxy.bingtalk.utils.Utils
import com.gxy.bingtalk.widgets.EasyPopupWindow
import com.scwang.smartrefresh.layout.api.RefreshLayout
import java.io.File

class HistoryRecordActivity : AndroidxBaseActivity<ActivityHistoryBinding?>(),
    View.OnClickListener {
    private lateinit var recordBeanDao: HistoryRecordBeanDao
    private val dataBeans: MutableList<HistoryRecordBean> = ArrayList()
    private var historyAdapter: HistoryRecordAdapter? = null

    override fun setupTopBarLayout() {
        StatusBarColorUtil.setColor(this, ContextCompat.getColor(this, R.color.colorAppThemeLight))
        ImmersionBar.with(this).statusBarDarkFont(false).init()
        viewBinding!!.titleView.text = "打卡记录"
        viewBinding!!.titleRightView.setOnClickListener(this)
    }

    public override fun initData() {
        recordBeanDao = daoSession!!.historyRecordBeanDao
        dataBeans.addAll(recordBeanDao.loadAll())
        render()
    }

    public override fun initEvent() {
        viewBinding!!.refreshLayout.setOnRefreshListener { layout: RefreshLayout ->
            object : CountDownTimer(1500, 500) {
                override fun onTick(millisUntilFinished: Long) {}
                override fun onFinish() {
                    dataBeans.clear()
                    dataBeans.addAll(recordBeanDao.loadAll())
                    layout.finishRefresh()
                    render()
                }
            }.start()
        }
        viewBinding!!.refreshLayout.setEnableLoadMore(false)
    }

    private fun render() {
        if (dataBeans.isEmpty()) {
            viewBinding!!.emptyView.visibility = View.VISIBLE
            viewBinding!!.historyListView.adapter = null
            historyAdapter = null
            return
        }
        viewBinding!!.emptyView.visibility = View.GONE
        val adapter = historyAdapter
        if (adapter == null) {
            historyAdapter = HistoryRecordAdapter(this, dataBeans)
            viewBinding!!.historyListView.adapter = historyAdapter
        } else {
            adapter.notifyDataSetChanged()
        }
    }

    override fun onClick(view: View) {
        val easyPopupWindow = EasyPopupWindow(this, items)
        easyPopupWindow.setPopupWindowClickListener(object : EasyPopupWindow.PopupWindowClickListener {
            override fun popupWindowClick(position: Int) {
                if (position == 0) {
                    //添加导出功能
                    if (dataBeans.size == 0) {
                        MaterialDialog(this@HistoryRecordActivity).show {
                            title(text = "温馨提示")
                            message(text = "空空如也，无法删除")
                            positiveButton()
                        }
                    } else {
                        MaterialDialog(this@HistoryRecordActivity).show {
                            title(text = "清除")
                            message(text = "是否确定清除打卡记录？")
                            positiveButton {
                                recordBeanDao.deleteAll()
                                dataBeans.clear()
                                render()
                            }
                        }
                    }
                } else if (position == 1) {
                    val emailAddress = Utils.readEmailAddress()
                    if (emailAddress == "") {
                        ToastUtils.showShort("未设置邮箱，无法导出")
                        return
                    }
                    if (dataBeans.size == 0) {
                        ToastUtils.showShort("无打卡记录，无法导出")
                        return
                    }
                    MaterialDialog(this@HistoryRecordActivity).show {
                        title(text = "导出")
                        message(text = "导出到$emailAddress？")
                        positiveButton {
                            pullToEmail(dataBeans)
                        }
                        negativeButton()
                    }
                }
            }
        })
        easyPopupWindow.showAsDropDown(
            viewBinding!!.titleRightView,
            viewBinding!!.titleRightView.width - easyPopupWindow.width,
            SizeUtils.dp2px(10f)
        )
    }

    private fun pullToEmail(historyBeans: List<HistoryRecordBean>) {
        val dir = File(getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), "DingRecord")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        ExcelUtils.initExcel("$dir/打卡记录表.xls", excelTitle)
        val fileName = "$dir/打卡记录表.xls"
        ExcelUtils.writeObjListToExcel(historyBeans, fileName)
    }

    companion object {
        private val items = listOf("删除记录", "导出记录")
        private val excelTitle: Array<String?> = arrayOf("uuid", "日期", "打卡信息")
    }
}
