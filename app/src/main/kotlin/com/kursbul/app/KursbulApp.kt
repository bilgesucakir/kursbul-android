package com.kursbul.app

import android.app.Application
import android.os.Build
import com.kursbul.core.api.BaseUrl

class KursbulApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // A release build refuses anything but https; debug may use the emulator's http address.
        val baseUrl = BaseUrl.require(BuildConfig.API_BASE_URL, allowCleartext = BuildConfig.DEBUG)
        container = AppContainer(baseUrl, Build.MODEL)
    }
}
