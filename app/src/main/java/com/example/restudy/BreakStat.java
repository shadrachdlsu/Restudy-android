package com.example.restudy;

/** How much one kind of quick reset changed mood on average (see DatabaseHelper.getBreakStats()). */
public class BreakStat {

    private final String resetName;    // Breathe, Water, Music or "No quick reset"
    private final double averageMoodChange;
    private final int timesUsed;

    public BreakStat(String resetName, double averageMoodChange, int timesUsed) {
        this.resetName = resetName;
        this.averageMoodChange = averageMoodChange;
        this.timesUsed = timesUsed;
    }

    public String getResetName() { return resetName; }
    public double getAverageMoodChange() { return averageMoodChange; }
    public int getTimesUsed() { return timesUsed; }
}
