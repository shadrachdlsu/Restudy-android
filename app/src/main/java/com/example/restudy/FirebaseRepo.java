package com.example.restudy;

import android.util.Log;
import android.content.Context;

import androidx.annotation.Nullable;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;

/**
 * All Firebase code lives here so the screens only call simple methods.
 *
 * HOW IT WORKS
 * 1. Login: the user makes an account with an email and password (SignupActivity) and logs in
 *    with it (LoginActivity). Firebase Auth gives every account a user id (uid) and remembers
 *    the login on the phone, so the user stays logged in until they press "Log out".
 *    (Email/Password must be turned on in Firebase console > Authentication > Sign-in method.)
 *
 * 2. Where data goes (Firestore):
 *      users/{uid}                      <- the profile: nickname, routine, goals, setupDone
 *      users/{uid}/sessions/{sessionId}
 *          createdAt : server timestamp (when the user tapped "Ready to begin")
 *          before    : { stress: 1-5, mood: 1-5, burnout: 1-5, savedAt: timestamp }
 *          after     : { stress: 1-5, mood: 1-5, burnout: 1-5, savedAt: timestamp }
 *          plannedMinutes, studyMinutes, actualSeconds, completed, resetUsed, interruptReason
 *    This is a backup copy: the app reads sessions from SQLite (DatabaseHelper).
 *    One "session" = one run of the flow: check-in before -> lockdown -> check-in after.
 *    Everything sits under the user's own uid, so the project's Firestore rules protect it:
 *
 *      rules_version = '2';
 *      match /users/{uid}/{document=**} {
 *        allow read, write: if request.auth != null && request.auth.uid == uid;
 *      }
 *
 *    With rules_version 2, {document=**} matches users/{uid} itself AND every sub-collection.
 *    request.auth is only set while someone is logged in, which is why the save methods check
 *    uid() first. Writing to another user's uid would fail with PERMISSION_DENIED.
 *
 * 3. Saving: we use set(..., SetOptions.merge()). "merge" means writing "after" adds that field
 *    to the existing document without erasing "before" (and vice versa). The profile works the
 *    same way: saving the goals does not erase the nickname saved earlier.
 *
 * 4. Offline: Firestore keeps a local cache on the phone. If there's no internet, writes are
 *    stored locally and sent automatically once the phone is back online. So we never block the
 *    user waiting for the network; we fire the write and move to the next screen.
 */
public final class FirebaseRepo {

    private static final String TAG = "FirebaseRepo";

    // Field names of the profile document users/{uid}. Kept here so every screen uses the same names.
    public static final String FIELD_NICKNAME = "nickname";
    public static final String FIELD_ACADEMIC_LOAD = "academicLoad";      // 1 (light) - 5 (heavy)
    public static final String FIELD_STUDY_TIME = "usualStudyTime";       // Morning/Afternoon/Evening/Night
    public static final String FIELD_REST_TIME = "usualRestTime";         // Morning/Afternoon/Evening/Night
    public static final String FIELD_STRESS_PERIOD = "stressPeriod";      // Weekdays/Weekends/Exam weeks/All week
    public static final String FIELD_CONCERNS = "concerns";               // list of picked concerns
    public static final String FIELD_FOCUS_GOAL = "focusGoal";            // one of the "Set your focus" goals
    public static final String FIELD_TIMEFRAME_DAYS = "timeframeDays";    // 3, 7 or 14
    public static final String FIELD_LOCKDOWN_MINUTES = "lockdownMinutes"; // 15, 30 or 45
    public static final String FIELD_STUDY_HOURS = "dailyStudyHours";     // daily study goal, 1-12
    public static final String FIELD_SETUP_DONE = "setupDone";            // true once onboarding is finished

    private FirebaseRepo() {}

    /** The logged-in user's id, or null if nobody is logged in. */
    @Nullable
    public static String uid() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user == null ? null : user.getUid();
    }

    /** Logs the user out. The next screen should send them back to LoginActivity. */
    public static void signOut() {
        FirebaseAuth.getInstance().signOut();
    }

    /**
     * The logged-in user's profile document (users/{uid}), or null if nobody is logged in.
     * Screens call .get() on it to read the profile, e.g. to fill in the goals when adjusting them.
     */
    @Nullable
    public static DocumentReference userDoc() {
        String uid = uid();
        if (uid == null) return null;
        return FirebaseFirestore.getInstance().collection("users").document(uid);
    }

    /**
     * Saves some fields of the profile. Only the given fields change (merge), so the setup
     * screen and the goal screen can each save their own part.
     *
     * @return the save Task, so a screen can wait for it (or null if nobody is logged in)
     */
    @Nullable
    public static Task<Void> saveProfile(Map<String, Object> fields) {
        DocumentReference doc = userDoc();
        if (doc == null) {
            Log.w(TAG, "Not logged in, profile not saved");
            return null;
        }
        return doc.set(fields, SetOptions.merge())
                .addOnSuccessListener(v -> Log.d(TAG, "Profile saved: " + fields.keySet()))
                .addOnFailureListener(e -> Log.e(TAG, "Saving profile failed", e));
    }

    /**
     * Makes a new unique id for a session. This works offline: Firestore generates the id on the
     * phone, it doesn't ask the server. Nothing is written yet.
     */
    public static String newSessionId() {
        return FirebaseFirestore.getInstance().collection("sessions").document().getId();
    }

    /** Downloads the signed-in account's backup from the server, then restores missing rows. */
    public static Task<Integer> restoreSavedSessions(Context context, Executor executor) {
        String userId = uid();
        if (userId == null) return Tasks.forException(new IllegalStateException("Please log in first."));
        Context appContext = context.getApplicationContext();
        return FirebaseFirestore.getInstance().collection("users").document(userId)
                .collection("sessions").get(Source.SERVER)
                .continueWithTask(executor, task -> {
                    if (!task.isSuccessful()) throw task.getException();
                    if (!userId.equals(uid())) throw new IllegalStateException("Account changed during sync.");
                    List<LockdownSession> sessions = new ArrayList<>();
                    List<String> ids = new ArrayList<>();
                    for (DocumentSnapshot doc : task.getResult().getDocuments()) {
                        Date createdAt = doc.getDate("createdAt");
                        // A check-in-only document has no session date to restore yet.
                        if (createdAt == null) continue;
                        String date = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(createdAt);
                        sessions.add(new LockdownSession(0, date,
                                number(doc.get("studyMinutes")), number(doc.get("plannedMinutes")),
                                number(doc.get("actualSeconds")), Boolean.TRUE.equals(doc.getBoolean("completed")),
                                doc.getString("resetUsed"), doc.getString("interruptReason"),
                                answer(doc, "before", "stress"), answer(doc, "before", "mood"),
                                answer(doc, "before", "burnout"), answer(doc, "after", "stress"),
                                answer(doc, "after", "mood"), answer(doc, "after", "burnout")));
                        ids.add(doc.getId());
                    }
                    return Tasks.forResult(DatabaseHelper.getInstance(appContext)
                            .restoreSessions(userId, sessions, ids));
                });
    }

    private static int number(Object value) {
        return value instanceof Number ? ((Number) value).intValue() : 0;
    }

    private static int answer(DocumentSnapshot doc, String stage, String field) {
        int value = number(doc.get(stage + "." + field));
        return value >= 1 && value <= 5 ? value : 0;
    }

    /**
     * Saves one check-in (the before or after answers) into the session document.
     *
     * @param sessionId id from newSessionId(), passed between screens with an Intent extra
     * @param isAfter   false = "before" field, true = "after" field
     * @param stress    1-5, or 0 if the user didn't pick one (then the value is not saved)
     */
    public static void saveCheckIn(String sessionId, boolean isAfter, int stress, int mood, int burnout) {
        // Only store answers the user actually picked
        Map<String, Object> answers = new HashMap<>();
        if (stress > 0) answers.put("stress", stress);
        if (mood > 0) answers.put("mood", mood);
        if (burnout > 0) answers.put("burnout", burnout);
        if (answers.isEmpty()) return; // nothing selected, nothing to save
        answers.put("savedAt", FieldValue.serverTimestamp()); // time from Google's server, not the phone

        Map<String, Object> doc = new HashMap<>();
        doc.put(isAfter ? "after" : "before", answers);

        saveSessionFields(sessionId, doc);
    }

    /**
     * Adds fields to the backup copy of a session (users/{uid}/sessions/{sessionId}).
     * Used for the check-ins and for how the lockdown went (length, reset used, interruption).
     */
    public static void saveSessionFields(String sessionId, Map<String, Object> fields) {
        String uid = uid();
        if (uid == null || sessionId == null) {
            // Nobody is logged in, so the rules would reject the write anyway. Skip it.
            Log.w(TAG, "Not logged in, session not backed up");
            return;
        }

        FirebaseFirestore.getInstance()
                .collection("users").document(uid)
                .collection("sessions").document(sessionId)
                .set(fields, SetOptions.merge())
                // These run when the SERVER confirms. Offline, they run later (or never if the
                // app is closed first); the data is still queued and will upload.
                .addOnSuccessListener(v -> Log.d(TAG, "Saved " + fields.keySet()
                        + " for session " + sessionId))
                // PERMISSION_DENIED here = the security rules don't match the path above
                .addOnFailureListener(e -> Log.e(TAG, "Saving session failed", e));
    }
}
