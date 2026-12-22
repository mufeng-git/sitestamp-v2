package com.cscec.sitestamp

import android.app.Application
import com.cscec.sitestamp.di.AppContainer

/** SiteStamp 2.0 应用入口：持有应用级依赖容器。 */
class SitestampApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
