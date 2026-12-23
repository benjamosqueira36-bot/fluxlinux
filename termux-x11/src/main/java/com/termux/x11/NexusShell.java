package com.termux.x11;

import android.widget.FrameLayout;

/** The NEXUS interface drawn over the X11 screen. The app module implements it in Compose. */
public interface NexusShell {
    String IMPLEMENTATION = "com.ivarna.fluxlinux.nexus.NexusShellImpl";

    void attach(MainActivity activity, FrameLayout parent);

    /** Mode, quality or interface choice changed. */
    void onModeChanged();

    void onConnectionChanged(boolean connected);

    /** Returns true when the interface used the Back press. */
    boolean onBack();
}
