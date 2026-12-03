package com.example.restudy;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Collections;
import java.util.UUID;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class SessionRestoreTest {
    private DatabaseHelper db;
    private String userId;

    @Before
    public void setUp() {
        db = DatabaseHelper.getInstance(InstrumentationRegistry.getInstrumentation().getTargetContext());
        userId = "restore-test-" + UUID.randomUUID();
    }

    @After
    public void cleanUp() {
        for (String table : new String[]{DatabaseHelper.TABLE_INTERRUPTIONS, DatabaseHelper.TABLE_SESSIONS}) {
            db.getWritableDatabase().delete(table, "user_id = ? OR user_id = ?",
                    new String[]{userId, userId + "-other"});
        }
    }

    @Test
    public void restoresDatesAnswersAndInterruptionWithoutDuplicates() {
        LockdownSession backup = new LockdownSession(0, "2026-01-02 09:30:00", 60, 30,
                420, false, "Water", "Family duty", 4, 2, 0, 2, 4, 1);
        assertEquals(1, restore(backup, userId));
        assertEquals(0, restore(backup, userId));
        assertEquals(1, db.getAllSessions(userId).size());
        LockdownSession restored = db.getAllSessions(userId).get(0);
        assertEquals("2026-01-02 09:30:00", restored.getCreatedAt());
        assertEquals("Family duty", restored.getInterruptReason());
        assertEquals(420, restored.getActualSeconds());
        assertEquals(4, restored.getBeforeStress());
        assertEquals(0, restored.getBeforeBurnout());
        assertEquals(4, restored.getAfterMood());
        assertFalse(restored.isCompleted());
        assertEquals(1, restore(backup, userId + "-other"));
    }

    @Test
    public void preservesExistingLocalEdits() {
        long id = db.createSession(userId, "cloud-session", 45, 90);
        db.finishLockdown(id, 2700, true, "Breathe");
        LockdownSession olderBackup = new LockdownSession(0, "2026-01-02 09:30:00", 60, 30,
                0, false, null, null, 0, 0, 0, 0, 0, 0);
        assertEquals(0, restore(olderBackup, userId));
        assertTrue(db.getSession(id).isCompleted());
        assertEquals(2700, db.getSession(id).getActualSeconds());
        assertEquals("Breathe", db.getSession(id).getResetUsed());
    }

    private int restore(LockdownSession session, String account) {
        return db.restoreSessions(account, Collections.singletonList(session),
                Collections.singletonList("cloud-session"));
    }
}
