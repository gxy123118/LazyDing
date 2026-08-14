package com.gxy.bingtalk

class ApiException(val errorMessage: String, val errorCode: Int) :
    Throwable()