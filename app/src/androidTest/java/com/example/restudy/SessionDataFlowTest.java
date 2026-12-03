package com.example.restudy;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

/** Runs on Android's actual SQLite and activities, without writing to the user's cloud data. */
@RunWith(AndroidJUnit4.class)
public class SessionDataFlowTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final Context context = instrumentation.getTargetContext();
    private final DatabaseHelper db = DatabaseHelper.getInstance(context);

    @Test
    public void sessionsKeepAnswersAndAggregatesSeparatedByUser() {
        String user = "test-" + UUID.randomUUID();
        String other = "test-" + UUID.randomUUID();
        try {
            long first = db.createSession(user, "test-first", 15, 60);
            long skipped = db.createSession(user, "test-skipped", 30, 90);
            long foreign = db.createSession(other, "test-other", 45, 180);
            assertTrue(first > 0 && skipped > 0 && foreign > 0);
            db.saveCheckIn(first, false, 4, 2, 5);
            db.saveCheckIn(first, true, 2, 4, 3);
            db.finishLockdown(first, 900, true, "Breathe");
            db.finishLockdown(skipped, 120, false, null);
            db.saveInterruption(skipped, user, "Family duty");
            db.saveCheckIn(foreign, true, 5, 1, 5);

            LockdownSession saved = db.getSession(first);
            assertEquals(4, saved.getBeforeStress());
            assertEquals(4, saved.getAfterMood());
            assertEquals(3, saved.getAfterBurnout());
            assertEquals("Breathe", saved.getResetUsed());
            assertEquals("Family duty", db.getSession(skipped).getInterruptReason());

            DailySummary today = db.getTodaySummary(user);
            assertEquals(2, today.getSessionCount());
            assertEquals(1, today.getCompletedCount());
            assertEquals(1020, today.getRecoverySeconds());
            assertEquals(150, today.getStudyMinutes());
            assertEquals(2.0, today.getAverageStress(), 0.001);
            assertEquals(4.0, today.getAverageMood(), 0.001);
            CheckInAverages averages = db.getAverages(user, 7, DatabaseHelper.ALL_DAYS);
            assertEquals(1, averages.getLoggedCount());
            assertEquals(4.0, averages.getBeforeStress(), 0.001);
            assertEquals(2.0, averages.getAfterStress(), 0.001);
            assertEquals(2, db.getAllSessions(user).size());
            assertEquals(1, db.getAllSessions(other).size());
            assertEquals(Integer.valueOf(1), db.getInterruptionCounts(user, 7).get("Family duty"));
            assertEquals(2.0, db.getBreakStats(user, 7).get(0).getAverageMoodChange(), 0.001);
            assertTrue(db.getDayResults(user, 7).containsValue(true));
        } finally {
            removeUserRows(user);
            removeUserRows(other);
        }
    }

    @Test
    public void beforeCheckInInterruptionAndAfterCheckInKeepTheSameSession() throws Exception {
        runSessionFlow(false);
    }

    @Test
    public void skippingCheckInsAndReasonDoesNotSaveSelectedOrTypedAnswers() throws Exception {
        runSessionFlow(true);
    }

    private void runSessionFlow(boolean skipLogging) throws Exception {
        assumeTrue("UI session test needs a temporary live account: verifyLiveFirebase=true",
                "true".equals(InstrumentationRegistry.getArguments().getString("verifyLiveFirebase")));
        FirebaseAuth defaultAuth = FirebaseAuth.getInstance();
        FirebaseUser previousUser = defaultAuth.getCurrentUser();
        String suffix = UUID.randomUUID().toString();
        FirebaseApp testApp = FirebaseApp.initializeApp(context, FirebaseApp.getInstance().getOptions(),
                "ui-test-" + suffix);
        FirebaseAuth testAuth = FirebaseAuth.getInstance(testApp);
        FirebaseUser testUser = null;
        String user = null;
        try {
            testUser = Tasks.await(testAuth.createUserWithEmailAndPassword(
                    "restudy-ui-" + suffix + "@example.com", UUID.randomUUID() + "aA1!"),
                    25, TimeUnit.SECONDS).getUser();
            Tasks.await(defaultAuth.updateCurrentUser(testUser), 25, TimeUnit.SECONDS);
            user = testUser.getUid();
            long id = db.createSession(user, null, 15, 60);
            Intent intent = new Intent(context, CheckInActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    .putExtra(SessionActivity.EXTRA_LOCAL_ID, id)
                    .putExtra(SessionActivity.EXTRA_MINUTES, 15);
            // No Firestore ID: the UI saves locally, but cannot change cloud records.
            instrumentation.startActivitySync(intent);
            Activity before = awaitActivity(CheckInActivity.class);
            instrumentation.runOnMainSync(() -> {
                pick(before, R.id.scaleStress, 4);
                pick(before, R.id.scaleMood, 2);
                pick(before, R.id.scaleBurnout, 5);
                before.findViewById(skipLogging ? R.id.btnAnswerLater : R.id.btnStart).performClick();
            });
            Activity lockdown = awaitActivity(LockdownActivity.class);
            assertEquals(id, lockdown.getIntent().getLongExtra(SessionActivity.EXTRA_LOCAL_ID, -1));
            assertEquals(15, lockdown.getIntent().getIntExtra(SessionActivity.EXTRA_MINUTES, -1));
            instrumentation.runOnMainSync(() -> {
                lockdown.findViewById(R.id.btnWater).performClick();
                lockdown.findViewById(R.id.btnEndEarly).performClick();
            });
            Activity interruption = awaitActivity(InterruptionActivity.class);
            instrumentation.runOnMainSync(() -> {
                interruption.findViewById(R.id.rbOther).performClick();
                ((TextView) interruption.findViewById(R.id.etOtherReason)).setText("Integration test");
                interruption.findViewById(skipLogging ? R.id.btnEndWithoutReason : R.id.btnSaveReason)
                        .performClick();
            });
            Activity after = awaitActivity(CheckInActivity.class);
            assertTrue(after.getIntent().getBooleanExtra(CheckInActivity.EXTRA_AFTER, false));
            assertEquals(id, after.getIntent().getLongExtra(SessionActivity.EXTRA_LOCAL_ID, -1));
            instrumentation.runOnMainSync(() -> {
                pick(after, R.id.scaleStress, 2);
                pick(after, R.id.scaleMood, 4);
                pick(after, R.id.scaleBurnout, 3);
                after.findViewById(skipLogging ? R.id.btnAnswerLater : R.id.btnStart).performClick();
            });
            Activity summary = awaitActivity(LockdownSummaryActivity.class);
            assertEquals(id, summary.getIntent().getLongExtra(SessionActivity.EXTRA_LOCAL_ID, -1));
            if (skipLogging) {
                AtomicReference<String> subtitle = new AtomicReference<>();
                await(() -> {
                    instrumentation.runOnMainSync(() -> subtitle.set(
                            ((TextView) summary.findViewById(R.id.txtSubtitle)).getText().toString()));
                    return "Ended early. No reason shared.".equals(subtitle.get());
                });
                LockdownSession saved = db.getSession(id);
                assertFalse(saved.isCompleted());
                assertNull(saved.getInterruptReason());
                assertEquals(0, saved.getBeforeStress());
                assertEquals(0, saved.getBeforeMood());
                assertEquals(0, saved.getBeforeBurnout());
                assertEquals(0, saved.getAfterStress());
                assertEquals(0, saved.getAfterMood());
                assertEquals(0, saved.getAfterBurnout());
                assertEquals(0, db.getAverages(user, 7, DatabaseHelper.ALL_DAYS).getLoggedCount());
                assertEquals(-1.0, db.getTodaySummary(user).getAverageMood(), 0.001);
                assertTrue(db.getInterruptionCounts(user, 7).isEmpty());
                assertTrue(db.getBreakStats(user, 7).isEmpty());
                return;
            }
            await(() -> db.getSession(id).getAfterMood() == 4
                    && "Integration test".equals(db.getSession(id).getInterruptReason()));
            LockdownSession saved = db.getSession(id);
            assertEquals(4, saved.getBeforeStress());
            assertEquals(2, saved.getBeforeMood());
            assertEquals(5, saved.getBeforeBurnout());
            assertEquals(2, saved.getAfterStress());
            assertEquals(4, saved.getAfterMood());
            assertEquals(3, saved.getAfterBurnout());
            assertEquals("Water", saved.getResetUsed());
            assertFalse(saved.isCompleted());
            AtomicReference<String> moodText = new AtomicReference<>();
            await(() -> {
                instrumentation.runOnMainSync(() -> moodText.set(
                        ((TextView) summary.findViewById(R.id.txtMoodChange)).getText().toString()));
                return Format.change(2, 4).equals(moodText.get());
            });
        } finally {
            instrumentation.runOnMainSync(() -> {
                for (Activity activity : ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(Stage.RESUMED)) {
                    activity.finish();
                }
            });
            instrumentation.waitForIdleSync();
            if (user != null) removeUserRows(user);
            try {
                if (previousUser == null) defaultAuth.signOut();
                else Tasks.await(defaultAuth.updateCurrentUser(previousUser), 25, TimeUnit.SECONDS);
            } finally {
                try {
                    if (testUser != null) Tasks.await(testUser.delete(), 25, TimeUnit.SECONDS);
                } finally {
                    testApp.delete();
                }
            }
        }
    }

    private void removeUserRows(String user) {
        db.getWritableDatabase().delete(DatabaseHelper.TABLE_INTERRUPTIONS, "user_id = ?", new String[]{user});
        db.getWritableDatabase().delete(DatabaseHelper.TABLE_SESSIONS, "user_id = ?", new String[]{user});
    }

    private static void pick(Activity activity, int scale, int value) {
        ((LinearLayout) activity.findViewById(scale)).getChildAt((value - 1) * 2).performClick();
    }

    private Activity awaitActivity(Class<? extends Activity> type) {
        AtomicReference<Activity> found = new AtomicReference<>();
        await(() -> {
            instrumentation.runOnMainSync(() -> {
                for (Activity activity : ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(Stage.RESUMED)) {
                    if (type.isInstance(activity)) found.set(activity);
                }
            });
            return found.get() != null;
        });
        instrumentation.waitForIdleSync();
        return found.get();
    }

    private static void await(BooleanSupplier condition) {
        long deadline = SystemClock.elapsedRealtime() + 10000;
        while (!condition.getAsBoolean()) {
            if (SystemClock.elapsedRealtime() >= deadline) fail("Timed out waiting for screen/data");
            SystemClock.sleep(50);
        }
    }
}
