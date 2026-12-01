package com.example.restudy;

import android.os.Bundle;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;

/**
 * Makes a new account with email + password.
 * A new account always continues to onboarding (IntroNoticeActivity), since it has no setup yet.
 */
public class SignupActivity extends AppCompatActivity {

    private static final int MIN_PASSWORD_LENGTH = 6; // Firebase rejects shorter passwords

    private EditText etEmail, etPassword, etRepeatPassword;
    private TextView btnSignup;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_signup);

        etEmail = findViewById(R.id.etEmail);
        etPassword = findViewById(R.id.etPassword);
        etRepeatPassword = findViewById(R.id.etRepeatPassword);
        btnSignup = findViewById(R.id.btnSignup);

        btnSignup.setOnClickListener(v -> attemptSignup());
        // Back to the login screen (it is still open underneath this one)
        findViewById(R.id.btnGoToLogin).setOnClickListener(v -> finish());
    }

    private void attemptSignup() {
        String email = etEmail.getText().toString().trim();
        String password = etPassword.getText().toString();
        String repeatPassword = etRepeatPassword.getText().toString();

        // Check the inputs on the phone first, before asking Firebase
        if (email.isEmpty()) {
            toast("Please enter your email.");
            return;
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            toast("Your password needs at least " + MIN_PASSWORD_LENGTH + " characters.");
            return;
        }
        if (!password.equals(repeatPassword)) {
            toast("The passwords don't match.");
            return;
        }

        setLoading(true);
        // Creating the account also logs the user in
        FirebaseAuth.getInstance().createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener(result -> Navigation.startFresh(this, IntroNoticeActivity.class))
                .addOnFailureListener(e -> {
                    // e.g. badly formatted email, email already used, or no internet
                    setLoading(false);
                    toast("Sign up failed: " + e.getMessage());
                });
    }

    private void setLoading(boolean loading) {
        btnSignup.setEnabled(!loading);
        btnSignup.setText(loading ? "Creating account…" : "Continue setup");
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
