package ca.sfu.QuestLog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;

@Entity
public class UserProfile {

    @Id
    private Long userId;

    @Column(nullable = false)
    private int streakGoal = 7;
        
    @Column(nullable = false)
    private boolean firstQuestEarned = false;

    @Column(nullable = false)
    private boolean sevenDayStreakEarned = false;

    @Column(nullable = false)
    private boolean taskMasterEarned = false;


    protected UserProfile() {
    }

    public UserProfile(Long userId) {
        this.userId = userId;
    }

    public Long getUserId() {
        return userId;
    }

    public int getStreakGoal() {
        return streakGoal;
    }

    public void setStreakGoal(int streakGoal) {
        this.streakGoal = streakGoal;
    }


    public boolean isFirstQuestEarned() {
        return firstQuestEarned;
    }

    public void setFirstQuestEarned(boolean earned) {
        this.firstQuestEarned = earned;
    }

    public boolean isSevenDayStreakEarned() {
        return sevenDayStreakEarned;
    }

    public void setSevenDayStreakEarned(boolean earned) {
        this.sevenDayStreakEarned = earned;
    }

    public boolean isTaskMasterEarned() {
        return taskMasterEarned;
    }

    public void setTaskMasterEarned(boolean earned) {
        this.taskMasterEarned = earned;
    }
}