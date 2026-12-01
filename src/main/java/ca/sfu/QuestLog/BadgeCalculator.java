package ca.sfu.QuestLog;

import java.util.ArrayList;
import java.util.List;

public class BadgeCalculator {

    public static List<String> getUnlockedBadges(
            int currentStreak,
            int completedTasks) {

        List<String> badges = new ArrayList<>();

        if (completedTasks >= 1) {
            badges.add("First Quest");
        }

        if (currentStreak >= 7) {
            badges.add("7-Day Streak");
        }

        if (completedTasks >= 10) {
            badges.add("Task Master");
        }

        return badges;
    }

    public static boolean hasFirstQuest(long completedCount) {
        return completedCount >= 1;
    }

    public static boolean hasSevenDayStreak(int currentStreak) {
        return currentStreak >= 7;
    }

    public static boolean hasTaskMaster(long completedCount) {
        return completedCount >= 10;
    }
}
