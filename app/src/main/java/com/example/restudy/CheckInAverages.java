package com.example.restudy;

/**
 * Average check-in answers over a period (see DatabaseHelper.getAverages()).
 * "Before" = check-in before the lockdown, "after" = check-in after it.
 * An average is -1 when there are no answers for it.
 */
public class CheckInAverages {

    private final int sessionCount;
    private final int loggedCount; // sessions with at least one "before" answer
    private final double beforeStress, beforeMood, beforeBurnout;
    private final double afterStress, afterMood, afterBurnout;

    public CheckInAverages(int sessionCount, int loggedCount,
                           double beforeStress, double beforeMood, double beforeBurnout,
                           double afterStress, double afterMood, double afterBurnout) {
        this.sessionCount = sessionCount;
        this.loggedCount = loggedCount;
        this.beforeStress = beforeStress;
        this.beforeMood = beforeMood;
        this.beforeBurnout = beforeBurnout;
        this.afterStress = afterStress;
        this.afterMood = afterMood;
        this.afterBurnout = afterBurnout;
    }

    public int getSessionCount() { return sessionCount; }
    public int getLoggedCount() { return loggedCount; }
    public double getBeforeStress() { return beforeStress; }
    public double getBeforeMood() { return beforeMood; }
    public double getBeforeBurnout() { return beforeBurnout; }
    public double getAfterStress() { return afterStress; }
    public double getAfterMood() { return afterMood; }
    public double getAfterBurnout() { return afterBurnout; }

    /** The six averages in chart order: stress, mood, burnout (before, after for each). */
    public double[] toChartValues() {
        return new double[]{beforeStress, afterStress, beforeMood, afterMood, beforeBurnout, afterBurnout};
    }
}
