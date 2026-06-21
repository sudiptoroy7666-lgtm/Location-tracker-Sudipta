package com.sudiptaroy.locationtracker.util;

import android.content.Context;
import android.content.SharedPreferences;

public class PrefsHelper {

    private static final String PREFS_NAME = "location_tracker_prefs";
    public static final String KEY_INTERVAL_MINUTES = "interval_minutes";
    private static final long DEFAULT_INTERVAL_MINUTES = 5;

    public static SharedPreferences getPrefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static long getIntervalMinutes(Context context) {
        return getPrefs(context).getLong(KEY_INTERVAL_MINUTES, DEFAULT_INTERVAL_MINUTES);
    }

    public static void setIntervalMinutes(Context context, long minutes) {
        getPrefs(context).edit().putLong(KEY_INTERVAL_MINUTES, minutes).apply();
    }
}
