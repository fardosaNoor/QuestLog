package ca.sfu.QuestLog;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

// Adding/deleting a task keeps the student's Google Calendar in step (Google itself is mocked).
class TaskGoogleSyncTest {

    private static final String EMAIL = "a@b.com";
    private static final ZoneId ZONE = ZoneId.of("America/Vancouver");

    private TaskRepository tasks;
    private GoogleCalendarService google;
    private TaskReminderService reminders;
    private PlannerController controller;
    private final Authentication auth = new TestingAuthenticationToken(EMAIL, "pw");

    @BeforeEach
    void setUp() {
        tasks = mock(TaskRepository.class);
        google = mock(GoogleCalendarService.class);
        reminders = mock(TaskReminderService.class);
        controller = new PlannerController(tasks, mock(CourseRepository.class),
                mock(CalendarEventRepository.class), google, reminders,
                mock(AppUserRepository.class));
        ReflectionTestUtils.setField(controller, "zoneName", ZONE.getId());
        when(tasks.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private Task savedTask() {
        ArgumentCaptor<Task> saved = ArgumentCaptor.forClass(Task.class);
        verify(tasks, org.mockito.Mockito.atLeastOnce()).save(saved.capture());
        return saved.getValue();
    }

    @Test
    void connectedStudentGetsTheTaskOnGoogleCalendar() {
        when(google.isConnected(EMAIL)).thenReturn(true);
        when(google.createEvent(eq(EMAIL), anyString(), any(), any())).thenReturn("g-123");

        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
        controller.addTask(auth, "Assignment 2", "2026-12-04T23:59", null, null, redirect);

        Instant due = LocalDateTime.of(2026, 12, 4, 23, 59).atZone(ZONE).toInstant();
        verify(google).createEvent(EMAIL, "Due: Assignment 2", due.minusSeconds(30 * 60), due);
        assertEquals("g-123", savedTask().getGoogleEventId());
        assertNull(redirect.getFlashAttributes().get("taskError"));
    }

    @Test
    void notConnectedMeansNoGoogleCall() {
        when(google.isConnected(EMAIL)).thenReturn(false);

        controller.addTask(auth, "Assignment 2", "2026-12-04T23:59", null, null,
                new RedirectAttributesModelMap());

        verify(google, never()).createEvent(anyString(), anyString(), any(), any());
        assertNull(savedTask().getGoogleEventId());
    }

    @Test
    void addingATaskChecksForAnImmediateReminder() {
        controller.addTask(auth, "Quiz", "2026-12-04T23:59", null, null, new RedirectAttributesModelMap());

        Task saved = savedTask();
        verify(reminders).remindIfDueSoon(saved);
    }

    @Test
    void googleFailureStillSavesTheTaskAndWarns() {
        when(google.isConnected(EMAIL)).thenReturn(true);
        when(google.createEvent(anyString(), anyString(), any(), any()))
                .thenThrow(new IllegalStateException("403 insufficient scope"));

        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
        String view = controller.addTask(auth, "Lab 4", "2026-12-04T10:00", null, null, redirect);

        assertEquals("redirect:/planner", view);
        assertEquals("Lab 4", savedTask().getTitle());
        assertNull(savedTask().getGoogleEventId());
        assertEquals("Task added!", redirect.getFlashAttributes().get("taskMessage"));
        assertTrue(String.valueOf(redirect.getFlashAttributes().get("taskError"))
                .contains("couldn't be added to Google Calendar"));
    }

    @Test
    void deletingATaskRemovesItsGoogleEvent() {
        Task task = new Task("Lab 4", Instant.now(), null, null, EMAIL);
        task.setGoogleEventId("g-123");
        when(tasks.findByIdAndStudentEmail(7L, EMAIL)).thenReturn(Optional.of(task));
        when(google.isConnected(EMAIL)).thenReturn(true);

        controller.deleteTask(auth, 7L);

        verify(google).deleteEvent(EMAIL, "g-123");
        verify(tasks).delete(task);
    }

    // ---- Deleting on Google Calendar removes the task here ----

    private Task linkedTask(String title, String eventId) {
        Task t = new Task(title, Instant.now(), null, null, EMAIL);
        t.setGoogleEventId(eventId);
        return t;
    }

    @Test
    void taskDeletedOnGoogleIsRemovedFromThePlanner() {
        Task kept = linkedTask("Lab 4", "g-1");
        Task gone = linkedTask("Quiz", "g-2");
        Task notOnGoogle = new Task("Reading", Instant.now(), null, null, EMAIL);
        when(google.isConnected(EMAIL)).thenReturn(true);
        when(tasks.findByStudentEmail(EMAIL)).thenReturn(java.util.List.of(kept, gone, notOnGoogle));
        when(google.deletedTaskEventIds(EMAIL)).thenReturn(java.util.Set.of("g-2", "g-unrelated"));

        assertEquals(1, controller.removeTasksDeletedOnGoogle(EMAIL));
        verify(tasks).deleteAll(java.util.List.of(gone));
    }

    @Test
    void nothingIsRemovedWhenGoogleCantBeReached() {
        when(google.isConnected(EMAIL)).thenReturn(true);
        when(tasks.findByStudentEmail(EMAIL)).thenReturn(java.util.List.of(linkedTask("Lab 4", "g-1")));
        when(google.deletedTaskEventIds(EMAIL)).thenThrow(new IllegalStateException("network"));

        assertEquals(0, controller.removeTasksDeletedOnGoogle(EMAIL));
        verify(tasks, never()).deleteAll(any());
    }

    @Test
    void noGoogleCallWhenNotConnected() {
        when(google.isConnected(EMAIL)).thenReturn(false);

        assertEquals(0, controller.removeTasksDeletedOnGoogle(EMAIL));
        verify(google, never()).deletedTaskEventIds(anyString());
    }

    @Test
    void taskIsDeletedEvenIfGoogleDeleteFails() {
        Task task = new Task("Lab 4", Instant.now(), null, null, EMAIL);
        task.setGoogleEventId("g-123");
        when(tasks.findByIdAndStudentEmail(7L, EMAIL)).thenReturn(Optional.of(task));
        when(google.isConnected(EMAIL)).thenReturn(true);
        doThrow(new IllegalStateException("network")).when(google).deleteEvent(EMAIL, "g-123");

        controller.deleteTask(auth, 7L);

        verify(tasks).delete(task);
    }
}
