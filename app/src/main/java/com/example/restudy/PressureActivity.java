package com.example.restudy;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.GridLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * How did you respond under pressure? (Reflection, proposal: Interference Logging and
 * Break Helpfulness Rating). Shows, for the goal's timeframe:
 * - one circle per day: completed / ended early / no lockdown
 * - how many lockdowns were completed and how many had a "before" check-in
 * - the interruption reasons, most common first
 * - the average mood change for each quick reset, best first
 * - how much to trust these numbers (more sessions = more reliable)
 */
public class PressureActivity extends AppCompatActivity {

    // Database work must not run on the main (UI) thread
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private int days;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pressure);

        days = UserPrefs.getTimeframeDays(this);
        setText(R.id.txtSubtitle, "Each circle is one day of your " + days + "-day timeframe.");

        findViewById(R.id.btnReviewEntries).setOnClickListener(v ->
                startActivity(new Intent(this, HistoryActivity.class)));
        findViewById(R.id.btnBackToStart).setOnClickListener(v -> {
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
        });

        String userId = FirebaseRepo.uid();
        if (userId == null) return;

        executor.execute(() -> {
            DatabaseHelper db = DatabaseHelper.getInstance(this);
            Map<String, Boolean> dayResults = db.getDayResults(userId, days);
            CheckInAverages averages = db.getAverages(userId, days, DatabaseHelper.ALL_DAYS);
            Map<String, Integer> interruptions = db.getInterruptionCounts(userId, days);
            List<BreakStat> breaks = db.getBreakStats(userId, days);

            runOnUiThread(() -> {
                showDays(dayResults);
                showRates(dayResults, averages);
                showInterruptions(interruptions);
                showBreaks(breaks);
                showConfidence(averages.getSessionCount());
            });
        });
    }

    /** Adds one circle per day (oldest first) to the grid, colored by that day's result. */
    private void showDays(Map<String, Boolean> dayResults) {
        GridLayout grid = findViewById(R.id.gridDays);
        grid.removeAllViews();

        int size = dp(34);
        int margin = dp(4);
        // Same date format as SQLite's date(): "2026-12-03"
        SimpleDateFormat sqlDate = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        Calendar day = Calendar.getInstance();
        day.add(Calendar.DAY_OF_YEAR, -(days - 1)); // start at the oldest day of the period

        for (int i = 0; i < days; i++) {
            Boolean completed = dayResults.get(sqlDate.format(day.getTime()));

            int background;
            int textColor;
            if (completed == null) {          // no lockdown that day
                background = R.color.surface_muted;
                textColor = R.color.text_tertiary;
            } else if (completed) {           // at least one lockdown completed
                background = R.color.primary;
                textColor = R.color.white;
            } else {                          // lockdowns that day were all ended early
                background = R.color.burnout_container;
                textColor = R.color.burnout_icon;
            }

            TextView circle = new TextView(this);
            circle.setText(String.valueOf(day.get(Calendar.DAY_OF_MONTH)));
            circle.setGravity(Gravity.CENTER);
            circle.setTextSize(12);
            circle.setTextColor(ContextCompat.getColor(this, textColor));
            circle.setBackgroundResource(R.drawable.bg_circle);
            circle.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, background)));

            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = size;
            params.height = size;
            params.setMargins(margin, margin, margin, margin);
            grid.addView(circle, params);

            day.add(Calendar.DAY_OF_YEAR, 1);
        }
    }

    private void showRates(Map<String, Boolean> dayResults, CheckInAverages averages) {
        int completedDays = 0;
        for (boolean completed : dayResults.values()) {
            if (completed) completedDays++;
        }
        setText(R.id.txtCompletionPct, String.format(Locale.getDefault(),
                "%.1f%% of days with a completed lockdown", completedDays * 100f / days));

        int sessions = averages.getSessionCount();
        if (sessions == 0) {
            setText(R.id.txtLoggingPct, "No lockdowns yet in this period.");
        } else {
            setText(R.id.txtLoggingPct, Math.round(averages.getLoggedCount() * 100f / sessions)
                    + "% of lockdowns had a check-in before");
        }
    }

    /** "Family duty: 2 times" lines, most common first. */
    private void showInterruptions(Map<String, Integer> interruptions) {
        if (interruptions.isEmpty()) {
            setText(R.id.txtInterruptions, "No lockdowns were ended early. Nice.");
            return;
        }
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, Integer> entry : interruptions.entrySet()) {
            if (text.length() > 0) text.append("\n");
            int times = entry.getValue();
            text.append(entry.getKey()).append(": ").append(times).append(times == 1 ? " time" : " times");
        }
        setText(R.id.txtInterruptions, text.toString());
    }

    /** "Breathe: mood +1.5 (2 breaks)" lines, best first (proposal: Break Helpfulness Rating). */
    private void showBreaks(List<BreakStat> breaks) {
        if (breaks.isEmpty()) {
            setText(R.id.txtBreaks, "Answer the mood question before and after a lockdown to see which breaks help.");
            return;
        }
        StringBuilder text = new StringBuilder();
        for (BreakStat stat : breaks) {
            if (text.length() > 0) text.append("\n");
            text.append(String.format(Locale.getDefault(), "%s: mood %+.1f (%d %s)",
                    stat.getResetName(), stat.getAverageMoodChange(), stat.getTimesUsed(),
                    stat.getTimesUsed() == 1 ? "break" : "breaks"));
        }
        setText(R.id.txtBreaks, text.toString());
    }

    /** Fewer sessions = averages can swing a lot, so say how much to trust them. */
    private void showConfidence(int sessions) {
        String text;
        if (sessions < 3) {
            text = "Low · Only " + sessions + (sessions == 1 ? " lockdown" : " lockdowns")
                    + " so far. Treat these numbers as a first clue, not a conclusion.";
        } else if (sessions < 7) {
            text = "Moderate · " + sessions + " lockdowns. Patterns are starting to show.";
        } else {
            text = "Good · " + sessions + " lockdowns. There is enough to compare your patterns.";
        }
        setText(R.id.txtConfidence, text);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void setText(int viewId, String text) {
        ((TextView) findViewById(viewId)).setText(text);
    }
}
