package com.frostysys.chrome

import android.app.Application
import com.frostysys.chrome.ai.SteroidsAiRouter
import com.frostysys.chrome.data.ChromePrefs

class ChromeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ChromePrefs.applyThemeMode(this)
        SteroidsAiRouter.preWarmProviderCatalogs(this)
    }
}
