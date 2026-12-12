package com.gxy.bingtalk.adapter

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView
import com.gxy.bingtalk.R
import com.gxy.bingtalk.bean.HistoryRecordBean

class HistoryRecordAdapter(mContext: Context?, private val beanList: List<HistoryRecordBean>?) :
    BaseAdapter() {
    private val mInflater: LayoutInflater

    init {
        mInflater = LayoutInflater.from(mContext)
    }

    override fun getCount(): Int {
        return beanList?.size ?: 0
    }

    override fun getItem(position: Int): Any {
        return beanList!![position]
    }

    override fun getItemId(position: Int): Long {
        return position.toLong()
    }

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val itemView: View
        val holder: HistoryViewHolder
        if (convertView == null) {
            itemView = mInflater.inflate(R.layout.item_list, parent, false)
            holder = HistoryViewHolder(itemView)
            itemView.tag = holder
        } else {
            itemView = convertView
            holder = convertView.tag as HistoryViewHolder
        }
        holder.bindData(beanList!![position])
        return itemView
    }

    /**
     * item_list.xml 里的 tagView 是普通 View（8dp 小圆点），
     * 不能再按 ImageView 取，否则首帧渲染时 ClassCastException 直接闪退。
     */
    private class HistoryViewHolder(root: View) {
        private val tagView: View? = root.findViewById(R.id.tagView)
        private val noticeDate: TextView? = root.findViewById(R.id.noticeDate)
        private val noticeMessage: TextView? = root.findViewById(R.id.noticeMessage)

        fun bindData(historyBean: HistoryRecordBean) {
            val message = historyBean.message ?: ""
            //条目复用时必须两种状态都显式设置，否则会残留上一条的颜色
            tagView?.setBackgroundResource(
                if (message.contains("成功")) R.drawable.bg_dot_success
                else R.drawable.bg_dot_danger
            )
            noticeMessage?.text = message
            noticeDate?.text = historyBean.date
        }
    }
}
