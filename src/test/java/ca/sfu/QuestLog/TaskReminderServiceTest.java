package ca.sfu.QuestLog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

// Reminder emails for tasks due in the next 24 hours (Resend itself is mocked).
class TaskReminderServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-30T18:00:00Z");

    private TaskRepository tasks;
    private AppUserRepository users;
    private ResendEmailService email;
    private TaskReminderService reminders;

    @BeforeEach
    void setUp() {
        tasks = mock(TaskRepository.class);
        users = mock(AppUserRepository.class);
        email = mock(ResendEmailService.class);
        reminders = new TaskReminderService(tasks, users, email);
        when(email.isConfigured()).thenReturn(true);
        when(users.findByEmail(anyString())).thenReturn(Optional.empty());
    }

    private Task task(String title, String owner, Duration fromNow) {
        return new Task(title, NOW.plus(fromNow), null, null, owner);
    }

    private void dueSoon(Task... found) {
        when(tasks.findByDoneFalseAndReminderSentAtIsNullAndDueAtBetween(NOW, NOW.plus(Duration.ofHours(24))))
                .thenReturn(new ArrayList<>(List.of(found)));
    }

    @Test
    void emailsTheStudentsLoginEmailAndMarksTheTask() {
        Task essay = task("Essay", "ana@sfu.ca", Duration.ofHours(5));
        dueSoon(essay);
        when(users.findByEmail("ana@sfu.ca"))
                .thenReturn(Optional.of(new AppUser("Ana", "ana@sfu.ca", "pw")));

        assertEquals(1, reminders.sendDueSoonReminders(NOW));

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(email).send(eq("ana@sfu.ca"), eq("Due soon: Essay"), body.capture());
        assertTrue(body.getValue().startsWith("Hi Ana,"));
        String due = java.time.format.DateTimeFormatter.ofPattern("EEE MMM d, h:mm a", java.util.Locale.ENGLISH)
                .format(essay.getDueAt().atZone(java.time.ZoneId.of("America/Vancouver")));
        assertTrue(body.getValue().contains("Essay, due " + due), body.getValue());
        assertEquals(NOW, essay.getReminderSentAt());
    }

    @Test
    void oneEmailPerStudentListingAllTheirTasks() {
        dueSoon(task("Lab", "ana@sfu.ca", Duration.ofHours(20)),
                task("Quiz", "ana@sfu.ca", Duration.ofHours(2)),
                task("Reading", "ben@sfu.ca", Duration.ofHours(10)));

        assertEquals(2, reminders.sendDueSoonReminders(NOW));

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(email).send(eq("ana@sfu.ca"), eq("You have 2 tasks due in the next 24 hours"), body.capture());
        // Soonest first.
        assertTrue(body.getValue().indexOf("Quiz") < body.getValue().indexOf("Lab"));
        verify(email).send(eq("ben@sfu.ca"), eq("Due soon: Reading"), anyString());
    }

    @Test
    void failedSendLeavesTaskUnmarkedSoItRetries() {
        Task essay = task("Essay", "ana@sfu.ca", Duration.ofHours(5));
        dueSoon(essay);
        doThrow(new IllegalStateException("network")).when(email).send(anyString(), anyString(), anyString());

        assertEquals(0, reminders.sendDueSoonReminders(NOW));
        assertNull(essay.getReminderSentAt());
        verify(tasks, never()).saveAll(any());
    }

    @Test
    void doesNothingWithoutAnApiKey() {
        when(email.isConfigured()).thenReturn(false);

        assertEquals(0, reminders.sendDueSoonReminders(NOW));
        verify(tasks, never()).findByDoneFalseAndReminderSentAtIsNullAndDueAtBetween(any(), any());
        verify(email, never()).send(anyString(), anyString(), anyString());
    }

    // ---- Immediate reminder when a task is created ----

    @Test
    void newTaskDueWithin24HoursIsEmailedRightAway() {
        Task quiz = task("Quiz", "ana@sfu.ca", Duration.ofHours(3));

        assertTrue(reminders.remindIfDueSoon(quiz, NOW));

        verify(email).send(eq("ana@sfu.ca"), eq("Due soon: Quiz"), anyString());
        assertEquals(NOW, quiz.getReminderSentAt());
        verify(tasks).saveAll(List.of(quiz));
    }

    @Test
    void newTaskDueLaterIsLeftForTheScheduledRun() {
        Task project = task("Project", "ana@sfu.ca", Duration.ofHours(30));

        assertFalse(reminders.remindIfDueSoon(project, NOW));
        verify(email, never()).send(anyString(), anyString(), anyString());
        assertNull(project.getReminderSentAt());
    }

    @Test
    void newTaskAlreadyOverdueIsNotEmailed() {
        assertFalse(reminders.remindIfDueSoon(task("Old", "ana@sfu.ca", Duration.ofHours(-1)), NOW));
        verify(email, never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void immediateSendFailureDoesNotThrowAndLeavesTaskForRetry() {
        Task quiz = task("Quiz", "ana@sfu.ca", Duration.ofHours(3));
        doThrow(new IllegalStateException("network")).when(email).send(anyString(), anyString(), anyString());

        assertFalse(reminders.remindIfDueSoon(quiz, NOW));
        assertNull(quiz.getReminderSentAt());
    }

    @Test
    void noImmediateEmailWithoutAnApiKey() {
        when(email.isConfigured()).thenReturn(false);

        assertFalse(reminders.remindIfDueSoon(task("Quiz", "ana@sfu.ca", Duration.ofHours(3)), NOW));
        verify(email, never()).send(anyString(), anyString(), anyString());
    }
}
