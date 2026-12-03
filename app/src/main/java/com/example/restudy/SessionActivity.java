package com.example.restudy;

import android.content.Intent;
import android.os.Bundle;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.firestore.FieldValue;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Session setup: shows when the lockdown happens and how long it lasts, and asks how long the
 * user worked on the requirement. "Ready to begin" creates the session in SQLite and Firestore.
 */
public class SessionActivity extends AppCompatActivity {

    // Extras passed from screen to screen for the whole session flow
    /** SQLite row id of the session (long). */
    public static final String EXTRA_LOCAL_ID = "extra_local_id";
    /** Lockdown length in minutes (int). */
    public static final String EXTRA_MINUTES = "extra_minutes";

    // Database work must not run on the main (UI) thread
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private int lockdownMinutes;
    private SeekBar seekStudyTime;
    private TextView txtStudyTime;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_session);

        // Lockdown length from the user's goals (saved by GoalActivity)
        lockdownMinutes = UserPrefs.getLockdownMinutes(this);
        ((TextView) findViewById(R.id.txtLockdownLength))
                .setText(lockdownMinutes + " minutes · distracting apps paused");

        // Day and time chips, e.g. "Wednesday" + "Evening"
        String day = new SimpleDateFormat("EEEE", Locale.getDefault()).format(new Date());
        String partOfDay = partOfDay(Calendar.getInstance().get(Calendar.HOUR_OF_DAY));
        ((TextView) findViewById(R.id.chipDay)).setText(day);
        ((TextView) findViewById(R.id.chipTime)).setText(partOfDay);
        ((TextView) findViewById(R.id.txtSessionLabel)).setText("Today · " + partOfDay + " session");

        seekStudyTime = findViewById(R.id.seekStudyTime);
        txtStudyTime = findViewById(R.id.txtStudyTime);
        showStudyTime();
        seekStudyTime.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                showStudyTime();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) { }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) { }
        });

        // Ready -> save the new session, then the check-in before the lockdown
        findViewById(R.id.btnReady).setOnClickListener(v -> startSession());

        // Not yet -> back to home
        findViewById(R.id.btnNotYet).setOnClickListener(v -> finish());
    }

    /** Morning 5-11, Afternoon 12-17, Evening 18-21, Night otherwise. */
    public static String partOfDay(int hour) {
        if (hour >= 5 && hour < 12) return "Morning";
        if (hour >= 12 && hour < 18) return "Afternoon";
        if (hour >= 18 && hour < 22) return "Evening";
        return "Night";
    }

    /** SeekBar step 0 = 30 minutes, each step adds 30 minutes. */
    private int getStudyMinutes() {
        return (seekStudyTime.getProgress() + 1) * 30;
    }

    private void showStudyTime() {
        int minutes = getStudyMinutes();
        int hours = minutes / 60;
        String text;
        if (hours == 0) text = "30 minutes";
        else if (minutes % 60 == 0) text = hours + (hours == 1 ? " hour" : " hours");
        else text = hours + ".5 hours";
        txtStudyTime.setText(text);
    }

    private void startSession() {
        findViewById(R.id.btnReady).setEnabled(false); // no double taps while saving

        String userId = FirebaseRepo.uid();
        String firestoreId = FirebaseRepo.newSessionId();
        int studyMinutes = getStudyMinutes();

        // Backup copy in Firestore (runs in the background by itself)
        Map<String, Object> fields = new HashMap<>();
        fields.put("createdAt", FieldValue.serverTimestamp());
        fields.put("plannedMinutes", lockdownMinutes);
        fields.put("studyMinutes", studyMinutes);
        FirebaseRepo.saveSessionFields(firestoreId, fields);

        // Local copy in SQLite on a background thread; the next screen needs its row id
        executor.execute(() -> {
            long localId = DatabaseHelper.getInstance(this)
                    .createSession(userId, firestoreId, lockdownMinutes, studyMinutes);

            // Screens can only be opened from the main thread
            runOnUiThread(() -> {
                Intent intent = new Intent(this, CheckInActivity.class);
                intent.putExtra(CheckInActivity.EXTRA_SESSION_ID, firestoreId);
                intent.putExtra(EXTRA_LOCAL_ID, localId);
                intent.putExtra(EXTRA_MINUTES, lockdownMinutes);
                startActivity(intent);
                finish();
            });
        });
    }
}
