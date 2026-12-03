package com.example.restudy;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.WriteBatch;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

/**
 * Opt-in presentation fixture, excluded from ordinary test runs unless seedPresentation=true.
 * Pass presentationEmail and presentationPassword as instrumentation arguments. Rerunning it
 * refreshes only this fixture's six sessions to the device's latest three calendar days.
 * Credentials are supplied at runtime, never embedded in the application.
 */
@RunWith(AndroidJUnit4.class)
public class PresentationAccountSetup {
    private static final String PREFIX = "presentation-v1-";

    @Test
    public void prepareAccount() throws Exception {
        Bundle args = InstrumentationRegistry.getArguments();
        assumeTrue("Presentation setup requires explicit opt-in",
                "true".equals(args.getString("seedPresentation")));
        String email = args.getString("presentationEmail", "");
        String password = args.getString("presentationPassword", "");
        assertFalse("Supply a dedicated presentation email", email.isEmpty());
        assertTrue("Supply a password of at least 6 characters", password.length() >= 6);

        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        FirebaseAuth auth = FirebaseAuth.getInstance();
        boolean created = false;
        try {
            Tasks.await(auth.createUserWithEmailAndPassword(email, password), 45, TimeUnit.SECONDS);
            created = true;
        } catch (ExecutionException e) {
            if (!(e.getCause() instanceof FirebaseAuthUserCollisionException)) throw e;
            Tasks.await(auth.signInWithEmailAndPassword(email, password), 45, TimeUnit.SECONDS);
        }
        String uid = FirebaseRepo.uid();
        assertNotNull(uid);
        FirebaseFirestore firestore = FirebaseFirestore.getInstance();
        DocumentReference profile = firestore.collection("users").document(uid);
        if (!created) {
            DocumentSnapshot existing = Tasks.await(profile.get(), 30, TimeUnit.SECONDS);
            assertEquals("Only an existing presentation account may be reseeded",
                    Boolean.TRUE, existing.getBoolean("presentationDemo"));
        }

        Map<String, Object> fields = new HashMap<>();
        fields.put("presentationDemo", true);
        fields.put(FirebaseRepo.FIELD_NICKNAME, "Alex (Demo)");
        fields.put(FirebaseRepo.FIELD_ACADEMIC_LOAD, 4);
        fields.put(FirebaseRepo.FIELD_STUDY_TIME, "Afternoon");
        fields.put(FirebaseRepo.FIELD_REST_TIME, "Evening");
        fields.put(FirebaseRepo.FIELD_STRESS_PERIOD, "Weekdays");
        fields.put(FirebaseRepo.FIELD_CONCERNS, Arrays.asList("Stress", "Mood", "Burnout"));
        fields.put(FirebaseRepo.FIELD_FOCUS_GOAL, "Effective coping and recovery");
        fields.put(FirebaseRepo.FIELD_TIMEFRAME_DAYS, 3);
        fields.put(FirebaseRepo.FIELD_LOCKDOWN_MINUTES, 30);
        fields.put(FirebaseRepo.FIELD_STUDY_HOURS, 4);
        fields.put(FirebaseRepo.FIELD_SETUP_DONE, true);

        // days ago, hour, elapsed seconds, before stress/mood/burnout, after stress/mood/burnout
        int[][] samples = {
                {2, 9, 1800, 4, 2, 4, 2, 4, 2},
                {2, 11, 1800, 5, 2, 4, 3, 4, 3},
                {1, 9, 720, 5, 1, 5, 4, 2, 4},
                {1, 11, 600, 4, 2, 4, 4, 2, 4},
                {0, 9, 1800, 4, 2, 4, 2, 4, 2},
                {0, 11, 1800, 3, 3, 3, 1, 5, 1}
        };
        String[] resets = {"Breathe", "Water", "Music", null, "Breathe", "Music"};
        String[] reasons = {null, null, "Family duty", "Org work", null, null};
        WriteBatch backup = firestore.batch();
        backup.set(profile, fields, SetOptions.merge());

        DatabaseHelper helper = DatabaseHelper.getInstance(context);
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            // Keep all other users and any manually recorded sessions untouched.
            String selection = "user_id = ? AND firestore_id LIKE ?";
            String[] selectionArgs = {uid, PREFIX + "%"};
            db.delete(DatabaseHelper.TABLE_INTERRUPTIONS,
                    "user_id = ? AND session_id IN (SELECT id FROM sessions WHERE " + selection + ")",
                    new String[]{uid, uid, PREFIX + "%"});
            db.delete(DatabaseHelper.TABLE_SESSIONS, selection, selectionArgs);

            SimpleDateFormat sqlTime = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
            for (int i = 0; i < samples.length; i++) {
                int[] sample = samples[i];
                Calendar date = Calendar.getInstance();
                date.add(Calendar.DAY_OF_YEAR, -sample[0]);
                date.set(Calendar.HOUR_OF_DAY, sample[1]);
                date.set(Calendar.MINUTE, 0);
                date.set(Calendar.SECOND, 0);
                date.set(Calendar.MILLISECOND, 0);
                String createdAt = sqlTime.format(date.getTime());
                String cloudId = PREFIX + i;
                boolean completed = sample[2] == 1800;
                long localId = helper.createSession(uid, cloudId, 30, 90);
                assertTrue("Session insert succeeded", localId > 0);
                helper.saveCheckIn(localId, false, sample[3], sample[4], sample[5]);
                helper.saveCheckIn(localId, true, sample[6], sample[7], sample[8]);
                helper.finishLockdown(localId, sample[2], completed, resets[i]);
                ContentValues timestamp = new ContentValues();
                timestamp.put("created_at", createdAt);
                db.update(DatabaseHelper.TABLE_SESSIONS, timestamp, "id = ?",
                        new String[]{String.valueOf(localId)});
                if (reasons[i] != null) {
                    helper.saveInterruption(localId, uid, reasons[i]);
                    db.update(DatabaseHelper.TABLE_INTERRUPTIONS, timestamp, "session_id = ?",
                            new String[]{String.valueOf(localId)});
                }

                Map<String, Object> session = new HashMap<>();
                session.put("presentationDemo", true);
                session.put("createdAt", new Timestamp(date.getTime()));
                session.put("plannedMinutes", 30);
                session.put("studyMinutes", 90);
                session.put("actualSeconds", sample[2]);
                session.put("completed", completed);
                session.put("resetUsed", resets[i]);
                session.put("interruptReason", reasons[i]);
                session.put("before", answers(sample[3], sample[4], sample[5], date));
                session.put("after", answers(sample[6], sample[7], sample[8], date));
                backup.set(profile.collection("sessions").document(cloudId), session);
            }
            // Confirm the cloud backup before committing the local fixture.
            Tasks.await(backup.commit(), 45, TimeUnit.SECONDS);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        UserPrefs.saveGoals(context, 30, 4, 3);
        // Wait for pending preference writes before instrumentation exits.
        assertTrue(context.getSharedPreferences("restudy_prefs", Context.MODE_PRIVATE)
                .edit().commit());

        // Verify the same queries used by the actual analytics screens.
        assertEquals(3, UserPrefs.getTimeframeDays(context));
        CheckInAverages averages = helper.getAverages(uid, 3, DatabaseHelper.ALL_DAYS);
        assertEquals(6, averages.getSessionCount());
        assertEquals(6, averages.getLoggedCount());
        assertEquals(25.0 / 6, averages.getBeforeStress(), 0.001);
        assertEquals(16.0 / 6, averages.getAfterStress(), 0.001);
        assertEquals(2.0, averages.getBeforeMood(), 0.001);
        assertEquals(3.5, averages.getAfterMood(), 0.001);
        Map<String, Boolean> days = helper.getDayResults(uid, 3);
        assertEquals(3, days.size());
        assertEquals(2, days.values().stream().filter(Boolean::booleanValue).count());
        assertEquals(Integer.valueOf(1), helper.getInterruptionCounts(uid, 3).get("Family duty"));
        assertEquals(Integer.valueOf(1), helper.getInterruptionCounts(uid, 3).get("Org work"));
        assertEquals(4, helper.getBreakStats(uid, 3).size());
        DailySummary today = helper.getTodaySummary(uid);
        assertEquals(2, today.getCompletedCount());
        assertEquals(3600, today.getRecoverySeconds());
        assertEquals(6, helper.getAllSessions(uid).size());
    }

    private static Map<String, Object> answers(int stress, int mood, int burnout, Calendar date) {
        Map<String, Object> answers = new HashMap<>();
        answers.put("stress", stress);
        answers.put("mood", mood);
        answers.put("burnout", burnout);
        answers.put("savedAt", new Timestamp(date.getTime()));
        return answers;
    }
}
