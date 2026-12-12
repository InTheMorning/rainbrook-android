package org.rainbrook.rainbrook

import android.app.Application
import org.rainbrook.rainbrook.download.DownloadCenter

class RainbrookApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DownloadCenter.get(this)
    }
}
