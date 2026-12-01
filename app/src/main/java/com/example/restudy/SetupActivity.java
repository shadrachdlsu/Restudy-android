package com.example.restudy;

import android.content.Intent;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.HashMap;
import java.util.Map;

/**
 * Setup 1 of 2 (proposal: "User Setup").
 * Asks for the nickname, the current academic load (1-5) and the weekly routine,
 * saves them to the profile in Firestore, then continues to the goal setup.
 */
public class SetupActivity extends AppCompatActivity {

    // Choices shown in the three dropdowns (Spinners)
    private static final String[] TIMES_OF_DAY = {"Morning", "Afternoon", "Evening", "Night"};
    private static final String[] STRESS_PERIODS = {"Weekdays", "Weekends", "Exam weeks", "All week"};

    // Words shown next to the academic load number (index 0 = load 1)
    private static final String[] LOAD_LABELS = {"Very light", "Light", "Moderate", "Heavy", "Very heavy"};

    private EditText etNickname;
    private SeekBar seekAcademicLoad;
    private TextView txtAcademicLoad;
    private Spinner spinnerStudyTime, spinnerRestTime, spinnerStressPeriod;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_setup);

        etNickname = findViewById(R.id.etNickname);
        seekAcademicLoad = findViewById(R.id.seekAcademicLoad);
        txtAcademicLoad = findViewById(R.id.txtAcademicLoad);
        spinnerStudyTime = findViewById(R.id.spinnerStudyTime);
        spinnerRestTime = findViewById(R.id.spinnerRestTime);
        spinnerStressPeriod = findViewById(R.id.spinnerStressPeriod);

        setupSpinner(spinnerStudyTime, TIMES_OF_DAY);
        setupSpinner(spinnerRestTime, TIMES_OF_DAY);
        setupSpinner(spinnerStressPeriod, STRESS_PERIODS);
        spinnerRestTime.setSelection(2); // default rest time: Evening

        // Update the "3 · Moderate" text whenever the slider moves
        showAcademicLoad();
        seekAcademicLoad.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                showAcademicLoad();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) { }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) { }
        });

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnContinue).setOnClickListener(v -> saveAndContinue());
    }

    /** Fills a Spinner with the given choices using Android's built-in list item layouts. */
    private void setupSpinner(Spinner spinner, String[] choices) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, choices);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
    }

    /** The SeekBar goes 0-4, the user sees 1-5. */
    private int getAcademicLoad() {
        return seekAcademicLoad.getProgress() + 1;
    }

    private void showAcademicLoad() {
        int load = getAcademicLoad();
        txtAcademicLoad.setText(load + " · " + LOAD_LABELS[load - 1]);
    }

    private void saveAndContinue() {
        String nickname = etNickname.getText().toString().trim();
        if (nickname.isEmpty()) {
            Toast.makeText(this, "Please tell us what to call you.", Toast.LENGTH_SHORT).show();
            return;
        }

        Map<String, Object> profile = new HashMap<>();
        profile.put(FirebaseRepo.FIELD_NICKNAME, nickname);
        profile.put(FirebaseRepo.FIELD_ACADEMIC_LOAD, getAcademicLoad());
        profile.put(FirebaseRepo.FIELD_STUDY_TIME, spinnerStudyTime.getSelectedItem().toString());
        profile.put(FirebaseRepo.FIELD_REST_TIME, spinnerRestTime.getSelectedItem().toString());
        profile.put(FirebaseRepo.FIELD_STRESS_PERIOD, spinnerStressPeriod.getSelectedItem().toString());

        // Firestore saves in the background (and queues it if offline), so we move on right away
        FirebaseRepo.saveProfile(profile);

        startActivity(new Intent(this, GoalActivity.class));
    }
}
