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
 * and a normal scale. Each mode remembers the scale the user last chose in it. The guest script
 * nexus_moded.sh reads the mode file and adapts XFCE.
 */
@SuppressLint("ApplySharedPref")
final class NexusMode {
    static final String TABLET = "tablet";
    static final String PC = "pc";

    private static final String KEY_MODE = "nexusMode";
    private static final String KEY_EXTERNAL = "nexusExternalInput";
    private static final String KEY_SCALE = "nexusScale_";

    private NexusMode() {}

    private static SharedPreferences sp(Context c) {
        return PreferenceManager.getDefaultSharedPreferences(c.getApplicationContext());
    }

    static boolean isTablet(Context c) {
        return !PC.equals(sp(c).getString(KEY_MODE, TABLET));
    }

    /** First run: choose the mode from the connected devices. Later runs: republish the saved mode. */
    static void init(Context c, boolean externalInput) {
        if (!sp(c).contains(KEY_MODE)) {
            sp(c).edit().putBoolean(KEY_EXTERNAL, externalInput).commit();
            set(c, !externalInput);
        } else if (!onExternalInput(c, externalInput)) {
            publish(c, isTablet(c));
        }
    }

    /**
     * Follow a keyboard or mouse being plugged in or removed. Only a change counts, so a mode
     * chosen with the button stays until the next change.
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
        SharedPreferences p = sp(c);
        SharedPreferences.Editor e = p.edit();
        if (p.contains(KEY_MODE))
            e.putInt(KEY_SCALE + (isTablet(c) ? TABLET : PC), p.getInt("displayScale", 120));
        String mode = tablet ? TABLET : PC;
        e.putString(KEY_MODE, mode)
                .putString("displayResolutionMode", "scaled")
                .putInt("displayScale", p.getInt(KEY_SCALE + mode, tablet ? 180 : 120))
                .putString("touchMode", tablet ? "3" : "1") // 3 = direct touch, 1 = trackpad
                .commit();
        publish(c, tablet);
    }

    /** $PREFIX/tmp is the guest's /tmp (proot-distro --shared-tmp). */
    private static void publish(Context c, boolean tablet) {
        File dir = new File(c.getFilesDir(), "usr/tmp");
        if (!dir.isDirectory())
            return;
        File file = new File(dir, "nexus-mode");
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(((tablet ? TABLET : PC) + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            Log.w("NexusMode", "Could not write " + file, e);
        }
        //noinspection ResultOfMethodCallIgnored
        file.setReadable(true, false);
    }
}
