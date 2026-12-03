package com.example.restudy;

/**
 * One row of the sessions table (see DatabaseHelper), read back to show the lockdown summary.
 * Check-in answers are 1-5, or 0 if the user skipped that question.
 */
public class LockdownSession {

    private final long id;
    private final String createdAt;       // "2026-12-03 14:30:00"
    private final int studyMinutes;
    private final int plannedMinutes;
    private final int actualSeconds;
    private final boolean completed;
    private final String resetUsed;       // Breathe / Water / Music, or null
    private final String interruptReason; // null if the lockdown wasn't interrupted
    private final int beforeStress, beforeMood, beforeBurnout;
    private final int afterStress, afterMood, afterBurnout;

    public LockdownSession(long id, String createdAt, int studyMinutes, int plannedMinutes, int actualSeconds,
                           boolean completed, String resetUsed, String interruptReason,
                           int beforeStress, int beforeMood, int beforeBurnout,
                           int afterStress, int afterMood, int afterBurnout) {
        this.id = id;
        this.createdAt = createdAt;
        this.studyMinutes = studyMinutes;
        this.plannedMinutes = plannedMinutes;
        this.actualSeconds = actualSeconds;
        this.completed = completed;
        this.resetUsed = resetUsed;
        this.interruptReason = interruptReason;
        this.beforeStress = beforeStress;
        this.beforeMood = beforeMood;
        this.beforeBurnout = beforeBurnout;
        this.afterStress = afterStress;
        this.afterMood = afterMood;
        this.afterBurnout = afterBurnout;
    }

    public long getId() { return id; }
    public String getCreatedAt() { return createdAt; }
    public int getStudyMinutes() { return studyMinutes; }
    public int getPlannedMinutes() { return plannedMinutes; }
    public int getActualSeconds() { return actualSeconds; }
    public boolean isCompleted() { return completed; }
    public String getResetUsed() { return resetUsed; }
    public String getInterruptReason() { return interruptReason; }
    public int getBeforeStress() { return beforeStress; }
    public int getBeforeMood() { return beforeMood; }
    public int getBeforeBurnout() { return beforeBurnout; }
    public int getAfterStress() { return afterStress; }
    public int getAfterMood() { return afterMood; }
    public int getAfterBurnout() { return afterBurnout; }
}
