package com.gxy.bingtalk.ui.fragment

import androidx.databinding.ObservableBoolean
import com.gxy.bingtalk.base.BaseViewModel

class PermissionVM : BaseViewModel() {
    val accessibilityEnable = ObservableBoolean()
    val bgStartEnable = ObservableBoolean()

}