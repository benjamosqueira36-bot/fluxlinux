package com.termux.x11;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.preference.PreferenceManager;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * NEXUS tablet/PC mode. Tablet: direct touch and a larger desktop scale. PC: touchpad pointer
 * and a normal scale. The guest script nexus_moded.sh reads the mode file and adapts XFCE.
 *
 * Sharp quality draws near the panel's resolution with GTK at 2x; smooth draws a quarter of the
 * pixels with GTK at 1x. Both give the same size on screen.
 */
@SuppressLint("ApplySharedPref")
public final class NexusMode {
    private static final String KEY_MODE = "nexusMode";
    private static final String KEY_EXTERNAL = "nexusExternalInput";
    private static final String KEY_SMOOTH = "nexusSmooth";
    private static final String KEY_CLASSIC = "nexusClassic";
    private static final String KEY_UI_VERSION = "nexusUiVersion";
    private static final int UI_VERSION = 2;

    private NexusMode() {}

    private static SharedPreferences sp(Context c) {
        return PreferenceManager.getDefaultSharedPreferences(c.getApplicationContext());
    }

    public static boolean isTablet(Context c) {
        return !"pc".equals(sp(c).getString(KEY_MODE, "tablet"));
    }

    public static boolean isSmooth(Context c) {
        return sp(c).getBoolean(KEY_SMOOTH, true);
    }

    /** Classic: the plain XFCE panel, without the NEXUS interface. */
    public static boolean isClassic(Context c) {
        return sp(c).getBoolean(KEY_CLASSIC, false);
    }

    /** First run: choose the mode from the connected devices. Later runs: republish the saved mode. */
    static void init(Context c, boolean externalInput) {
        SharedPreferences p = sp(c);
        if (p.getInt(KEY_UI_VERSION, 0) < UI_VERSION) {
            boolean first = !p.contains(KEY_MODE);
            p.edit().putInt(KEY_UI_VERSION, UI_VERSION).putBoolean("fullscreen", true)
                    .putBoolean("hideCutout", true).putBoolean(KEY_EXTERNAL, externalInput).commit();
            set(c, first ? !externalInput : isTablet(c));
        } else if (!onExternalInput(c, externalInput)) {
            publish(c);
        }
    }

    /**
     * Follow a keyboard or mouse being plugged in or removed. Only a change counts, so a mode
     * chosen by hand stays until the next change.
     */
    static boolean onExternalInput(Context c, boolean connected) {
        SharedPreferences p = sp(c);
        if (!p.contains(KEY_MODE) || p.getBoolean(KEY_EXTERNAL, false) == connected)
            return false;
        p.edit().putBoolean(KEY_EXTERNAL, connected).commit();
        if (isTablet(c) != connected)
            return false;
        set(c, !connected);
        return true;
    }

    static void set(Context c, boolean tablet) {
        boolean smooth = isSmooth(c);
        int scale = tablet ? (smooth ? 210 : 105) : (smooth ? 180 : 100);
        sp(c).edit().putString(KEY_MODE, tablet ? "tablet" : "pc")
                .putString("displayResolutionMode", "scaled")
                .putString("displayFilteringMode", "bilinear")
                .putInt("displayScale", scale)
                .putString("touchMode", tablet ? "3" : "1") // 3 = direct touch, 1 = trackpad
                .commit();
        publish(c);
    }

    static void setSmooth(Context c, boolean smooth) {
        sp(c).edit().putBoolean(KEY_SMOOTH, smooth).commit();
        set(c, isTablet(c));
    }

    static void setClassic(Context c, boolean classic) {
        sp(c).edit().putBoolean(KEY_CLASSIC, classic).commit();
        publish(c);
    }

    /** $PREFIX/tmp is the guest's /tmp (proot-distro --shared-tmp). */
    private static void publish(Context c) {
        File dir = new File(c.getFilesDir(), "usr/tmp");
        if (!dir.isDirectory())
            return;
        File file = new File(dir, "nexus-mode");
        String text = (isTablet(c) ? "tablet" : "pc") + (isSmooth(c) ? " smooth" : " sharp")
                + (isClassic(c) ? " classic" : " shell") + "\n";
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            Log.w("NexusMode", "Could not write " + file, e);
        }
        //noinspection ResultOfMethodCallIgnored
        file.setReadable(true, false);
    }
}
