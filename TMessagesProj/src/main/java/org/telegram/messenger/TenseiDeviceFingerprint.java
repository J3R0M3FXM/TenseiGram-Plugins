package org.telegram.messenger;

import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Build;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Local, opt-in Telegram device metadata profile. Values are applied when a
 * ConnectionsManager instance is created, so changing them takes effect on the
 * next Telegram connection or app restart.
 */
public final class TenseiDeviceFingerprint {
    private static final String PREFS = "tensei_device_fingerprint";
    private static final String ENABLED = "enabled";
    private static final String DEVICE = "device_model";
    private static final String SYSTEM = "system_version";
    private static final String APP = "app_version";

    public static final class Profile {
        public final String deviceModel;
        public final String systemVersion;
        public final String appVersion;

        public Profile(String deviceModel, String systemVersion, String appVersion) {
            this.deviceModel = clean(deviceModel, "Android");
            this.systemVersion = clean(systemVersion, "SDK " + Build.VERSION.SDK_INT);
            this.appVersion = clean(appVersion, "App version unknown");
        }

        private static String clean(String value, String fallback) {
            String trimmed = value == null ? "" : value.trim();
            return trimmed.length() == 0 ? fallback : trimmed;
        }

        public String summary() {
            return deviceModel + " · " + systemVersion + " · " + appVersion;
        }
    }

    private static final List<Profile> PRESETS = Collections.unmodifiableList(Arrays.asList(
            new Profile("Samsung SM-S928B", "Android 14", "Telegram Android 11.9.1"),
            new Profile("Google Pixel 8", "Android 14", "Telegram Android 11.9.1"),
            new Profile("Xiaomi 14", "Android 14", "Telegram Android 11.9.1"),
            new Profile("OnePlus 12", "Android 14", "Telegram Android 11.9.1")
    ));

    private static SharedPreferences prefs() {
        if (ApplicationLoader.applicationContext == null) {
            return null;
        }
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, 0);
    }

    public static List<Profile> presets() {
        return PRESETS;
    }

    public static Profile realProfile() {
        String device = Build.MANUFACTURER + " " + Build.MODEL;
        String system = "SDK " + Build.VERSION.SDK_INT;
        String app = "App version unknown";
        try {
            PackageInfo info = ApplicationLoader.applicationContext.getPackageManager()
                    .getPackageInfo(ApplicationLoader.applicationContext.getPackageName(), 0);
            app = info.versionName + " (" + info.versionCode + ")";
            if (BuildVars.DEBUG_PRIVATE_VERSION) {
                app += " pbeta";
            } else if (BuildVars.DEBUG_VERSION) {
                app += " beta";
            }
        } catch (Throwable ignore) {
        }
        return new Profile(device, system, app);
    }

    public static boolean isEnabled() {
        SharedPreferences prefs = prefs();
        return prefs != null && prefs.getBoolean(ENABLED, false);
    }

    public static void setEnabled(boolean enabled) {
        SharedPreferences prefs = prefs();
        if (prefs != null) {
            prefs.edit().putBoolean(ENABLED, enabled).apply();
        }
    }

    public static Profile getProfile() {
        if (!isEnabled()) {
            return realProfile();
        }
        SharedPreferences prefs = prefs();
        return prefs == null ? realProfile() : new Profile(prefs.getString(DEVICE, ""), prefs.getString(SYSTEM, ""),
                prefs.getString(APP, ""));
    }

    public static void setPreset(Profile profile) {
        if (profile == null) {
            return;
        }
        SharedPreferences prefs = prefs();
        if (prefs == null) {
            return;
        }
        prefs.edit().putString(DEVICE, profile.deviceModel)
                .putString(SYSTEM, profile.systemVersion)
                .putString(APP, profile.appVersion)
                .putBoolean(ENABLED, true)
                .apply();
    }

    public static void setCustom(String deviceModel, String systemVersion, String appVersion) {
        SharedPreferences prefs = prefs();
        if (prefs == null) {
            return;
        }
        prefs.edit().putString(DEVICE, deviceModel == null ? "" : deviceModel.trim())
                .putString(SYSTEM, systemVersion == null ? "" : systemVersion.trim())
                .putString(APP, appVersion == null ? "" : appVersion.trim())
                .putBoolean(ENABLED, true)
                .apply();
    }

    public static void restoreOriginal() {
        SharedPreferences prefs = prefs();
        if (prefs != null) {
            prefs.edit().putBoolean(ENABLED, false).remove(DEVICE).remove(SYSTEM).remove(APP).apply();
        }
    }

    private TenseiDeviceFingerprint() {
    }
}
