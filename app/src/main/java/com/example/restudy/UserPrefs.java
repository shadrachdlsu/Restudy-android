package com.example.restudy;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Small copy of the goals in SharedPreferences, so screens like the session setup can read the
 * lockdown length instantly (and offline) instead of waiting for Firestore.
 * The goal screen and the login screen keep it up to date.
 */
public final class UserPrefs {

    private static final String FILE_NAME = "restudy_prefs";
    private static final String KEY_LOCKDOWN_MINUTES = "lockdown_minutes";
    private static final String KEY_STUDY_HOURS = "daily_study_hours";

    public static final int DEFAULT_LOCKDOWN_MINUTES = 30;
    public static final int DEFAULT_STUDY_HOURS = 4;

    private UserPrefs() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE);
    }

    public static void saveGoals(Context context, int lockdownMinutes, int dailyStudyHours) {
        prefs(context).edit()
                .putInt(KEY_LOCKDOWN_MINUTES, lockdownMinutes)
                .putInt(KEY_STUDY_HOURS, dailyStudyHours)
                .apply(); // apply() saves in the background
    }

    public static int getLockdownMinutes(Context context) {
        return prefs(context).getInt(KEY_LOCKDOWN_MINUTES, DEFAULT_LOCKDOWN_MINUTES);
    }

    public static int getDailyStudyHours(Context context) {
        return prefs(context).getInt(KEY_STUDY_HOURS, DEFAULT_STUDY_HOURS);
    }
}
