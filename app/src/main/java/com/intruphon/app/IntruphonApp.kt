package com.intruphon.app

import android.app.Application
import com.intruphon.app.data.download.DownloadEngine
import com.intruphon.app.data.media.MediaRepository
import com.intruphon.app.data.stats.HttpEntry
import com.intruphon.app.data.stats.HttpLog

class IntruphonApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DownloadEngine.init(this)
        // TEMPORARY diagnostic: the exact reason a link could not be read goes to the same log as the HTTP 403 ones.
        MediaRepository.failureSink = { link, reason ->
            HttpLog.add(this, HttpEntry(System.currentTimeMillis(), link, "", "link read", 0, reason))
        }
    }
}
