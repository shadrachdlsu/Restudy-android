package com.example.restudy;

import android.os.Bundle;
import android.widget.EditText;
import android.widget.Toast;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Profile: change the nickname, see the account email, log out. Opened from the home screen. */
public class ProfileActivity extends AppCompatActivity {

    private EditText etName;
    private final ExecutorService syncExecutor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);

        etName = findViewById(R.id.etName);
        EditText etEmail = findViewById(R.id.etEmail);

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) etEmail.setText(user.getEmail());

        DocumentReference profile = FirebaseRepo.userDoc();
        if (profile != null) {
            profile.get().addOnSuccessListener(snapshot -> {
                String nickname = snapshot.getString(FirebaseRepo.FIELD_NICKNAME);
                // Don't overwrite anything the user already started typing
                if (nickname != null && etName.getText().length() == 0) etName.setText(nickname);
            });
        }

        findViewById(R.id.btnSave).setOnClickListener(v -> saveName());
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnLogout).setOnClickListener(v -> confirmLogout());
        findViewById(R.id.btnSync).setOnClickListener(v -> syncSavedData());
    }

    private void syncSavedData() {
        TextView button = findViewById(R.id.btnSync);
        TextView status = findViewById(R.id.txtSyncStatus);
        button.setEnabled(false);
        button.setText("Syncing…");
        status.setText("Fetching your saved sessions. Keep your internet connection on.");
        FirebaseRepo.restoreSavedSessions(this, syncExecutor)
                .addOnCompleteListener(this, task -> {
                    button.setEnabled(true);
                    button.setText("Sync saved data");
                    if (task.isSuccessful()) {
                        int count = task.getResult();
                        status.setText(count == 0 ? "Sync complete. No missing saved sessions found."
                                : "Restored " + count + (count == 1 ? " session." : " sessions.")
                                + " Open Your entries to review them.");
                    } else {
                        status.setText("Couldn’t sync. Check your connection and try again. Your local entries are safe.");
                    }
                });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        syncExecutor.shutdown();
    }

    private void saveName() {
        String name = etName.getText().toString().trim();
        if (name.isEmpty()) {
            etName.setError("Please enter a name");
            return;
        }
        Map<String, Object> fields = new HashMap<>();
        fields.put(FirebaseRepo.FIELD_NICKNAME, name);
        // Saves in the background (queued if offline), so we don't wait for it
        FirebaseRepo.saveProfile(fields);
        Toast.makeText(this, "Profile saved.", Toast.LENGTH_SHORT).show();
        finish();
    }

    /** Logging out is now one screen deeper, and asks first so it can't happen by accident. */
    private void confirmLogout() {
        new AlertDialog.Builder(this)
                .setTitle("Log out?")
                .setMessage("You can log back in with the same email anytime.")
                .setPositiveButton("Log out", (d, w) -> {
                    FirebaseRepo.signOut();
                    Navigation.startFresh(this, LoginActivity.class);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
