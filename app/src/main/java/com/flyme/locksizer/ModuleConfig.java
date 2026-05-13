package com.flyme.locksizer;

import android.content.SharedPreferences;
import android.util.Log;

import io.github.libxposed.api.XposedModule;

final class ModuleConfig {
    private static final String TAG = "LockSizer";

    private static volatile SharedPreferences remotePrefs;
    private static volatile SharedPreferences.OnSharedPreferenceChangeListener remotePrefsListener;
    private static volatile int cachedClockAlphaPercent = SettingsStore.DEFAULT_CLOCK_ALPHA_PERCENT;

    private ModuleConfig() {
    }

    static void attachToModule(XposedModule module) {
        if (module == null) {
            return;
        }
        try {
            updateRemotePreferences(module.getRemotePreferences(SettingsStore.PREFS));
        } catch (Throwable t) {
            Log.w(TAG, "Failed to obtain remote preferences from Xposed runtime", t);
        }
    }

    static float getClockAlphaFraction() {
        return SettingsStore.normalizeClockAlphaPercent(cachedClockAlphaPercent) / 100f;
    }

    private static void updateRemotePreferences(SharedPreferences prefs) {
        SharedPreferences previous = remotePrefs;
        SharedPreferences.OnSharedPreferenceChangeListener listener = remotePrefsListener;
        if (previous != null && listener != null) {
            try {
                previous.unregisterOnSharedPreferenceChangeListener(listener);
            } catch (Throwable ignored) {
            }
        }
        remotePrefs = prefs;
        if (prefs == null) {
            cachedClockAlphaPercent = SettingsStore.DEFAULT_CLOCK_ALPHA_PERCENT;
            remotePrefsListener = null;
            return;
        }
        SharedPreferences.OnSharedPreferenceChangeListener newListener = (sharedPreferences, key) -> {
            if (SettingsStore.KEY_CLOCK_ALPHA_PERCENT.equals(key) || key == null) {
                refreshCache(sharedPreferences);
            }
        };
        remotePrefsListener = newListener;
        try {
            prefs.registerOnSharedPreferenceChangeListener(newListener);
        } catch (Throwable ignored) {
        }
        refreshCache(prefs);
    }

    private static void refreshCache(SharedPreferences prefs) {
        cachedClockAlphaPercent = SettingsStore.readClockAlphaPercent(prefs);
    }
}
