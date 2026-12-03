package com.example.restudy;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Check-in screen, used before AND after the lockdown.
 * Pass EXTRA_AFTER = true to show the "after" version.
 * "Start"/"Done" saves the picked answers to SQLite (DatabaseHelper) and backs them up to
 * Firestore (FirebaseRepo); "Skip check-in" skips saving, even if answers were selected.
 */
public class CheckInActivity extends AppCompatActivity {

    public static final String EXTRA_AFTER = "extra_after";
    /** Firestore id of the current session, created in SessionActivity and passed screen to screen. */
    public static final String EXTRA_SESSION_ID = "extra_session_id";

    // Database work must not run on the main (UI) thread
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private boolean isAfter;
    private String sessionId;
    private long localId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_check_in);

        isAfter = getIntent().getBooleanExtra(EXTRA_AFTER, false);
        sessionId = getIntent().getStringExtra(EXTRA_SESSION_ID);
        localId = getIntent().getLongExtra(SessionActivity.EXTRA_LOCAL_ID, DatabaseHelper.NO_SESSION);
        int minutes = getIntent().getIntExtra(SessionActivity.EXTRA_MINUTES,
                UserPrefs.DEFAULT_LOCKDOWN_MINUTES);

        TextView txtSubtitle = findViewById(R.id.txtSubtitle);
        if (isAfter) {
            ((TextView) findViewById(R.id.txtPhase)).setText("After lockdown");
            ((TextView) findViewById(R.id.txtTitle)).setText("How are you after that?");
            txtSubtitle.setText("A quick check-in after your " + minutes + "-minute recovery block.");
            ((TextView) findViewById(R.id.btnStart)).setText("Done");
        } else {
            txtSubtitle.setText("A quick check-in before your " + minutes + "-minute recovery block.");
        }

        setupScale(R.id.scaleStress);
        setupScale(R.id.scaleMood);
        setupScale(R.id.scaleBurnout);

        // Start/Done -> save the answers, then move on. Saving runs in the background,
        // so we don't wait for it to finish.
        findViewById(R.id.btnStart).setOnClickListener(v -> {
            saveAnswers(selectedValue(R.id.scaleStress),
                    selectedValue(R.id.scaleMood),
                    selectedValue(R.id.scaleBurnout));
            goNext();
        });
        // Skip check-in -> no answers saved, including any selected before skipping
        findViewById(R.id.btnAnswerLater).setOnClickListener(v -> goNext());
    }

    private void saveAnswers(int stress, int mood, int burnout) {
        // Backup copy in Firestore
        FirebaseRepo.saveCheckIn(sessionId, isAfter, stress, mood, burnout);

        // Local copy in SQLite (the summary and reflection screens read from here)
        if (localId != DatabaseHelper.NO_SESSION) {
            executor.execute(() -> DatabaseHelper.getInstance(this)
                    .saveCheckIn(localId, isAfter, stress, mood, burnout));
        }
    }

    // Before -> lockdown, After -> lockdown summary
    private void goNext() {
        Class<?> next = isAfter ? LockdownSummaryActivity.class : LockdownActivity.class;
        Intent intent = new Intent(this, next);
        // Pass the session ids and lockdown length along to the next screen
        intent.putExtras(getIntent());
        startActivity(intent);
        finish();
    }

    /**
     * The scale row layout is: dot, line, dot, line, dot, line, dot, line, dot
     * so the dots are the children at even indexes (0, 2, 4, 6, 8).
     * Tapping a dot selects it and unselects the others; bg_scale_dot handles the colors.
     */
    private void setupScale(int rowId) {
        LinearLayout row = findViewById(rowId);
        for (int i = 0; i < row.getChildCount(); i += 2) {
            row.getChildAt(i).setOnClickListener((View picked) -> {
                for (int j = 0; j < row.getChildCount(); j += 2) {
                    row.getChildAt(j).setSelected(row.getChildAt(j) == picked);
                }
            });
        }
    }

    /**
     * Returns the picked value 1-5 for a scale row, or 0 if no dot is selected.
     * Dots are at child index 0, 2, 4, 6, 8 -> value = index / 2 + 1.
     */
    private int selectedValue(int rowId) {
        LinearLayout row = findViewById(rowId);
        for (int i = 0; i < row.getChildCount(); i += 2) {
            if (row.getChildAt(i).isSelected()) return i / 2 + 1;
        }
        return 0;
    }
}
