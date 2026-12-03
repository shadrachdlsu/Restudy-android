package com.example.restudy;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Local SQLite database (restudy.db). The screens read from here to show summaries and history,
 * so they work even without internet. Firestore keeps a backup copy (see FirebaseRepo).
 *
 * HOW IT WORKS
 * - SQLiteOpenHelper manages the database file. The first time getWritableDatabase() is called,
 *   Android creates the file and runs onCreate() (our CREATE TABLEs). After that the file
 *   already exists and onCreate() is skipped.
 * - DB_VERSION: when a table changes, this number goes up and Android calls onUpgrade() once on
 *   phones that have the old version.
 * - One instance for the whole app (getInstance), so every screen shares the same connection.
 * - Every method here touches the disk, so screens call them from a background thread
 *   (ExecutorService), never from the main thread.
 *
 * TABLE sessions (one row = one run of: check-in before -> lockdown -> check-in after)
 *   id               auto number, passed between screens
 *   user_id          Firebase uid, so two accounts on one phone don't see each other's data
 *   firestore_id     id of the backup copy in Firestore (users/{uid}/sessions/{firestore_id})
 *   created_at       local date/time, e.g. "2026-12-03 14:30:00"
 *   study_minutes    how long the user worked on the requirement before this session
 *   planned_minutes  lockdown length picked in the goals (15, 30 or 45)
 *   actual_seconds   how long the lockdown really ran
 *   completed        1 = timer finished, 0 = ended early
 *   reset_used       last quick reset tapped during the lockdown: Breathe, Water, Music or NULL
 *   before_stress / before_mood / before_burnout   1-5, NULL if not answered
 *   after_stress  / after_mood  / after_burnout    1-5, NULL if not answered
 *
 * TABLE interruptions (why a lockdown was ended early)
 *   id, session_id, user_id, reason (Family duty, Org work, ...), created_at
 *
 * NULL (not 0) for skipped answers matters: SQL's AVG() ignores NULLs, so a skipped answer
 * doesn't drag the averages down.
 */
public class DatabaseHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "restudy.db";
    // Version 2: adds user_id, firestore_id, lockdown times, reset_used, the interruptions
    // table, and renames "energy" to "burnout".
    private static final int DB_VERSION = 2;

    public static final String TABLE_SESSIONS = "sessions";
    public static final String TABLE_INTERRUPTIONS = "interruptions";

    /** Used when a screen has no session (e.g. the summary opened from the home screen). */
    public static final long NO_SESSION = -1;

    private static DatabaseHelper instance;

    /** Shared helper. getApplicationContext() so we don't keep an old Activity alive. */
    public static synchronized DatabaseHelper getInstance(Context context) {
        if (instance == null) instance = new DatabaseHelper(context.getApplicationContext());
        return instance;
    }

    private DatabaseHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE_SESSIONS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "user_id TEXT NOT NULL, "
                + "firestore_id TEXT, "
                // SQLite fills this in automatically with the phone's local time
                + "created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime')), "
                + "study_minutes INTEGER, "
                + "planned_minutes INTEGER NOT NULL, "
                + "actual_seconds INTEGER, "
                + "completed INTEGER NOT NULL DEFAULT 0, "
                + "reset_used TEXT, "
                + "before_stress INTEGER, before_mood INTEGER, before_burnout INTEGER, "
                + "after_stress INTEGER, after_mood INTEGER, after_burnout INTEGER)");

        db.execSQL("CREATE TABLE " + TABLE_INTERRUPTIONS + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "session_id INTEGER NOT NULL, "
                + "user_id TEXT NOT NULL, "
                + "reason TEXT NOT NULL, "
                + "created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime')))");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Version 1 was never used by any screen, so there is no data to keep:
        // drop the old table and create the new ones.
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_SESSIONS);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_INTERRUPTIONS);
        onCreate(db);
    }

    // ---------------------------------------------------------------- writing

    /**
     * Starts a new session row when the user taps "Ready to begin".
     *
     * @return the new row id, passed to the next screens
     */
    public long createSession(String userId, String firestoreId, int plannedMinutes, int studyMinutes) {
        ContentValues values = new ContentValues(); // column name -> value, like a Map
        values.put("user_id", userId);
        values.put("firestore_id", firestoreId);
        values.put("planned_minutes", plannedMinutes);
        values.put("study_minutes", studyMinutes);
        // insert() returns the id of the new row (created_at is filled in by its DEFAULT)
        return getWritableDatabase().insert(TABLE_SESSIONS, null, values);
    }

    /**
     * Saves the before or after check-in answers into an existing session row.
     *
     * @param isAfter false = before_* columns, true = after_* columns
     * @param stress  1-5, or 0 if the user didn't pick one (saved as NULL)
     */
    public void saveCheckIn(long sessionId, boolean isAfter, int stress, int mood, int burnout) {
        String prefix = isAfter ? "after_" : "before_";
        ContentValues values = new ContentValues();
        putAnswer(values, prefix + "stress", stress);
        putAnswer(values, prefix + "mood", mood);
        putAnswer(values, prefix + "burnout", burnout);
        updateSession(sessionId, values);
    }

    /** Saves how the lockdown went once the timer finishes or the user ends it early. */
    public void finishLockdown(long sessionId, int actualSeconds, boolean completed, String resetUsed) {
        ContentValues values = new ContentValues();
        values.put("actual_seconds", actualSeconds);
        values.put("completed", completed ? 1 : 0);
        values.put("reset_used", resetUsed); // null is fine: no reset was tapped
        updateSession(sessionId, values);
    }

    /** Saves the reason picked on the "What interrupted your lockdown?" screen. */
    public void saveInterruption(long sessionId, String userId, String reason) {
        ContentValues values = new ContentValues();
        values.put("session_id", sessionId);
        values.put("user_id", userId);
        values.put("reason", reason);
        getWritableDatabase().insert(TABLE_INTERRUPTIONS, null, values);
    }

    private void updateSession(long sessionId, ContentValues values) {
        // "id = ?" with the id passed separately avoids building SQL from strings.
        // Only the columns in `values` change, the rest of the row stays as it is.
        getWritableDatabase().update(TABLE_SESSIONS, values, "id = ?",
                new String[]{String.valueOf(sessionId)});
    }

    private static void putAnswer(ContentValues values, String column, int answer) {
        if (answer > 0) values.put(column, answer);
        else values.putNull(column);
    }

    // ---------------------------------------------------------------- reading

    /** Restore missing cloud entries only. Existing local sessions may have pending offline edits. */
    public int restoreSessions(String userId, List<LockdownSession> sessions, List<String> cloudIds) {
        SQLiteDatabase db = getWritableDatabase();
        int restored = 0;
        db.beginTransaction();
        try {
            for (int i = 0; i < sessions.size(); i++) {
                String cloudId = cloudIds.get(i);
                try (Cursor c = db.query(TABLE_SESSIONS, new String[]{"id"},
                        "user_id = ? AND firestore_id = ?", new String[]{userId, cloudId},
                        null, null, null)) {
                    if (c.moveToFirst()) continue;
                }
                LockdownSession session = sessions.get(i);
                ContentValues values = new ContentValues();
                values.put("user_id", userId);
                values.put("firestore_id", cloudId);
                values.put("created_at", session.getCreatedAt());
                values.put("planned_minutes", session.getPlannedMinutes());
                values.put("study_minutes", session.getStudyMinutes());
                values.put("actual_seconds", session.getActualSeconds());
                values.put("completed", session.isCompleted() ? 1 : 0);
                values.put("reset_used", session.getResetUsed());
                putAnswer(values, "before_stress", session.getBeforeStress());
                putAnswer(values, "before_mood", session.getBeforeMood());
                putAnswer(values, "before_burnout", session.getBeforeBurnout());
                putAnswer(values, "after_stress", session.getAfterStress());
                putAnswer(values, "after_mood", session.getAfterMood());
                putAnswer(values, "after_burnout", session.getAfterBurnout());
                long localId = db.insertOrThrow(TABLE_SESSIONS, null, values);
                if (session.getInterruptReason() != null) {
                    ContentValues interruption = new ContentValues();
                    interruption.put("session_id", localId);
                    interruption.put("user_id", userId);
                    interruption.put("reason", session.getInterruptReason());
                    interruption.put("created_at", session.getCreatedAt());
                    db.insertOrThrow(TABLE_INTERRUPTIONS, null, interruption);
                }
                restored++;
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return restored;
    }

    /** Reads one session, or returns null if there is no row with that id. */
    public LockdownSession getSession(long sessionId) {
        // LEFT JOIN adds the interruption reason (NULL if the lockdown wasn't interrupted)
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT s.*, i.reason FROM " + TABLE_SESSIONS + " s "
                        + "LEFT JOIN " + TABLE_INTERRUPTIONS + " i ON i.session_id = s.id "
                        + "WHERE s.id = ?",
                new String[]{String.valueOf(sessionId)});

        LockdownSession session = c.moveToFirst() ? readSession(c) : null;
        c.close();
        return session;
    }

    /** All of a user's sessions, newest first (the "Review my entries" list). */
    public List<LockdownSession> getAllSessions(String userId) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT s.*, i.reason FROM " + TABLE_SESSIONS + " s "
                        + "LEFT JOIN " + TABLE_INTERRUPTIONS + " i ON i.session_id = s.id "
                        + "WHERE s.user_id = ? ORDER BY s.created_at DESC",
                new String[]{userId});

        List<LockdownSession> sessions = new ArrayList<>();
        while (c.moveToNext()) {
            sessions.add(readSession(c));
        }
        c.close();
        return sessions;
    }

    /** Turns the cursor's current row (sessions + interruption reason) into an object. */
    private static LockdownSession readSession(Cursor c) {
        return new LockdownSession(
                c.getLong(c.getColumnIndexOrThrow("id")),
                c.getString(c.getColumnIndexOrThrow("created_at")),
                getInt(c, "study_minutes"),
                getInt(c, "planned_minutes"),
                getInt(c, "actual_seconds"),
                getInt(c, "completed") == 1,
                c.getString(c.getColumnIndexOrThrow("reset_used")),
                c.getString(c.getColumnIndexOrThrow("reason")),
                getInt(c, "before_stress"), getInt(c, "before_mood"), getInt(c, "before_burnout"),
                getInt(c, "after_stress"), getInt(c, "after_mood"), getInt(c, "after_burnout"));
    }

    /**
     * Totals and averages of today's sessions for one user (proposal: View Daily Summary).
     * date(created_at) = date('now', 'localtime') keeps only rows made today.
     */
    public DailySummary getTodaySummary(String userId) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) AS sessions, "
                        + "SUM(completed) AS completed, "
                        + "SUM(actual_seconds) AS recovery_seconds, "
                        + "SUM(study_minutes) AS study_minutes, "
                        + "AVG(after_stress) AS stress, "
                        + "AVG(after_mood) AS mood, "
                        + "AVG(after_burnout) AS burnout "
                        + "FROM " + TABLE_SESSIONS + " "
                        + "WHERE user_id = ? AND date(created_at) = date('now', 'localtime')",
                new String[]{userId});

        c.moveToFirst(); // COUNT(*) always returns exactly one row
        DailySummary summary = new DailySummary(
                getInt(c, "sessions"),
                getInt(c, "completed"),
                getInt(c, "recovery_seconds"),
                getInt(c, "study_minutes"),
                getAverage(c, "stress"),
                getAverage(c, "mood"),
                getAverage(c, "burnout"));
        c.close();
        return summary;
    }

    // ---------------------------------------------------------------- reflection

    // Which days to include in the averages (see getAverages)
    public static final int ALL_DAYS = 0;
    public static final int WEEKDAYS = 1;
    public static final int WEEKENDS = 2;

    /**
     * Keeps one user's rows from the last `days` days (today included).
     * The second "?" gets a value like "-7 days": date('now', 'localtime', '-7 days') is the
     * date 7 days ago, so "> that date" keeps the last 7 days.
     */
    private static final String IN_PERIOD =
            "user_id = ? AND date(created_at) > date('now', 'localtime', ?)";

    private static String[] periodArgs(String userId, int days) {
        return new String[]{userId, "-" + days + " days"};
    }

    /**
     * Average before and after check-in answers over the period (proposal: Reflection).
     * strftime('%w', ...) gives the day of the week: '0' = Sunday ... '6' = Saturday.
     *
     * @param dayType ALL_DAYS, WEEKDAYS or WEEKENDS
     */
    public CheckInAverages getAverages(String userId, int days, int dayType) {
        String dayFilter = "";
        if (dayType == WEEKDAYS) dayFilter = " AND strftime('%w', created_at) NOT IN ('0', '6')";
        if (dayType == WEEKENDS) dayFilter = " AND strftime('%w', created_at) IN ('0', '6')";

        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) AS sessions, "
                        // a session counts as "logged" if any before answer was given
                        + "SUM(CASE WHEN before_stress IS NOT NULL OR before_mood IS NOT NULL "
                        + "OR before_burnout IS NOT NULL THEN 1 ELSE 0 END) AS logged, "
                        + "AVG(before_stress) AS bs, AVG(before_mood) AS bm, AVG(before_burnout) AS bb, "
                        + "AVG(after_stress) AS as_, AVG(after_mood) AS am, AVG(after_burnout) AS ab "
                        + "FROM " + TABLE_SESSIONS + " WHERE " + IN_PERIOD + dayFilter,
                periodArgs(userId, days));

        c.moveToFirst(); // COUNT(*) always returns exactly one row
        CheckInAverages averages = new CheckInAverages(
                getInt(c, "sessions"), getInt(c, "logged"),
                getAverage(c, "bs"), getAverage(c, "bm"), getAverage(c, "bb"),
                getAverage(c, "as_"), getAverage(c, "am"), getAverage(c, "ab"));
        c.close();
        return averages;
    }

    /**
     * Days in the period that had at least one session: date ("2026-12-03") -> true if a
     * lockdown was completed that day, false if every lockdown that day was ended early.
     */
    public Map<String, Boolean> getDayResults(String userId, int days) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT date(created_at) AS day, MAX(completed) AS done "
                        + "FROM " + TABLE_SESSIONS + " WHERE " + IN_PERIOD
                        + " GROUP BY day ORDER BY day",
                periodArgs(userId, days));

        Map<String, Boolean> results = new LinkedHashMap<>(); // keeps the date order
        while (c.moveToNext()) {
            results.put(c.getString(c.getColumnIndexOrThrow("day")), getInt(c, "done") == 1);
        }
        c.close();
        return results;
    }

    /** How often each interruption reason came up in the period, most common first. */
    public Map<String, Integer> getInterruptionCounts(String userId, int days) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT reason, COUNT(*) AS times FROM " + TABLE_INTERRUPTIONS
                        + " WHERE " + IN_PERIOD + " GROUP BY reason ORDER BY times DESC",
                periodArgs(userId, days));

        Map<String, Integer> counts = new LinkedHashMap<>();
        while (c.moveToNext()) {
            counts.put(c.getString(c.getColumnIndexOrThrow("reason")), getInt(c, "times"));
        }
        c.close();
        return counts;
    }

    /**
     * Break helpfulness (proposal): the average mood change (after - before) for each quick
     * reset, best first. Only sessions where both moods were answered are used.
     */
    public List<BreakStat> getBreakStats(String userId, int days) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COALESCE(reset_used, 'No quick reset') AS reset, "
                        + "AVG(after_mood - before_mood) AS gain, COUNT(*) AS times "
                        + "FROM " + TABLE_SESSIONS + " WHERE " + IN_PERIOD
                        + " AND before_mood IS NOT NULL AND after_mood IS NOT NULL "
                        + "GROUP BY reset ORDER BY gain DESC",
                periodArgs(userId, days));

        List<BreakStat> stats = new ArrayList<>();
        while (c.moveToNext()) {
            stats.add(new BreakStat(
                    c.getString(c.getColumnIndexOrThrow("reset")),
                    c.getDouble(c.getColumnIndexOrThrow("gain")),
                    getInt(c, "times")));
        }
        c.close();
        return stats;
    }

    /** Reads an INTEGER column; NULL comes back as 0 (our "not answered" value). */
    private static int getInt(Cursor c, String column) {
        int index = c.getColumnIndexOrThrow(column);
        return c.isNull(index) ? 0 : c.getInt(index);
    }

    /** Reads an AVG() column; NULL (no answers yet) comes back as -1 so screens can show "–". */
    private static double getAverage(Cursor c, String column) {
        int index = c.getColumnIndexOrThrow(column);
        return c.isNull(index) ? -1 : c.getDouble(index);
    }
}
