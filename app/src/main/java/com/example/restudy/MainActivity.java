package com.example.restudy;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.firebase.firestore.DocumentReference;

public class MainActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        // Everything in the app is saved under the logged-in user, so nobody logged in -> login screen
        if (FirebaseRepo.uid() == null) {
            Navigation.startFresh(this, LoginActivity.class);
            return;
        }

        // Add the system bar insets on top of the padding set in the XML (keeps the 28dp side margins)
        View root = findViewById(R.id.main);
        int padStart = root.getPaddingStart();
        int padTop = root.getPaddingTop();
        int padEnd = root.getPaddingEnd();
        int padBottom = root.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPaddingRelative(padStart + systemBars.left, padTop + systemBars.top,
                    padEnd + systemBars.right, padBottom + systemBars.bottom);
            return insets;
        });

        // Start -> session setup screen
        findViewById(R.id.btnStart).setOnClickListener(v ->
                startActivity(new Intent(this, SessionActivity.class)));

        // Today's totals (proposal: View Daily Summary)
        findViewById(R.id.btnTodaySummary).setOnClickListener(v ->
                startActivity(new Intent(this, LockdownSummaryActivity.class)));

        // Reflection over the goal's timeframe (proposal: Reflection)
        findViewById(R.id.btnReflection).setOnClickListener(v ->
                startActivity(new Intent(this, ReflectionActivity.class)));

        // Goals -> the goal screen in "adjust" mode (proposal: Goal Adjustment)
        findViewById(R.id.btnAdjustGoals).setOnClickListener(v -> {
            Intent intent = new Intent(this, GoalActivity.class);
            intent.putExtra(GoalActivity.EXTRA_ADJUST, true);
            startActivity(intent);
        });

        // Past entries (proposal: Activity history)
        findViewById(R.id.btnEntries).setOnClickListener(v ->
                startActivity(new Intent(this, HistoryActivity.class)));

        // Profile: nickname, email and log out
        findViewById(R.id.btnProfile).setOnClickListener(v ->
                startActivity(new Intent(this, ProfileActivity.class)));

    }

    @Override
    protected void onResume() {
        super.onResume();
        // Refreshed here because the lockdown length can change on the goal screen
        TextView txtPrompt = findViewById(R.id.txtPrompt);
        txtPrompt.setText("Protect your recovery for " + UserPrefs.getLockdownMinutes(this) + " minutes.");
        // Also refreshed here so a nickname changed on the profile screen shows right away
        showGreeting();
    }

    /** Reads the nickname from the profile (users/{uid}) and shows "Hi, <nickname>!". */
    private void showGreeting() {
        DocumentReference profile = FirebaseRepo.userDoc();
        if (profile == null) return;

        TextView txtGreeting = findViewById(R.id.txtGreeting);
        profile.get().addOnSuccessListener(snapshot -> {
            String nickname = snapshot.getString(FirebaseRepo.FIELD_NICKNAME);
            if (nickname != null && !nickname.isEmpty()) {
                txtGreeting.setText("Hi, " + nickname + "!");
            }
        });
    }
}
