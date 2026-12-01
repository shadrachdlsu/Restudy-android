package com.example.restudy;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

/** Onboarding 2: shows the four tools of the app (lockdown, check-ins, reflection, progress). */
public class IntroSupportActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_intro_support);

        // Back -> previous intro screen (still open underneath)
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());

        // Continue -> user setup
        findViewById(R.id.btnContinue).setOnClickListener(v ->
                startActivity(new Intent(this, SetupActivity.class)));
    }
}
