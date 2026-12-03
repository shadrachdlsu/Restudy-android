package com.example.restudy;

import android.content.Intent;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;

/**
 * First screen of the app (the launcher).
 * - Already logged in -> skip straight to the right screen (see openNextScreen()).
 * - Not logged in     -> log in with email + password, or go to SignupActivity.
 */
public class LoginActivity extends AppCompatActivity {

    private EditText etEmail, etPassword;
    private TextView btnLogin;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        etEmail = findViewById(R.id.etEmail);
        etPassword = findViewById(R.id.etPassword);
        btnLogin = findViewById(R.id.btnLogin);

        // Firebase remembers the login on the phone, so a returning user skips this screen
        if (FirebaseRepo.uid() != null) {
            setLoading(true);
            openNextScreen();
            return;
        }

        btnLogin.setOnClickListener(v -> attemptLogin());
        findViewById(R.id.btnGoToSignup).setOnClickListener(v ->
                startActivity(new Intent(this, SignupActivity.class)));
    }

    private void attemptLogin() {
        String email = etEmail.getText().toString().trim();
        String password = etPassword.getText().toString();

        if (email.isEmpty() || password.isEmpty()) {
            toast("Please enter your email and password.");
            return;
        }

        setLoading(true);
        FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(result -> openNextScreen())
                .addOnFailureListener(e -> {
                    // e.g. wrong password, no account with this email, or no internet
                    setLoading(false);
                    toast("Login failed: " + e.getMessage());
                });
    }

    /**
     * Reads the profile (users/{uid}) to decide where the user goes:
     * setup finished -> home screen, setup not finished -> onboarding.
     */
    private void openNextScreen() {
        DocumentReference profile = FirebaseRepo.userDoc();
        if (profile == null) {
            setLoading(false);
            return;
        }

        profile.get()
                .addOnSuccessListener(snapshot -> {
                    cacheGoals(snapshot);
                    Boolean setupDone = snapshot.getBoolean(FirebaseRepo.FIELD_SETUP_DONE);
                    if (Boolean.TRUE.equals(setupDone)) {
                        Navigation.startFresh(this, MainActivity.class);
                    } else {
                        Navigation.startFresh(this, IntroNoticeActivity.class);
                    }
                })
                // Could not read the profile (e.g. offline with nothing cached): go home anyway,
                // the user can still adjust their goals from there.
                .addOnFailureListener(e -> Navigation.startFresh(this, MainActivity.class));
    }

    /**
     * Copies the lockdown length, study goal and timeframe into UserPrefs, so they are right
     * even on a phone where the user never opened the goal screen.
     */
    private void cacheGoals(DocumentSnapshot snapshot) {
        Long minutes = snapshot.getLong(FirebaseRepo.FIELD_LOCKDOWN_MINUTES);
        Long hours = snapshot.getLong(FirebaseRepo.FIELD_STUDY_HOURS);
        Long days = snapshot.getLong(FirebaseRepo.FIELD_TIMEFRAME_DAYS);
        UserPrefs.saveGoals(this,
                minutes != null ? minutes.intValue() : UserPrefs.DEFAULT_LOCKDOWN_MINUTES,
                hours != null ? hours.intValue() : UserPrefs.DEFAULT_STUDY_HOURS,
                days != null ? days.intValue() : UserPrefs.DEFAULT_TIMEFRAME_DAYS);
    }

    // Disables the button while Firebase is working so the user can't tap it twice
    private void setLoading(boolean loading) {
        btnLogin.setEnabled(!loading);
        btnLogin.setText(loading ? "Logging in…" : "Log in");
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
