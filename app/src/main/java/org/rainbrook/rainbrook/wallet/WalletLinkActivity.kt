package org.rainbrook.rainbrook.wallet

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import org.rainbrook.rainbrook.MainActivity
import org.rainbrook.rainbrook.RainbrookApplication

/**
 * Receives a connection link, gives it to the app in memory and closes.
 *
 * Android keeps the start intent of a task in its own records. The link has the wallet secret, so it must not start
 * [MainActivity] (ADR 0011 R-WALLET-2 item 2).
 */
class WalletLinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent.dataString?.let { (application as RainbrookApplication).walletLink.value = it }
        startActivity(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }
}
