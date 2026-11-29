package ca.sfu.QuestLog;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BadgeCalculatorTest { 
        @Test
        void firstQuestIsLockedWhenNoTasksCompleted() {
        boolean result = BadgeCalculator.hasFirstQuest(0);

        assertFalse(result);
        }

        @Test
        void firstQuestUnlocksAfterOneTask() {
        boolean result = BadgeCalculator.hasFirstQuest(1);

        assertTrue(result);
        }

        @Test
        void firstQuestRemainsUnlockedAfterMultipleTasks() {
        boolean result = BadgeCalculator.hasFirstQuest(5);

        assertTrue(result);
        }

        @Test
        void sevenDayStreakBadgeUnlocksAtSeven() {
        assertFalse(BadgeCalculator.hasSevenDayStreak(6));
        assertTrue(BadgeCalculator.hasSevenDayStreak(7));
        }

        @Test
        void taskMasterBadgeUnlocksAtTenTasks() {
        assertFalse(BadgeCalculator.hasTaskMaster(9));
        assertTrue(BadgeCalculator.hasTaskMaster(10));
        }
}
