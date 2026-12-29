package com.kutv

import android.app.Application
import com.kutv.data.ApiSourceStore
import com.kutv.data.CastPrefs
import com.kutv.data.Ctx
import com.kutv.data.SiteFilter
import com.kutv.data.ThemePrefs
import com.kutv.data.live.LiveStore
import com.kutv.danmaku.DanmuSettings
import com.kutv.proxy.LocalProxy

/** KuTV Application: 初始化本机代理与轻量偏好设置. */
class KuTvApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        Ctx.app = this
        LocalProxy.start()
        TvMode.init()
        ThemePrefs.load()
        DanmuSettings.load()
        SiteFilter.load()
        ApiSourceStore.load()
        CastPrefs.load()
        LiveStore.init()
    }
}
