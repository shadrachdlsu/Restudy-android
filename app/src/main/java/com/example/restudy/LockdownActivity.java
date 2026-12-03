package com.example.restudy;

import android.content.Intent;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The recovery lockdown: a countdown with quick resets (breathe, water, music).
 * - Timer finishes        -> saved as completed -> check-in after.
 * - "End early" or Back   -> InterruptionActivity asks why. "Save reason" ends the lockdown
 *                            (not completed); "Resume lockdown" comes back and keeps counting.
 */
public class LockdownActivity extends AppCompatActivity {

    // Names saved as the "reset_used" (break type) of the session
    private static final String RESET_BREATHE = "Breathe";
    private static final String RESET_WATER = "Water";
    private static final String RESET_MUSIC = "Music";

    // Database work must not run on the main (UI) thread
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private TextView txtTimer;
    private CountDownTimer timer;

    private long totalMs;      // full lockdown length
    private long msLeft;       // updated every second by the timer
    private String resetUsed;  // last quick reset tapped, null if none
    private boolean ended;     // true once the lockdown is over, so it is only saved once

    // Opens InterruptionActivity and gets the picked reason back (same idea as the
    // ActivityResultLauncher used for adding/editing contacts in the SQLite class activity)
    private final ActivityResultLauncher<Intent> interruptionLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    String reason = result.getData().getStringExtra(InterruptionActivity.EXTRA_REASON);
                    endLockdown(false, reason);
                }
                // Otherwise the user tapped "Resume lockdown": the timer kept running, nothing to do
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lockdown);

        int minutes = getIntent().getIntExtra(SessionActivity.EXTRA_MINUTES,
                UserPrefs.DEFAULT_LOCKDOWN_MINUTES);
        totalMs = minutes * 60 * 1000L;
        msLeft = totalMs;

        txtTimer = findViewById(R.id.txtTimer);
        updateTimerText(totalMs);
        startTimer();

        // Quick resets: remember the last one tapped (used later for "which break helps most")
        findViewById(R.id.btnBreathe).setOnClickListener(v ->
                useReset(RESET_BREATHE, "Breathe in for 4… hold for 4… out for 4."));
        findViewById(R.id.btnWater).setOnClickListener(v ->
                useReset(RESET_WATER, "Grab a glass of water."));
        findViewById(R.id.btnMusic).setOnClickListener(v ->
                useReset(RESET_MUSIC, "Put on a song you like."));

        findViewById(R.id.btnEndEarly).setOnClickListener(v -> askWhyInterrupted());

        // The Back key also counts as ending early, so the reason is still asked
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                askWhyInterrupted();
            }
        });
    }

    private void startTimer() {
        timer = new CountDownTimer(totalMs, 1000) {
            @Override
            public void onTick(long millisLeft) {
                msLeft = millisLeft;
                updateTimerText(millisLeft);
            }

            @Override
            public void onFinish() {
                msLeft = 0;
                updateTimerText(0);
                endLockdown(true, null);
            }
        }.start();
    }

    private void updateTimerText(long ms) {
        long totalSec = (ms + 999) / 1000;
        txtTimer.setText(String.format(Locale.getDefault(), "%02d:%02d",
                totalSec / 60, totalSec % 60));
    }

    private void useReset(String resetName, String message) {
        resetUsed = resetName;
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void askWhyInterrupted() {
        interruptionLauncher.launch(new Intent(this, InterruptionActivity.class));
    }

    /**
     * Saves how the lockdown went, then opens the check-in after.
     *
     * @param completed true if the timer finished, false if it was ended early
     * @param reason    interruption reason, or null if completed
     */
    private void endLockdown(boolean completed, String reason) {
        if (ended) return;
        ended = true;
        if (timer != null) timer.cancel();

        int actualSeconds = (int) ((totalMs - msLeft) / 1000);
        long localId = getIntent().getLongExtra(SessionActivity.EXTRA_LOCAL_ID, DatabaseHelper.NO_SESSION);
        String userId = FirebaseRepo.uid();
        String finalResetUsed = resetUsed;

        // Local copy in SQLite
        if (localId != DatabaseHelper.NO_SESSION) {
            executor.execute(() -> {
                DatabaseHelper db = DatabaseHelper.getInstance(this);
                db.finishLockdown(localId, actualSeconds, completed, finalResetUsed);
                if (reason != null) db.saveInterruption(localId, userId, reason);
            });
        }

        // Backup copy in Firestore
        Map<String, Object> fields = new HashMap<>();
        fields.put("actualSeconds", actualSeconds);
        fields.put("completed", completed);
        fields.put("resetUsed", finalResetUsed);
        fields.put("interruptReason", reason);
        FirebaseRepo.saveSessionFields(getIntent().getStringExtra(CheckInActivity.EXTRA_SESSION_ID), fields);

        Intent intent = new Intent(this, CheckInActivity.class);
        intent.putExtras(getIntent()); // session ids + lockdown length
        intent.putExtra(CheckInActivity.EXTRA_AFTER, true);
        startActivity(intent);
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (timer != null) timer.cancel();
    }
}
