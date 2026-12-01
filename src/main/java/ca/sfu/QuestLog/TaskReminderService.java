package ca.sfu.QuestLog;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

// Emails each student a list of their unfinished tasks due in the next 24 hours.
// Each task is only included in one email (tracked by Task.reminderSentAt).
@Service
public class TaskReminderService {

    private static final Logger log = LoggerFactory.getLogger(TaskReminderService.class);

    static final Duration WINDOW = Duration.ofHours(24);

    private static final DateTimeFormatter DUE_FORMAT =
            DateTimeFormatter.ofPattern("EEE MMM d, h:mm a", Locale.ENGLISH);

    private final TaskRepository tasks;
    private final AppUserRepository users;
    private final ResendEmailService email;

    @Value("${PLANNER_ZONE:America/Vancouver}")
    private String zoneName = "America/Vancouver";

    public TaskReminderService(TaskRepository tasks, AppUserRepository users, ResendEmailService email) {
        this.tasks = tasks;
        this.users = users;
        this.email = email;
    }

    // Runs every 15 minutes (configurable in ms with REMINDER_INTERVAL_MS), first run 1 minute after startup.
    @Scheduled(fixedDelayString = "${REMINDER_INTERVAL_MS:900000}", initialDelay = 60_000)
    public void sendDueSoonReminders() {
        sendDueSoonReminders(Instant.now());
    }

    // Returns how many emails were sent.
    int sendDueSoonReminders(Instant now) {
        if (!email.isConfigured()) {
            return 0;
        }

        List<Task> dueSoon = tasks.findByDoneFalseAndReminderSentAtIsNullAndDueAtBetween(now, now.plus(WINDOW));
        Map<String, List<Task>> byStudent = dueSoon.stream()
                .collect(Collectors.groupingBy(Task::getStudentEmail, TreeMap::new, Collectors.toList()));

        int sent = 0;
        for (Map.Entry<String, List<Task>> entry : byStudent.entrySet()) {
            if (trySend(entry.getKey(), entry.getValue(), now)) {
                sent++;
            }
        }
        return sent;
    }

    // Called right after a task is created: if it's due within 24 hours, email now
    // instead of waiting for the next scheduled run. Never throws.
    public boolean remindIfDueSoon(Task task) {
        return remindIfDueSoon(task, Instant.now());
    }

    boolean remindIfDueSoon(Task task, Instant now) {
        if (!email.isConfigured() || task.isDone() || task.getReminderSentAt() != null) {
            return false;
        }
        Instant due = task.getDueAt();
        if (due.isBefore(now) || due.isAfter(now.plus(WINDOW))) {
            return false;
        }
        return trySend(task.getStudentEmail(), new ArrayList<>(List.of(task)), now);
    }

    // Emails one student about these tasks and marks them reminded. On failure the tasks
    // stay unmarked so the next scheduled run tries again.
    private boolean trySend(String to, List<Task> studentTasks, Instant now) {
        studentTasks.sort(Comparator.comparing(Task::getDueAt));
        try {
            email.send(to, subject(studentTasks), body(to, studentTasks));
        } catch (RuntimeException e) {
            log.warn("Couldn't send task reminder to {}: {}", to, e.getMessage());
            return false;
        }
        studentTasks.forEach(t -> t.markReminderSent(now));
        tasks.saveAll(studentTasks);
        return true;
    }

    private String subject(List<Task> due) {
        return due.size() == 1
                ? "Due soon: " + due.get(0).getTitle()
                : "You have " + due.size() + " tasks due in the next 24 hours";
    }

    private String body(String to, List<Task> due) {
        ZoneId zone = ZoneId.of(zoneName);
        String name = users.findByEmail(to).map(AppUser::getName).orElse("there");

        StringBuilder text = new StringBuilder();
        text.append("Hi ").append(name).append(",\n\n");
        text.append("These tasks are due in the next 24 hours:\n\n");
        for (Task t : due) {
            text.append("  - ").append(t.getTitle());
            if (t.getCourse() != null) {
                text.append(" (").append(t.getCourse().getCode()).append(")");
            }
            text.append(", due ").append(DUE_FORMAT.format(t.getDueAt().atZone(zone))).append("\n");
        }
        text.append("\nGood luck!\nQuestLog\n");
        return text.toString();
    }
}
