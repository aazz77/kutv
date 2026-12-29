package com.kutv.data

import android.app.Application
import java.io.File

/** 全局 Application 持有者 (SharedPreferences 名称与包名同步为 kutv). */
object Ctx {
    lateinit var app: Application

    val prefs by lazy { app.getSharedPreferences("kutv", Application.MODE_PRIVATE) }

    val filesDir: File get() = app.filesDir
}
