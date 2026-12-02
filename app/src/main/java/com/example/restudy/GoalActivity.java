package com.example.restudy;

import android.os.Bundle;
import android.widget.CheckBox;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Setup 2 of 2 (proposal: "Onboarding / Goal Setup") and also "Goal Adjustment".
 *
 * - Opened from SetupActivity: the user picks their goals, then the setup is marked as done
 *   and the home screen opens.
 * - Opened from the home screen with EXTRA_ADJUST = true: the saved goals are loaded into the
 *   form, and saving just updates them and goes back.
 */
public class GoalActivity extends AppCompatActivity {

    /** Pass true to open this screen in "adjust my goals" mode. */
    public static final String EXTRA_ADJUST = "extra_adjust";

    // Each RadioButton id is paired with the number saved to Firestore (same position in both arrays)
    private static final int[] TIMEFRAME_IDS = {R.id.rbDays3, R.id.rbWeek1, R.id.rbWeeks2};
    private static final int[] TIMEFRAME_DAYS = {3, 7, 14};
    private static final int[] LOCKDOWN_IDS = {R.id.rbMinutes15, R.id.rbMinutes30, R.id.rbMinutes45};
    private static final int[] LOCKDOWN_MINUTES = {15, 30, 45};

    private static final int[] CONCERN_IDS = {R.id.cbStress, R.id.cbMood, R.id.cbBurnout,
            R.id.cbProcrastination, R.id.cbDoomscrolling, R.id.cbRecovery};

    private boolean isAdjusting;

    private RadioGroup groupFocusGoal, groupTimeframe, groupLockdown;
    private SeekBar seekStudyHours;
    private TextView txtStudyHours;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_goal);

        groupFocusGoal = findViewById(R.id.groupFocusGoal);
        groupTimeframe = findViewById(R.id.groupTimeframe);
        groupLockdown = findViewById(R.id.groupLockdown);
        seekStudyHours = findViewById(R.id.seekStudyHours);
        txtStudyHours = findViewById(R.id.txtStudyHours);

        // Show "4 hours a day" under the slider and keep it updated
        showStudyHours();
        seekStudyHours.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                showStudyHours();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) { }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) { }
        });

        isAdjusting = getIntent().getBooleanExtra(EXTRA_ADJUST, false);
        if (isAdjusting) {
            ((TextView) findViewById(R.id.txtStep)).setText("Goal adjustment");
            ((TextView) findViewById(R.id.txtTitle)).setText("Adjust your goals");
            ((TextView) findViewById(R.id.txtSubtitle))
                    .setText("Goals can change when your workload or stress changes. That's okay.");
            ((TextView) findViewById(R.id.btnSave)).setText("Save changes");
            loadSavedGoals();
        }

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnSave).setOnClickListener(v -> saveGoals());
    }

    /** The SeekBar goes 0-11, the user sees 1-12 hours. */
    private int getStudyHours() {
        return seekStudyHours.getProgress() + 1;
    }

    private void showStudyHours() {
        int hours = getStudyHours();
        txtStudyHours.setText(hours + (hours == 1 ? " hour a day" : " hours a day"));
    }

    /** Adjust mode: reads the profile from Firestore and selects the saved answers. */
    private void loadSavedGoals() {
        DocumentReference profile = FirebaseRepo.userDoc();
        if (profile == null) return;

        profile.get().addOnSuccessListener(this::fillForm)
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Couldn't load your goals.", Toast.LENGTH_SHORT).show());
    }

    private void fillForm(DocumentSnapshot snapshot) {
        // Concerns: tick every checkbox whose text was saved in the list
        Object savedConcerns = snapshot.get(FirebaseRepo.FIELD_CONCERNS);
        if (savedConcerns instanceof List) {
            List<?> concerns = (List<?>) savedConcerns;
            for (int id : CONCERN_IDS) {
                CheckBox checkBox = findViewById(id);
                checkBox.setChecked(concerns.contains(checkBox.getText().toString()));
            }
        }

        // Main goal: select the RadioButton whose text matches the saved goal
        String focusGoal = snapshot.getString(FirebaseRepo.FIELD_FOCUS_GOAL);
        for (int i = 0; i < groupFocusGoal.getChildCount(); i++) {
            RadioButton option = (RadioButton) groupFocusGoal.getChildAt(i);
            if (option.getText().toString().equals(focusGoal)) option.setChecked(true);
        }

        // Numbers come back from Firestore as Long
        Long days = snapshot.getLong(FirebaseRepo.FIELD_TIMEFRAME_DAYS);
        if (days != null) checkMatching(groupTimeframe, TIMEFRAME_IDS, TIMEFRAME_DAYS, days.intValue());

        Long minutes = snapshot.getLong(FirebaseRepo.FIELD_LOCKDOWN_MINUTES);
        if (minutes != null) checkMatching(groupLockdown, LOCKDOWN_IDS, LOCKDOWN_MINUTES, minutes.intValue());

        Long hours = snapshot.getLong(FirebaseRepo.FIELD_STUDY_HOURS);
        if (hours != null) seekStudyHours.setProgress(hours.intValue() - 1);
    }

    /** Checks the RadioButton paired with the given value. */
    private void checkMatching(RadioGroup group, int[] ids, int[] values, int value) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == value) group.check(ids[i]);
        }
    }

    /** Returns the number paired with the checked RadioButton. */
    private int checkedValue(RadioGroup group, int[] ids, int[] values) {
        int checkedId = group.getCheckedRadioButtonId();
        for (int i = 0; i < ids.length; i++) {
            if (ids[i] == checkedId) return values[i];
        }
        return values[1]; // nothing checked (shouldn't happen): use the middle option
    }

    private void saveGoals() {
        // Collect the text of every ticked concern
        List<String> concerns = new ArrayList<>();
        for (int id : CONCERN_IDS) {
            CheckBox checkBox = findViewById(id);
            if (checkBox.isChecked()) concerns.add(checkBox.getText().toString());
        }
        if (concerns.isEmpty()) {
            Toast.makeText(this, "Pick at least one area you'd like help with.", Toast.LENGTH_SHORT).show();
            return;
        }

        RadioButton focusGoal = findViewById(groupFocusGoal.getCheckedRadioButtonId());

        Map<String, Object> goals = new HashMap<>();
        goals.put(FirebaseRepo.FIELD_CONCERNS, concerns);
        goals.put(FirebaseRepo.FIELD_FOCUS_GOAL, focusGoal.getText().toString());
        goals.put(FirebaseRepo.FIELD_TIMEFRAME_DAYS, checkedValue(groupTimeframe, TIMEFRAME_IDS, TIMEFRAME_DAYS));
        goals.put(FirebaseRepo.FIELD_LOCKDOWN_MINUTES, checkedValue(groupLockdown, LOCKDOWN_IDS, LOCKDOWN_MINUTES));
        goals.put(FirebaseRepo.FIELD_STUDY_HOURS, getStudyHours());
        goals.put(FirebaseRepo.FIELD_SETUP_DONE, true);

        // Saves in the background (queued if offline), so we don't wait for it
        FirebaseRepo.saveProfile(goals);
        // Local copy so other screens can read the goals right away
        UserPrefs.saveGoals(this,
                checkedValue(groupLockdown, LOCKDOWN_IDS, LOCKDOWN_MINUTES), getStudyHours(),
                checkedValue(groupTimeframe, TIMEFRAME_IDS, TIMEFRAME_DAYS));

        if (isAdjusting) {
            Toast.makeText(this, "Goals updated.", Toast.LENGTH_SHORT).show();
            finish(); // back to the home screen
        } else {
            // Setup finished: open home as the only screen, so Back can't return to setup
            Navigation.startFresh(this, MainActivity.class);
        }
    }
}
