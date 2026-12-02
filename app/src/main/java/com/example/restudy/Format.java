package com.example.restudy;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Text formatting shared by the summary, reflection and history screens. */
public final class Format {

    private Format() {}

    /** 1800 seconds -> "30:00". */
    public static String clock(int seconds) {
        return String.format(Locale.getDefault(), "%02d:%02d", seconds / 60, seconds % 60);
    }

    /** 57 seconds -> "57 sec", 1500 seconds -> "25 min" (whole minutes once past one minute). */
    public static String duration(int seconds) {
        if (seconds < 60) return seconds + " sec";
        return (seconds / 60) + " min";
    }

    /** 60 minutes -> "1 hour", 150 minutes -> "2.5 hours". */
    public static String hours(int minutes) {
        if (minutes % 60 == 0) return (minutes / 60) + (minutes == 60 ? " hour" : " hours");
        return String.format(Locale.getDefault(), "%.1f hours", minutes / 60.0);
    }

    /** One decimal, or "–" when there is no value (-1). */
    public static String average(double average) {
        return average < 0 ? "–" : String.format(Locale.getDefault(), "%.1f", average);
    }

    /** Two check-in answers as "2 → 4"; a skipped answer (0) shows as "–". */
    public static String change(int before, int after) {
        return (before > 0 ? String.valueOf(before) : "–") + " → " + (after > 0 ? String.valueOf(after) : "–");
    }

    /** "2026-12-03 14:30:00" -> "Afternoon" (characters 11-12 are the hour). */
    public static String partOfDay(String createdAt) {
        int hour = Integer.parseInt(createdAt.substring(11, 13));
        return SessionActivity.partOfDay(hour);
    }

    /** "2026-12-03 14:30:00" -> "Thu, Dec 3 · 2:30 PM". */
    public static String dateTime(String createdAt) {
        try {
            Date date = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(createdAt);
            return new SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault()).format(date);
        } catch (ParseException e) {
            return createdAt; // shouldn't happen: SQLite always writes this format
        }
    }
}
