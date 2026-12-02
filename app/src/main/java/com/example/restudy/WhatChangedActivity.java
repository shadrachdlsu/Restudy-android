package com.example.restudy;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * What changed? Average stress, mood and burnout before vs after lockdowns, split into
 * weekdays and weekends, over the goal's timeframe. Values are read from SQLite.
 */
public class WhatChangedActivity extends AppCompatActivity {

    private static final float MAX_BAR_DP = 140f; // bar height for a value of 5.0

    // Same order as CheckInAverages.toChartValues(): stress before/after, mood before/after,
    // burnout before/after
    private static final int[] BAR_IDS = {
            R.id.barStressBefore, R.id.barStressAfter,
            R.id.barMoodBefore, R.id.barMoodAfter,
            R.id.barBurnoutBefore, R.id.barBurnoutAfter};
    private static final int[] VALUE_IDS = {
            R.id.valStressBefore, R.id.valStressAfter,
            R.id.valMoodBefore, R.id.valMoodAfter,
            R.id.valBurnoutBefore, R.id.valBurnoutAfter};

    // Database work must not run on the main (UI) thread
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private View tabWeekdays, tabWeekends;
    private CheckInAverages weekdays, weekends; // null until loaded

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_what_changed);

        tabWeekdays = findViewById(R.id.tabWeekdays);
        tabWeekends = findViewById(R.id.tabWeekends);
        tabWeekdays.setOnClickListener(v -> showTab(true));
        tabWeekends.setOnClickListener(v -> showTab(false));

        // "See when these changes happened" -> day-by-day view
        findViewById(R.id.btnTimeline).setOnClickListener(v ->
                startActivity(new Intent(this, PressureActivity.class)));

        // Back to home; CLEAR_TOP closes the reflection screens so the cycle starts fresh
        findViewById(R.id.btnBackToStart).setOnClickListener(v -> {
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
        });

        String userId = FirebaseRepo.uid();
        if (userId == null) return;
        int days = UserPrefs.getTimeframeDays(this);

        executor.execute(() -> {
            DatabaseHelper db = DatabaseHelper.getInstance(this);
            CheckInAverages weekdayAverages = db.getAverages(userId, days, DatabaseHelper.WEEKDAYS);
            CheckInAverages weekendAverages = db.getAverages(userId, days, DatabaseHelper.WEEKENDS);

            runOnUiThread(() -> {
                weekdays = weekdayAverages;
                weekends = weekendAverages;
                showTab(true);
            });
        });
    }

    // bg_segment / segment_text handle the selected-tab colors
    private void showTab(boolean showWeekdays) {
        tabWeekdays.setSelected(showWeekdays);
        tabWeekends.setSelected(!showWeekdays);

        CheckInAverages averages = showWeekdays ? weekdays : weekends;
        if (averages == null) return; // still loading

        double[] values = averages.toChartValues();
        float density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < values.length; i++) {
            // No data (-1) -> a flat bar and "–"
            float value = (float) Math.max(values[i], 0);
            View bar = findViewById(BAR_IDS[i]);
            ViewGroup.LayoutParams lp = bar.getLayoutParams();
            lp.height = Math.max(Math.round(value / 5f * MAX_BAR_DP * density), Math.round(2 * density));
            bar.setLayoutParams(lp);

            ((TextView) findViewById(VALUE_IDS[i])).setText(Format.average(values[i]));
        }

        ((TextView) findViewById(R.id.txtInsight))
                .setText(buildInsight(averages, showWeekdays ? "weekdays" : "weekends"));
    }

    /** "On weekdays, stress moved lower by 0.7 and mood moved higher by 0.5." */
    private String buildInsight(CheckInAverages averages, String dayType) {
        if (averages.getSessionCount() == 0) {
            return "No lockdowns on " + dayType + " yet in this period.";
        }
        String stress = describe("stress", averages.getBeforeStress(), averages.getAfterStress());
        String mood = describe("mood", averages.getBeforeMood(), averages.getAfterMood());
        String burnout = describe("burnout", averages.getBeforeBurnout(), averages.getAfterBurnout());
        return "On " + dayType + ", " + stress + ", " + mood + " and " + burnout + ".";
    }

    /** "stress moved lower by 0.7", "mood stayed the same" or "burnout has no answers yet". */
    private static String describe(String name, double before, double after) {
        if (before < 0 || after < 0) return name + " has no answers yet";
        double change = after - before;
        if (Math.abs(change) < 0.05) return name + " stayed the same";
        return String.format(Locale.getDefault(), "%s moved %s by %.1f",
                name, change > 0 ? "higher" : "lower", Math.abs(change));
    }
}
