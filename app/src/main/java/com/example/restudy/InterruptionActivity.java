package com.example.restudy;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

/**
 * "What interrupted your lockdown?" (proposal: Interference Logging).
 * Opened by LockdownActivity with an ActivityResultLauncher:
 * - "Save reason and end" -> RESULT_OK with the reason in EXTRA_REASON
 * - "End without a reason" -> RESULT_OK without a reason; no reason is stored
 * - "Resume lockdown" / Back -> RESULT_CANCELED, the lockdown keeps going
 */
public class InterruptionActivity extends AppCompatActivity {

    public static final String EXTRA_REASON = "extra_reason";

    private RadioGroup groupReason;
    private EditText etOtherReason;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_interruption);

        groupReason = findViewById(R.id.groupReason);
        etOtherReason = findViewById(R.id.etOtherReason);

        // Show the text field only when "Other" is picked
        groupReason.setOnCheckedChangeListener((group, checkedId) ->
                etOtherReason.setVisibility(checkedId == R.id.rbOther ? View.VISIBLE : View.GONE));

        findViewById(R.id.btnSaveReason).setOnClickListener(v -> saveReason());
        findViewById(R.id.btnEndWithoutReason).setOnClickListener(v -> endWithoutReason());

        // Resume -> RESULT_CANCELED (the default), so LockdownActivity keeps counting
        findViewById(R.id.btnResume).setOnClickListener(v -> finish());
    }

    private void endWithoutReason() {
        // Ignore any selected/typed answer when the user chooses not to share it.
        setResult(RESULT_OK, new Intent());
        finish();
    }

    private void saveReason() {
        int checkedId = groupReason.getCheckedRadioButtonId();
        if (checkedId == -1) {
            Toast.makeText(this, "Pick what interrupted you, or resume the lockdown.",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        String reason;
        if (checkedId == R.id.rbOther) {
            reason = etOtherReason.getText().toString().trim();
            if (reason.isEmpty()) {
                Toast.makeText(this, "Please write what happened.", Toast.LENGTH_SHORT).show();
                return;
            }
        } else {
            reason = ((RadioButton) findViewById(checkedId)).getText().toString();
        }

        // Send the reason back to LockdownActivity
        Intent result = new Intent();
        result.putExtra(EXTRA_REASON, reason);
        setResult(RESULT_OK, result);
        finish();
    }
}
