package com.example.restudy;

import android.content.Context;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.Source;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

/** Explicit opt-in live test. Uses a separate FirebaseApp so the user's login is preserved. */
@RunWith(AndroidJUnit4.class)
public class FirebaseConnectionTest {
    @Test
    public void liveAuthProfileSessionAndRulesRoundTrip() throws Exception {
        assumeTrue("Live tests require verifyLiveFirebase=true",
                "true".equals(InstrumentationRegistry.getArguments().getString("verifyLiveFirebase")));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String suffix = UUID.randomUUID().toString();
        FirebaseApp app = FirebaseApp.initializeApp(context, FirebaseApp.getInstance().getOptions(),
                "connection-test-" + suffix);
        FirebaseAuth auth = FirebaseAuth.getInstance(app);
        FirebaseFirestore store = FirebaseFirestore.getInstance(app);
        FirebaseUser user = null;
        DocumentReference profile = null;
        DocumentReference session = null;
        try {
            String email = "restudy-test-" + suffix + "@example.com";
            String password = UUID.randomUUID() + "aA1!";
            user = waitFor(auth.createUserWithEmailAndPassword(email, password)).getUser();
            assertNotNull(user);
            String uid = user.getUid();
            auth.signOut();
            user = waitFor(auth.signInWithEmailAndPassword(email, password)).getUser();
            assertEquals(uid, user.getUid());
            assertNotNull(waitFor(user.getIdToken(true)).getToken());
            Log.i("RestudyTest", "Live signup and email/password login passed");

            profile = store.collection("users").document(uid);
            Map<String, Object> setup = new HashMap<>();
            setup.put("nickname", "Temporary integration test");
            setup.put("academicLoad", 3);
            waitFor(profile.set(setup, SetOptions.merge()));
            Map<String, Object> goals = new HashMap<>();
            goals.put("setupDone", true);
            goals.put("lockdownMinutes", 15);
            goals.put("dailyStudyHours", 4);
            goals.put("timeframeDays", 7);
            waitFor(profile.set(goals, SetOptions.merge()));
            DocumentSnapshot savedProfile = waitFor(profile.get(Source.SERVER));
            assertEquals("Temporary integration test", savedProfile.getString("nickname"));
            assertEquals(Boolean.TRUE, savedProfile.getBoolean("setupDone"));
            assertEquals(Long.valueOf(15), savedProfile.getLong("lockdownMinutes"));

            session = profile.collection("sessions").document("test-" + suffix);
            Map<String, Object> fields = new HashMap<>();
            fields.put("createdAt", FieldValue.serverTimestamp());
            fields.put("plannedMinutes", 15);
            fields.put("studyMinutes", 60);
            waitFor(session.set(fields, SetOptions.merge()));
            Map<String, Object> before = new HashMap<>();
            before.put("stress", 4);
            before.put("mood", 2);
            before.put("burnout", 5);
            before.put("savedAt", FieldValue.serverTimestamp());
            fields.clear();
            fields.put("before", before);
            waitFor(session.set(fields, SetOptions.merge()));
            Map<String, Object> after = new HashMap<>();
            after.put("stress", 2);
            after.put("mood", 4);
            after.put("burnout", 3);
            after.put("savedAt", FieldValue.serverTimestamp());
            fields.clear();
            fields.put("after", after);
            fields.put("completed", false);
            fields.put("actualSeconds", 60);
            fields.put("resetUsed", "Water");
            fields.put("interruptReason", "Integration test");
            waitFor(session.set(fields, SetOptions.merge()));
            DocumentSnapshot saved = waitFor(session.get(Source.SERVER));
            assertEquals(Long.valueOf(4), saved.getLong("before.stress"));
            assertEquals(Long.valueOf(4), saved.getLong("after.mood"));
            assertEquals(Long.valueOf(15), saved.getLong("plannedMinutes"));
            assertEquals("Integration test", saved.getString("interruptReason"));
            assertNotNull(saved.getTimestamp("createdAt"));
            Log.i("RestudyTest", "Live profile/session merge and SERVER reads passed");

            DocumentReference foreign = store.collection("users").document("test-foreign-" + suffix);
            assertDenied(foreign.get(Source.SERVER));
            assertDenied(foreign.collection("sessions").document("absent").get(Source.SERVER));
            Log.i("RestudyTest", "Cross-user profile/session reads denied");
        } finally {
            try {
                if (session != null) waitFor(session.delete());
                if (profile != null) waitFor(profile.delete());
            } finally {
                try {
                    if (user != null) waitFor(user.delete());
                } finally {
                    waitFor(store.terminate());
                    app.delete();
                }
            }
            Log.i("RestudyTest", "Temporary Firebase account and documents removed");
        }
    }

    private static <T> T waitFor(Task<T> task) throws Exception {
        return Tasks.await(task, 25, TimeUnit.SECONDS);
    }

    private static void assertDenied(Task<?> task) throws Exception {
        try {
            waitFor(task);
            fail("Another user's document was readable; inspect deployed Firestore rules");
        } catch (ExecutionException e) {
            assertTrue(e.getCause() instanceof FirebaseFirestoreException);
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED,
                    ((FirebaseFirestoreException) e.getCause()).getCode());
        }
    }
}
