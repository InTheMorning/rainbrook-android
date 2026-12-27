package org.rainbrook.rainbrook.push

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import org.rainbrook.rainbrook.MainActivity
import org.rainbrook.rainbrook.RainbrookApplication

class LivePushActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val feed = intent.getStringExtra(FEED)
        if (savedInstanceState == null && !feed.isNullOrEmpty()) {
            val app = application as RainbrookApplication
            app.livePushTap.value = LivePushPage(feed, intent.getStringExtra(TITLE).orEmpty())
            startActivity(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
        finish()
    }

    internal companion object {
        private const val FEED = "org.rainbrook.rainbrook.LIVE_PUSH_FEED"
        private const val TITLE = "org.rainbrook.rainbrook.LIVE_PUSH_TITLE"

        fun intent(context: Context, feed: String, title: String) = Intent(context, LivePushActivity::class.java)
            .setData(Uri.Builder().scheme("rainbrook").authority("live").appendPath(feed).build())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(FEED, feed)
            .putExtra(TITLE, title)
    }
}
