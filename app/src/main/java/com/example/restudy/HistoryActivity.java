package com.example.restudy;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Review my entries (proposal: Activity History): every saved session, newest first,
 * with its check-ins, interruption reason and quick reset. Read from SQLite.
 */
public class HistoryActivity extends AppCompatActivity {

    // Database work must not run on the main (UI) thread
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());

        RecyclerView recyclerSessions = findViewById(R.id.recyclerSessions);
        recyclerSessions.setLayoutManager(new LinearLayoutManager(this));

        String userId = FirebaseRepo.uid();
        if (userId == null) return;

        executor.execute(() -> {
            List<LockdownSession> sessions = DatabaseHelper.getInstance(this).getAllSessions(userId);

            runOnUiThread(() -> {
                TextView txtCount = findViewById(R.id.txtCount);
                if (sessions.isEmpty()) {
                    txtCount.setVisibility(View.GONE);
                    findViewById(R.id.txtEmpty).setVisibility(View.VISIBLE);
                    return;
                }
                txtCount.setText(sessions.size() + (sessions.size() == 1 ? " lockdown" : " lockdowns")
                        + ", newest first.");
                recyclerSessions.setAdapter(new SessionAdapter(sessions));
            });
        });
    }
}
