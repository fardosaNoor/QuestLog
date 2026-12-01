package ca.sfu.QuestLog;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

// Epic 3: a task a student wants to get done, optionally linked to a course.
@Entity
public class Task {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private Instant dueAt;

    @ManyToOne
    @JoinColumn(name = "course_id")
    private Course course;

    private Double estimateHours;

    @Column(nullable = false)
    private boolean done;

    @Column(nullable = false)
    private String studentEmail;

    private Instant completedAt;

    
    @Column(nullable = false)
    private boolean rewardsClaimed = false;
    // Id of the matching event on the student's Google Calendar, or null if it hasn't been added there.
    private String googleEventId;

    // When the "due within 24 hours" email went out, or null if it hasn't been sent.
    private Instant reminderSentAt;

    protected Task() {}

    public Task(String title, Instant dueAt, Course course,
                Double estimateHours, String studentEmail) {
        this.title = title;
        this.dueAt = dueAt;
        this.course = course;
        this.estimateHours = estimateHours;
        this.studentEmail = studentEmail;
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public Instant getDueAt() {
        return dueAt;
    }

    public Course getCourse() {
        return course;
    }

    public Double getEstimateHours() {
        return estimateHours;
    }

    public boolean isDone() {
        return done;
    }

    public String getStudentEmail() {
        return studentEmail;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void toggleDone() {
        this.done = !this.done;

        if (this.done) {
            this.completedAt = Instant.now();
        } else {
            this.completedAt = null;
        }
    }

    public boolean isRewardsClaimed() {
        return rewardsClaimed;
    }

    public void setRewardsClaimed(boolean rewardsClaimed) {
        this.rewardsClaimed = rewardsClaimed;
    }

    public String getGoogleEventId() {
        return googleEventId;
    }

    public void setGoogleEventId(String googleEventId) {
        this.googleEventId = googleEventId;
    }

    public Instant getReminderSentAt() {
        return reminderSentAt;
    }

    public void markReminderSent(Instant when) {
        this.reminderSentAt = when;
    }
}
