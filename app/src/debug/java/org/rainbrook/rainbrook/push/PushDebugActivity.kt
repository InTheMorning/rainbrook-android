package org.rainbrook.rainbrook.push

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.RainbrookApplication
import uniffi.musicindex_ffi.MediumGroup

class PushDebugActivity : ComponentActivity() {
    private val permission = PushPermission(this)
    private val shownBell = MutableStateFlow<String?>(null)
    private val app get() = application as RainbrookApplication

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shownBell.value = intent.getStringExtra("bell")
        val padding = (16 * resources.displayMetrics.density).toInt()
        val text = TextView(this).apply {
            setPadding(padding, padding, padding, padding)
            textSize = 18f
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        val scroll = ScrollView(this).apply { addView(text) }
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.updatePadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        setContentView(scroll)
        lifecycleScope.launch {
            combine(app.push.state, shownBell, ::Pair).collect { (state, bell) ->
                val bellText = if (bell == null) "" else getString(R.string.push_debug_bell, word(app.push.bell(bell)))
                text.text = getString(R.string.push_debug_state, word(state.view.stationsOn),
                    word(state.view.artistsOn), state.view.notifiedFeeds.size, state.registration.name,
                    state.leftOut.toLong(), state.isAllowed.toString(), state.hasPushService.toString(), bellText)
            }
        }
        if (savedInstanceState == null) applyCommand(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyCommand(intent)
    }

    private fun applyCommand(extra: Intent) {
        val bell = extra.getStringExtra("bell")
        shownBell.value = bell
        lifecycleScope.launch {
            app.push.awaitOpen()
            if (extra.getBooleanExtra("pick", false)) {
                app.pushServices.pick(this@PushDebugActivity) { app.push.servicesChanged() }
                return@launch
            }
            if (!extra.hasExtra("on") || (bell == null && !extra.hasExtra("stations") && !extra.hasExtra("artists"))) {
                return@launch
            }
            val on = extra.getBooleanExtra("on", false)
            val change: suspend () -> Unit = {
                val group = when (extra.getStringExtra("group")) {
                    "music" -> MediumGroup.MUSIC
                    "podcast" -> MediumGroup.PODCAST
                    else -> null
                }
                if (bell != null && group != null) app.push.setBell(bell, on, group, extra.getStringExtra("title").orEmpty())
                if (extra.getBooleanExtra("stations", false)) app.push.setStations(on)
                if (extra.getBooleanExtra("artists", false)) app.push.setArtists(on)
            }
            if (!on) change()
            else if (app.pushServices.available()) permission.ask { allowed ->
                if (allowed) app.pushServices.choose(this@PushDebugActivity) { chosen ->
                    app.push.servicesChanged()
                    if (chosen) lifecycleScope.launch { change() }
                }
            }
        }
    }

    private fun word(on: Boolean?): String = getString(when (on) {
        true -> R.string.push_debug_on
        false -> R.string.push_debug_off
        null -> R.string.push_debug_unknown
    })
}
