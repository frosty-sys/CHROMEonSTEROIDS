package com.frostysys.chrome

import android.app.Application
import com.frostysys.chrome.ai.LocalOpenAiServer
import com.frostysys.chrome.ai.SteroidsAiRouter
import com.frostysys.chrome.data.ChromePrefs
import com.frostysys.chrome.download.DownloadEngine

class ChromeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ChromePrefs.applyThemeMode(this)
        DownloadEngine.ensureInitialized(this)
        SteroidsAiRouter.preWarmProviderCatalogs(this)
        if (ChromePrefs.isLocalAiServerEnabled(this)) {
            runCatching { LocalOpenAiServer.start(this) }
        }
        runCatching { android.webkit.CookieManager.getInstance().setAcceptCookie(true) }
    }
}
