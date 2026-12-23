package com.frostysys.rnaplugin;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Synchronous SharedPreferences wrapper for the RNA Plugin circuit breaker and recovery state.
 * Uses commit() (never apply()) for crash-loop critical values so state survives immediate kills.
 */
public final class PluginPrefs {

    private static final String PREF_NAME = "rna_plugin_state";
    private static final String KEY_SETUP_COMPLETE = "setup_complete";
    private static final String KEY_LAST_LAUNCH_MS = "last_launch_ms";
    private static final String KEY_RAPID_FAIL_COUNT = "rapid_fail_count";
    private static final String KEY_RECOVERY_LOCK = "recovery_lock";
    private static final String KEY_LAST_APK_VERSION = "last_apk_version";
    private static final String KEY_LAST_APK_NAME = "last_apk_name";
    private static final String KEY_ADB_HOST = "last_adb_host";
    private static final String KEY_ADB_PORT = "last_adb_port";

    public static final long CRASH_BOUNCE_WINDOW_MS = 6000L;
    public static final long HEALTHY_RESET_WINDOW_MS = 15000L;

    private PluginPrefs() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isSetupComplete(Context context) {
        try {
            return prefs(context).getBoolean(KEY_SETUP_COMPLETE, false);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setSetupComplete(Context context, boolean complete) {
        try {
            prefs(context).edit().putBoolean(KEY_SETUP_COMPLETE, complete).commit();
        } catch (Throwable ignored) {
        }
    }

    public static long getLastLaunchMs(Context context) {
        try {
            return prefs(context).getLong(KEY_LAST_LAUNCH_MS, 0L);
        } catch (Throwable t) {
            return 0L;
        }
    }

    public static boolean recordLaunchTimestampSync(Context context, long timestampMs) {
        try {
            return prefs(context).edit()
                    .putLong(KEY_LAST_LAUNCH_MS, timestampMs)
                    .commit();
        } catch (Throwable t) {
            return false;
        }
    }

    public static int getRapidFailCount(Context context) {
        try {
            return prefs(context).getInt(KEY_RAPID_FAIL_COUNT, 0);
        } catch (Throwable t) {
            return 0;
        }
    }

    public static void setRapidFailCountSync(Context context, int count) {
        try {
            prefs(context).edit().putInt(KEY_RAPID_FAIL_COUNT, Math.max(0, count)).commit();
        } catch (Throwable ignored) {
        }
    }

    public static boolean isRecoveryLock(Context context) {
        try {
            return prefs(context).getBoolean(KEY_RECOVERY_LOCK, false);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setRecoveryLockSync(Context context, boolean locked) {
        try {
            prefs(context).edit().putBoolean(KEY_RECOVERY_LOCK, locked).commit();
        } catch (Throwable ignored) {
        }
    }

    public static void clearLaunchStateForExplicitRestoreSync(Context context, long nowMs) {
        try {
            prefs(context).edit()
                    .putBoolean(KEY_RECOVERY_LOCK, false)
                    .putInt(KEY_RAPID_FAIL_COUNT, 0)
                    .putLong(KEY_LAST_LAUNCH_MS, nowMs)
                    .commit();
        } catch (Throwable ignored) {
        }
    }

    public static void saveDownloadedApk(Context context, String version, String fileName) {
        try {
            prefs(context).edit()
                    .putString(KEY_LAST_APK_VERSION, version == null ? "" : version)
                    .putString(KEY_LAST_APK_NAME, fileName == null ? "" : fileName)
                    .commit();
        } catch (Throwable ignored) {
        }
    }

    public static String getDownloadedApkVersion(Context context) {
        try {
            return prefs(context).getString(KEY_LAST_APK_VERSION, "");
        } catch (Throwable t) {
            return "";
        }
    }

    public static String getDownloadedApkName(Context context) {
        try {
            return prefs(context).getString(KEY_LAST_APK_NAME, "");
        } catch (Throwable t) {
            return "";
        }
    }

    public static String getAdbHost(Context context) {
        try {
            return prefs(context).getString(KEY_ADB_HOST, "127.0.0.1");
        } catch (Throwable t) {
            return "127.0.0.1";
        }
    }

    public static int getAdbPort(Context context) {
        try {
            return prefs(context).getInt(KEY_ADB_PORT, 5555);
        } catch (Throwable t) {
            return 5555;
        }
    }

    public static void saveAdbEndpoint(Context context, String host, int port) {
        try {
            prefs(context).edit()
                    .putString(KEY_ADB_HOST, host == null || host.trim().isEmpty() ? "127.0.0.1" : host.trim())
                    .putInt(KEY_ADB_PORT, port > 0 && port <= 65535 ? port : 5555)
                    .commit();
        } catch (Throwable ignored) {
        }
    }
}
