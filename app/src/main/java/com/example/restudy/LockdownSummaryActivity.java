package com.example.restudy;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Lockdown summary (proposal: View Daily Summary + Break Helpfulness Rating).
 * - Opened after the "after" check-in: shows this session (before -> after, the break used)
 *   and today's totals.
 * - Opened from the home screen (no EXTRA_LOCAL_ID): shows only today's totals.
 * All numbers are read from SQLite on a background thread.
 */
public class LockdownSummaryActivity extends AppCompatActivity {

    // Database work must not run on the main (UI) thread
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lockdown_summary);

        long localId = getIntent().getLongExtra(SessionActivity.EXTRA_LOCAL_ID, DatabaseHelper.NO_SESSION);
        String userId = FirebaseRepo.uid();

        // Done -> back to home; CLEAR_TOP closes the session screens so the next session starts fresh
        findViewById(R.id.btnDone).setOnClickListener(v -> {
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
        });
        findViewById(R.id.btnReflection).setOnClickListener(v ->
                startActivity(new Intent(this, ReflectionActivity.class)));

        if (userId == null) return; // not logged in: nothing to show

        // Read from SQLite in the background, then fill the views on the main thread
        executor.execute(() -> {
            DatabaseHelper db = DatabaseHelper.getInstance(this);
            LockdownSession session = (localId == DatabaseHelper.NO_SESSION) ? null : db.getSession(localId);
            DailySummary today = db.getTodaySummary(userId);

            runOnUiThread(() -> {
                showSession(session);
                showToday(today);
            });
        });
    }

    private void showSession(LockdownSession session) {
        TextView txtTitle = findViewById(R.id.txtTitle);
        TextView txtSubtitle = findViewById(R.id.txtSubtitle);

        if (session == null) {
            // Opened from the home screen
            txtTitle.setText("Today's summary");
            txtSubtitle.setText("Your study, recovery and check-ins for today.");
            findViewById(R.id.groupSession).setVisibility(View.GONE);
            findViewById(R.id.btnReflection).setVisibility(View.GONE);
            return;
        }

        String partOfDay = partOfDay(session.getCreatedAt());
        String duration = formatClock(session.getActualSeconds());

        if (session.isCompleted()) {
            txtSubtitle.setText("One recovery block completed after requirements.");
            setText(R.id.txtSessionInfo, duration + " | Completed | " + partOfDay + " session");
        } else {
            txtSubtitle.setText("Ended early: " + session.getInterruptReason() + ".");
            setText(R.id.txtSessionInfo, duration + " of " + session.getPlannedMinutes()
                    + ":00 | Ended early | " + partOfDay + " session");
        }

        setText(R.id.txtStressChange, change(session.getBeforeStress(), session.getAfterStress()));
        setText(R.id.txtMoodChange, change(session.getBeforeMood(), session.getAfterMood()));
        setText(R.id.txtBurnoutChange, change(session.getBeforeBurnout(), session.getAfterBurnout()));
        setText(R.id.txtMessage, buildMessage(session));
        setText(R.id.txtFooter, "Today · " + partOfDay + " · After requirement completion");
    }

    private void showToday(DailySummary today) {
        int lockdowns = today.getSessionCount();
        setText(R.id.txtTodaySessions, lockdowns + (lockdowns == 1 ? " lockdown" : " lockdowns")
                + " · " + today.getCompletedCount() + " completed");
        setText(R.id.txtTodayRecovery, formatDuration(today.getRecoverySeconds()) + " of recovery");

        int goalHours = UserPrefs.getDailyStudyHours(this);
        setText(R.id.txtTodayStudy, formatHours(today.getStudyMinutes()) + " of study · goal "
                + goalHours + (goalHours == 1 ? " hour" : " hours"));

        setText(R.id.txtTodayAverages, "Average after check-in: stress "
                + formatAverage(today.getAverageStress()) + " · mood "
                + formatAverage(today.getAverageMood()) + " · burnout "
                + formatAverage(today.getAverageBurnout()));
    }

    /** Feedback about this break: how mood changed and which quick reset was used. */
    private String buildMessage(LockdownSession session) {
        StringBuilder message = new StringBuilder();

        if (session.isCompleted()) {
            message.append("You paused doomscrolling after finishing work and gave yourself time to recover.");
        } else {
            message.append("You still protected ").append(formatDuration(session.getActualSeconds()))
                    .append(" for recovery. Interruptions happen.");
        }

        // Break helpfulness: compare the mood before and after (only if both were answered)
        if (session.getBeforeMood() > 0 && session.getAfterMood() > 0) {
            int moodChange = session.getAfterMood() - session.getBeforeMood();
            if (moodChange > 0) {
                message.append(" Your mood went up by ").append(moodChange).append(".");
            } else if (moodChange == 0) {
                message.append(" Your mood stayed the same.");
            } else {
                message.append(" Your mood went down by ").append(-moodChange)
                        .append(". Some breaks are harder than others, and that's okay.");
            }
        }

        if (session.getResetUsed() != null) {
            message.append(" Quick reset used: ").append(session.getResetUsed()).append(".");
        }
        return message.toString();
    }

    // ---------------------------------------------------------------- formatting helpers

    private void setText(int viewId, String text) {
        ((TextView) findViewById(viewId)).setText(text);
    }

    /** "2 → 4", or "–" for an answer that was skipped. */
    private static String change(int before, int after) {
        return (before > 0 ? String.valueOf(before) : "–") + " → " + (after > 0 ? String.valueOf(after) : "–");
    }

    /** 1800 seconds -> "30:00". */
    private static String formatClock(int seconds) {
        return String.format(Locale.getDefault(), "%02d:%02d", seconds / 60, seconds % 60);
    }

    /** 57 seconds -> "57 sec", 1500 seconds -> "25 min" (whole minutes once past one minute). */
    private static String formatDuration(int seconds) {
        if (seconds < 60) return seconds + " sec";
        return (seconds / 60) + " min";
    }

    /** 150 minutes -> "2.5 hours". */
    private static String formatHours(int minutes) {
        double hours = minutes / 60.0;
        if (minutes % 60 == 0) return (minutes / 60) + (minutes == 60 ? " hour" : " hours");
        return String.format(Locale.getDefault(), "%.1f hours", hours);
    }

    /** -1 means no answers yet. */
    private static String formatAverage(double average) {
        return average < 0 ? "–" : String.format(Locale.getDefault(), "%.1f", average);
    }

    /** created_at looks like "2026-12-03 14:30:00"; characters 11-12 are the hour. */
    private static String partOfDay(String createdAt) {
        int hour = Integer.parseInt(createdAt.substring(11, 13));
        return SessionActivity.partOfDay(hour);
    }
}
