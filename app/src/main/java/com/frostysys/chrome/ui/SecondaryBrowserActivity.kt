package com.frostysys.chrome.ui

/**
 * Independent multi-window browser activity launched by "Open new window".
 * Uses `launchMode="standard"` + `documentLaunchMode="intoExisting"` with a unique
 * `cos-window://<windowId>` data URI so Android Recents and split-screen/desktop mode
 * treat every window as an independent concurrent browser instance with its own tab list.
 */
class SecondaryBrowserActivity : MainActivity() {
    override val isSecondaryWindow: Boolean = true
}
