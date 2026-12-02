package com.example.restudy;

/**
 * Totals and averages of one user's sessions for today (see DatabaseHelper.getTodaySummary()).
 * An average is -1 when there are no answers for it yet.
 */
public class DailySummary {

    private final int sessionCount;
    private final int completedCount;
    private final int recoverySeconds;
    private final int studyMinutes;
    private final double averageStress;
    private final double averageMood;
    private final double averageBurnout;

    public DailySummary(int sessionCount, int completedCount, int recoverySeconds, int studyMinutes,
                        double averageStress, double averageMood, double averageBurnout) {
        this.sessionCount = sessionCount;
        this.completedCount = completedCount;
        this.recoverySeconds = recoverySeconds;
        this.studyMinutes = studyMinutes;
        this.averageStress = averageStress;
        this.averageMood = averageMood;
        this.averageBurnout = averageBurnout;
    }

    public int getSessionCount() { return sessionCount; }
    public int getCompletedCount() { return completedCount; }
    public int getRecoverySeconds() { return recoverySeconds; }
    public int getStudyMinutes() { return studyMinutes; }
    public double getAverageStress() { return averageStress; }
    public double getAverageMood() { return averageMood; }
    public double getAverageBurnout() { return averageBurnout; }
}
