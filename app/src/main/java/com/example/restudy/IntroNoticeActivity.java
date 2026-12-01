package com.example.restudy;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

/** Onboarding 1: explains what the app helps the user notice. Opened right after sign up. */
public class IntroNoticeActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_intro_notice);

        // Continue -> how the app supports recovery
        findViewById(R.id.btnContinue).setOnClickListener(v ->
                startActivity(new Intent(this, IntroSupportActivity.class)));
    }
}
