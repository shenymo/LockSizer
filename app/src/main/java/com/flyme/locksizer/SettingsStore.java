package com.flyme.locksizer;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.util.Map;

import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

final class SettingsStore {
    private static final String TAG = "LockSizer";
    static final String PREFS = "lock_sizer";
    static final String KEY_CLOCK_ALPHA_PERCENT = "lockscreen_clock_alpha_percent";
    static final int DEFAULT_CLOCK_ALPHA_PERCENT = 100;

    private static volatile Context appContext;
    private static volatile SharedPreferences remotePrefs;
    private static volatile boolean serviceListenerRegistered;

    private SettingsStore() {
    }

    static SharedPreferences prefs(Context context) {
        Context appContext = context.getApplicationContext() != null
                ? context.getApplicationContext()
                : context;
        Context deviceContext = appContext.isDeviceProtectedStorage()
                ? appContext
                : appContext.createDeviceProtectedStorageContext();
        if (deviceContext != null) {
            if (appContext != deviceContext) {
                try {
                    deviceContext.moveSharedPreferencesFrom(appContext, PREFS);
                } catch (Throwable ignored) {
                }
            }
            return deviceContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        }
        return appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static void prepareRemoteSync(Context context) {
        Context normalized = normalizeContext(context);
        if (normalized == null) {
            return;
        }
        appContext = normalized;
        if (!serviceListenerRegistered) {
            synchronized (SettingsStore.class) {
                if (!serviceListenerRegistered) {
                    XposedServiceHelper.registerListener(new XposedServiceHelper.OnServiceListener() {
                        @Override
                        public void onServiceBind(XposedService service) {
                            try {
                                remotePrefs = service.getRemotePreferences(PREFS);
                            } catch (Throwable t) {
                                remotePrefs = null;
                                Log.w(TAG, "Failed to obtain remote preferences from Xposed service", t);
                            }
                            syncToRemote(appContext);
                        }

                        @Override
                        public void onServiceDied(XposedService service) {
                            remotePrefs = null;
                        }
                    });
                    serviceListenerRegistered = true;
                }
            }
        }
        syncToRemote(normalized);
    }

    static void notifyChanged(Context context) {
        syncToRemote(context);
    }

    static int readClockAlphaPercent(SharedPreferences prefs) {
        return normalizeClockAlphaPercent(
                readInt(prefs, KEY_CLOCK_ALPHA_PERCENT, DEFAULT_CLOCK_ALPHA_PERCENT));
    }

    static int normalizeClockAlphaPercent(int value) {
        return Math.max(0, Math.min(100, value));
    }

    static int readInt(SharedPreferences prefs, String key, int defaultValue) {
        Object raw = getRawValue(prefs, key);
        if (raw == null) {
            return defaultValue;
        }
        if (raw instanceof Number) {
            return ((Number) raw).intValue();
        }
        if (raw instanceof String) {
            try {
                return Integer.parseInt(((String) raw).trim());
            } catch (NumberFormatException ignored) {
                return defaultValue;
            }
        }
        return defaultValue;
    }

    private static Object getRawValue(SharedPreferences prefs, String key) {
        if (prefs == null || key == null) {
            return null;
        }
        Map<String, ?> all = prefs.getAll();
        return all != null ? all.get(key) : null;
    }

    private static void syncToRemote(Context context) {
        Context normalized = normalizeContext(context);
        SharedPreferences remote = remotePrefs;
        if (normalized == null || remote == null) {
            return;
        }
        int localAlpha = readClockAlphaPercent(prefs(normalized));
        if (readClockAlphaPercent(remote) == localAlpha) {
            return;
        }
        try {
            remote.edit().putInt(KEY_CLOCK_ALPHA_PERCENT, localAlpha).apply();
        } catch (Throwable t) {
            Log.w(TAG, "Failed to sync transparency setting to remote preferences", t);
        }
    }

    private static Context normalizeContext(Context context) {
        if (context == null) {
            return null;
        }
        Context app = context.getApplicationContext();
        return app != null ? app : context;
    }
}
