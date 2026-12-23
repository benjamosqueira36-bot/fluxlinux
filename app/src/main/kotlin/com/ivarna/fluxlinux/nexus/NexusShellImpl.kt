package com.ivarna.fluxlinux.nexus

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.Keep
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.lifecycleScope
import com.termux.x11.MainActivity
import com.termux.x11.NexusMode
import com.termux.x11.NexusShell

/** Created by name from the X11 activity, which lives in another module. */
@Keep
class NexusShellImpl : NexusShell {
    private lateinit var model: NexusModel

    override fun attach(activity: MainActivity, parent: FrameLayout) {
        model = NexusModel(activity, activity.lifecycleScope)
        val view = ComposeView(activity)
        view.setContent { NexusScreen(model) }
        parent.addView(
            view,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        model.start()
    }

    override fun onModeChanged() {
        val a = model.activity
        val tablet = NexusMode.isTablet(a)
        if (tablet != model.tablet) {
            model.split = null
            model.launcher = false
            model.home = tablet && model.windows.isEmpty()
            model.tablet = tablet
        }
        model.smooth = NexusMode.isSmooth(a)
        model.classic = NexusMode.isClassic(a)
    }

    override fun onConnectionChanged(connected: Boolean) {
        model.connected = connected
    }

    override fun onBack(): Boolean {
        when {
            model.panel != Panel.None -> model.panel = Panel.None
            model.launcher -> model.launcher = false
            model.fullscreen -> model.fullscreen = false
            model.tablet && !model.home -> model.home = true
            // Leaving is a button in the quick panel, so a Back gesture never closes the desktop.
        }
        return true
    }
}
