package com.example.restudy;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Reflection (proposal: Reflection). Looks back over the goal's timeframe (3, 7 or 14 days):
 * - average stress, mood and burnout AFTER lockdowns, compared with BEFORE them
 * - how many days had a completed lockdown
 * - a short insight sentence built from those numbers
 * Everything is read from SQLite on a background thread.
 */
public class ReflectionActivity extends AppCompatActivity {

    // Database work must not run on the main (UI) thread
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private int days;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_reflection);

        days = UserPrefs.getTimeframeDays(this);
        setText(R.id.txtTitle, "Your " + days + "-day check-in");
        setText(R.id.txtSubtitle, "Here's what your last " + days + " days are showing.");

        findViewById(R.id.btnExplore).setOnClickListener(v ->
                startActivity(new Intent(this, WhatChangedActivity.class)));
        findViewById(R.id.btnReviewEntries).setOnClickListener(v ->
                startActivity(new Intent(this, HistoryActivity.class)));

        String userId = FirebaseRepo.uid();
        if (userId == null) return;

        executor.execute(() -> {
            DatabaseHelper db = DatabaseHelper.getInstance(this);
            CheckInAverages averages = db.getAverages(userId, days, DatabaseHelper.ALL_DAYS);
            Map<String, Boolean> dayResults = db.getDayResults(userId, days);

            runOnUiThread(() -> showReflection(averages, dayResults));
        });
    }

    private void showReflection(CheckInAverages averages, Map<String, Boolean> dayResults) {
        // For stress and burnout lower is better; for mood higher is better
        showMetric("Stress", averages.getBeforeStress(), averages.getAfterStress(), false,
                R.id.txtStressValue, R.id.txtStressDelta, R.id.icStressTrend);
        showMetric("Mood", averages.getBeforeMood(), averages.getAfterMood(), true,
                R.id.txtMoodValue, R.id.txtMoodDelta, R.id.icMoodTrend);
        showMetric("Burnout", averages.getBeforeBurnout(), averages.getAfterBurnout(), false,
                R.id.txtBurnoutValue, R.id.txtBurnoutDelta, R.id.icBurnoutTrend);

        // Completion: days with at least one completed lockdown
        int completedDays = 0;
        for (boolean completed : dayResults.values()) {
            if (completed) completedDays++;
        }
        int percent = Math.round(completedDays * 100f / days);
        setText(R.id.txtCompletion, completedDays + " of " + days + " days with a completed lockdown");
        setText(R.id.txtCompletionPct, percent + "%");
        ProgressBar progressDays = findViewById(R.id.progressDays);
        progressDays.setMax(days);
        progressDays.setProgress(completedDays);

        setText(R.id.txtInsight, buildInsight(averages, dayResults.size() - completedDays));
    }

    /**
     * Fills one metric card: "Stress · 3.0", "Lower than 3.7 before" and a trend arrow
     * (green when it got better, brown when it got worse).
     */
    private void showMetric(String name, double before, double after, boolean higherIsBetter,
                            int valueId, int deltaId, int trendId) {
        setText(valueId, name + " · " + Format.average(after));
        ImageView trend = findViewById(trendId);

        if (before < 0 || after < 0) {
            setText(deltaId, "Not enough check-ins yet");
            trend.setVisibility(View.INVISIBLE);
            return;
        }

        trend.setVisibility(View.VISIBLE);
        if (Math.abs(after - before) < 0.05) {
            setText(deltaId, "Same as before (" + Format.average(before) + ")");
            trend.setVisibility(View.INVISIBLE);
            return;
        }

        boolean wentUp = after > before;
        setText(deltaId, (wentUp ? "Higher" : "Lower") + " than " + Format.average(before) + " before");
        trend.setImageResource(wentUp ? R.drawable.ic_trend_up : R.drawable.ic_trend_down);

        boolean improved = (wentUp == higherIsBetter);
        int color = ContextCompat.getColor(this, improved ? R.color.positive : R.color.burnout_icon);
        int background = ContextCompat.getColor(this, improved ? R.color.positive_container : R.color.burnout_container);
        trend.setImageTintList(ColorStateList.valueOf(color));
        trend.setBackgroundTintList(ColorStateList.valueOf(background));
        trend.setContentDescription(improved ? "Improved" : "Got worse");
    }

    /** One or two plain sentences that explain the numbers above. */
    private String buildInsight(CheckInAverages averages, int interruptedDays) {
        if (averages.getSessionCount() == 0) {
            return "Finish a lockdown with both check-ins to start seeing your patterns here.";
        }

        StringBuilder insight = new StringBuilder();
        double moodChange = averages.getAfterMood() - averages.getBeforeMood();
        double stressChange = averages.getAfterStress() - averages.getBeforeStress();

        if (averages.getBeforeMood() < 0 || averages.getAfterMood() < 0) {
            insight.append("Answer both check-ins to see how your breaks change your mood.");
        } else if (moodChange > 0 && stressChange < 0) {
            insight.append("Your mood improved while stress moved lower after your breaks.");
        } else if (moodChange > 0) {
            insight.append(String.format(Locale.getDefault(),
                    "Your mood was %.1f higher after your breaks on average.", moodChange));
        } else {
            insight.append("Your breaks haven't lifted your mood yet. Try a different quick reset next time.");
        }

        if (interruptedDays > 0) {
            insight.append(" ").append(interruptedDays)
                    .append(interruptedDays == 1 ? " day was" : " days were")
                    .append(" interrupted, so read those days carefully.");
        }
        return insight.toString();
    }

    private void setText(int viewId, String text) {
        ((TextView) findViewById(viewId)).setText(text);
    }
}
