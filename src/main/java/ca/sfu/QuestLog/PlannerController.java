
package ca.sfu.QuestLog;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.transaction.annotation.Transactional;


import jakarta.servlet.http.HttpSession;

// Epic 3: Calendar and Task Management (tasks, urgency, Google Calendar, study plan).
@Controller
public class PlannerController {

    private static final Logger log = LoggerFactory.getLogger(PlannerController.class);

    private static final int CALENDAR_DAYS = 14;
    // A task shows on Google Calendar as a 30-minute block ending at its due time.
    private static final Duration TASK_EVENT_LENGTH = Duration.ofMinutes(30);
    private static final DateTimeFormatter DUE_FORMAT =
            DateTimeFormatter.ofPattern("EEE MMM d, h:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter DAY_FORMAT =
            DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.ENGLISH);
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);

    // What the template needs to render.
    public record TaskRow(Task task, Urgency urgency, String dueLabel) {}
    public record CalRow(String time, String title, String source) {}
    public record DayGroup(String label, List<CalRow> rows) {}
    public record PlanRow(StudyPlanner.PlanItem item, String dueLabel) {}
    public record EventRow(CalendarEvent event, String whenLabel) {}

    private final TaskRepository taskRepository;
    private final CourseRepository courseRepository;
    private final CalendarEventRepository eventRepository;
    private final GoogleCalendarService google;
    private final TaskReminderService reminders;
    private final AppUserRepository userRepository;

    @Value("${PLANNER_ZONE:America/Vancouver}")
    private String zoneName;

    public PlannerController(TaskRepository taskRepository,
                             CourseRepository courseRepository,
                             CalendarEventRepository eventRepository,
                             GoogleCalendarService google,
                             TaskReminderService reminders,
                             AppUserRepository userRepository) {
        this.taskRepository = taskRepository;
        this.courseRepository = courseRepository;
        this.eventRepository = eventRepository;
        this.google = google;
        this.reminders = reminders;
        this.userRepository = userRepository;
    }

    // ---------------- Planner page ----------------

    @GetMapping("/planner")
    public String planner(Authentication authentication,
                          @RequestParam(required = false) String plan,
                          Model model) {

        String email = authentication.getName();
        AppUser user = userRepository.findByEmail(email).orElseThrow();
        model.addAttribute("theme", user.getTheme());

        ZoneId zone = ZoneId.of(zoneName);
        Instant now = Instant.now();

        int removed = removeTasksDeletedOnGoogle(email);
        if (removed > 0 && !model.containsAttribute("taskMessage")) {
            model.addAttribute("taskMessage", removed == 1
                    ? "1 task was deleted on Google Calendar, so it was removed here too."
                    : removed + " tasks were deleted on Google Calendar, so they were removed here too.");
        }

        List<Task> tasks = taskRepository.findByStudentEmail(email);

        // Tasks: unfinished first, closest due date first (overdue ends up on top).
        List<TaskRow> rows = tasks.stream()
                .sorted(Comparator.comparing(Task::isDone).thenComparing(Task::getDueAt))
                .map(t -> new TaskRow(t, Urgency.of(t.getDueAt(), now), format(t.getDueAt(), zone)))
                .toList();

        model.addAttribute("rows", rows);
        model.addAttribute("events", eventRepository.findByStudentEmailOrderByStartAtAsc(email).stream()
                .map(e -> new EventRow(e, whenLabel(e.getStartAt(), e.getEndAt(), zone)))
                .toList());
        model.addAttribute("courses", courseRepository.findByStudentEmailOrderByCodeAsc(email));
        model.addAttribute("configured", google.isConfigured());
        model.addAttribute("connected", google.isConnected(email));

        // Merged calendar: Google (or sample) events + QuestLog events + task due dates.
        try {
            model.addAttribute("days", groupByDay(calendarItems(email, zone, now), zone));
        } catch (Exception e) {
            model.addAttribute("calendarError",
                    "Could not load Google Calendar events. Try disconnecting and reconnecting.");
            model.addAttribute("days", List.<DayGroup>of());
        }

        if (plan != null) {
            List<PlanRow> planRows = StudyPlanner.build(tasks, zone, now).stream()
                    .map(p -> new PlanRow(p, format(p.due(), zone)))
                    .toList();
            model.addAttribute("plan", planRows);
        }

        return "planner";
    }

    // ---------------- Tasks ----------------

    @PostMapping("/tasks")
    public String addTask(Authentication authentication,
                          @RequestParam String title,
                          @RequestParam String due,
                          @RequestParam(required = false) String courseId,
                          @RequestParam(required = false) String estimateHours,
                          RedirectAttributes redirect) {

        String email = authentication.getName();
        title = title.trim();

        if (title.isBlank()) {
            return fail(redirect, "Please enter a task title.");
        }
        if (title.length() > 120) {
            return fail(redirect, "Task title must be 120 characters or fewer.");
        }

        Instant dueAt;
        try {
            dueAt = LocalDateTime.parse(due.trim()).atZone(ZoneId.of(zoneName)).toInstant();
        } catch (DateTimeParseException e) {
            return fail(redirect, "Please choose a valid due date.");
        }

        Course course = null;
        if (courseId != null && !courseId.isBlank()) {
            try {
                long id = Long.parseLong(courseId.trim());
                course = courseRepository.findByStudentEmailOrderByCodeAsc(email).stream()
                        .filter(c -> c.getId() == id)
                        .findFirst()
                        .orElse(null);
            } catch (NumberFormatException ignored) {
                // falls through to the error below
            }
            if (course == null) {
                return fail(redirect, "Selected course was not found.");
            }
        }

        Double hours = null;
        if (estimateHours != null && !estimateHours.isBlank()) {
            try {
                hours = Double.parseDouble(estimateHours.trim());
            } catch (NumberFormatException e) {
                return fail(redirect, "Estimated hours must be a number.");
            }
            if (hours <= 0 || hours > 200) {
                return fail(redirect, "Estimated hours must be between 0 and 200.");
            }
        }

        Task task = taskRepository.save(new Task(title, dueAt, course, hours, email));
        redirect.addFlashAttribute("taskMessage", "Task added!");

        // Also put the deadline on the student's Google Calendar, if they connected it.
        // The task is already saved, so a Google problem only shows a warning.
        if (google.isConnected(email) && task.getGoogleEventId() == null) {
            try {
                String courseCode = course != null ? " (" + course.getCode() + ")" : "";
                String eventId = google.createEvent(email, "Due: " + title + courseCode,
                        dueAt.minus(TASK_EVENT_LENGTH), dueAt);
                task.setGoogleEventId(eventId);
                taskRepository.save(task);
            } catch (Exception e) {
                log.warn("Could not add task {} to Google Calendar", task.getId(), e);
                redirect.addFlashAttribute("taskError",
                        "Task added, but it couldn't be added to Google Calendar. "
                        + "Try disconnecting and reconnecting Google Calendar.");
            }
        }

        // Due within 24 hours? Email the reminder now rather than at the next scheduled run.
        reminders.remindIfDueSoon(task);

        return "redirect:/planner";
    }

    @PostMapping("/tasks/{id}/toggle")
    @Transactional
    public String toggleTask(
            Authentication authentication,
            @PathVariable Long id) {

        taskRepository.findByIdAndStudentEmail(
                id, authentication.getName()
        ).ifPresent(task -> {

            task.toggleDone();

            // Give rewards only for the first completion
            if (task.isDone() && !task.isRewardsClaimed()) {

                AppUser user = userRepository
                        .findByEmail(authentication.getName())
                        .orElseThrow();

                // Coin Booster from the shop doubles the coins for 24 hours
                int coinReward = 5;
                LocalDateTime now = LocalDateTime.now(ZoneId.of("America/Vancouver"));
                if (user.getBoostUntil() != null && user.getBoostUntil().isAfter(now)) {
                    coinReward = coinReward * 2;
                }

                user.setXp(user.getXp() + 10);
                user.setCoins(user.getCoins() + coinReward);

                task.setRewardsClaimed(true);

                userRepository.save(user);
            }

            taskRepository.save(task);
        });
        return "redirect:/planner";
    }

    @PostMapping("/tasks/{id}/delete")
    public String deleteTask(Authentication authentication, @PathVariable Long id) {
        String email = authentication.getName();
        taskRepository.findByIdAndStudentEmail(id, email).ifPresent(task -> {
            // Remove its Google Calendar copy too, so the deadline doesn't linger there.
            if (task.getGoogleEventId() != null && google.isConnected(email)) {
                try {
                    google.deleteEvent(email, task.getGoogleEventId());
                } catch (Exception e) {
                    log.warn("Could not remove task {} from Google Calendar", task.getId(), e);
                }
            }
            taskRepository.delete(task);
        });
        return "redirect:/planner";
    }

    // ---------------- Events ----------------

    @PostMapping("/events")
    public String addEvent(Authentication authentication,
                           @RequestParam String title,
                           @RequestParam String start,
                           @RequestParam(required = false) String end,
                           @RequestParam(required = false) String repeat,
                           @RequestParam(required = false) List<String> repeatDays,
                           RedirectAttributes redirect) {

        ZoneId zone = ZoneId.of(zoneName);
        title = title.trim();

        if (title.isBlank()) {
            return fail(redirect, "Please enter an event title.");
        }
        if (title.length() > 120) {
            return fail(redirect, "Event title must be 120 characters or fewer.");
        }

        Instant startAt;
        try {
            startAt = LocalDateTime.parse(start.trim()).atZone(zone).toInstant();
        } catch (DateTimeParseException e) {
            return fail(redirect, "Please choose a valid start date and time.");
        }

        Instant endAt = null;
        if (end != null && !end.isBlank()) {
            try {
                endAt = LocalDateTime.parse(end.trim()).atZone(zone).toInstant();
            } catch (DateTimeParseException e) {
                return fail(redirect, "Please choose a valid end date and time.");
            }
            if (!endAt.isAfter(startAt)) {
                return fail(redirect, "The event must end after it starts.");
            }
        }

        Recurrence recurrence = Recurrence.NONE;
        if (repeat != null && !repeat.isBlank()) {
            try {
                recurrence = Recurrence.valueOf(repeat.trim());
            } catch (IllegalArgumentException e) {
                return fail(redirect, "Please choose a valid repeat option.");
            }
        }

        // Weekdays only apply to "Daily"; they are ignored for the other options.
        Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        if (recurrence == Recurrence.DAILY && repeatDays != null) {
            try {
                for (String d : repeatDays) {
                    days.add(DayOfWeek.valueOf(d.trim()));
                }
            } catch (IllegalArgumentException e) {
                return fail(redirect, "Please choose valid days of the week.");
            }
            if (days.size() > Recurrence.MAX_DAILY_DAYS) {
                return fail(redirect, "Choose at most " + Recurrence.MAX_DAILY_DAYS
                        + " days, or none to repeat every day.");
            }
        }

        eventRepository.save(new CalendarEvent(title, startAt, endAt, recurrence, days,
                authentication.getName()));
        redirect.addFlashAttribute("taskMessage", "Event added!");
        return "redirect:/planner";
    }

    @PostMapping("/events/{id}/delete")
    public String deleteEvent(Authentication authentication, @PathVariable Long id) {
        eventRepository.findByIdAndStudentEmail(id, authentication.getName())
                .ifPresent(eventRepository::delete);
        return "redirect:/planner";
    }

    // ---------------- Google Calendar connection ----------------

    @GetMapping("/auth/google")
    public String connectGoogle(HttpSession session, RedirectAttributes redirect) {
        if (!google.isConfigured()) {
            return fail(redirect, "Google Calendar is not set up on this server yet.");
        }
        String state = UUID.randomUUID().toString();
        session.setAttribute("googleOAuthState", state);
        return "redirect:" + google.authUrl(state);
    }

    @GetMapping("/auth/google/callback")
    public String googleCallback(Authentication authentication,
                                 HttpSession session,
                                 @RequestParam(required = false) String code,
                                 @RequestParam(required = false) String state,
                                 @RequestParam(required = false) String error,
                                 RedirectAttributes redirect) {

        Object expected = session.getAttribute("googleOAuthState");
        session.removeAttribute("googleOAuthState");

        if (error != null || code == null) {
            return fail(redirect, "Google Calendar was not connected.");
        }
        if (expected == null || !expected.equals(state)) {
            return fail(redirect, "Google sign-in could not be verified. Please try again.");
        }

        try {
            google.handleCallback(authentication.getName(), code);
            redirect.addFlashAttribute("taskMessage", "Google Calendar connected!");
        } catch (Exception e) {
            return fail(redirect, "Could not connect Google Calendar. Please try again.");
        }
        return "redirect:/planner";
    }

    @PostMapping("/calendar/disconnect")
    public String disconnectGoogle(Authentication authentication) {
        google.disconnect(authentication.getName());
        return "redirect:/planner";
    }

    // ---------------- Shared calendar data ----------------
    // Epic 1 (course conflict checking) can use this same merged data.

    @GetMapping("/api/calendar/events")
    @ResponseBody
    public List<CalendarItem> calendarEvents(Authentication authentication) {
        return calendarItems(authentication.getName(), ZoneId.of(zoneName), Instant.now());
    }

    // ---------------- Helpers ----------------

    // Two-way sync: if the student deleted a task's event on Google Calendar, delete the task here.
    // Returns how many tasks were removed. Any Google problem just skips the sync for this visit.
    int removeTasksDeletedOnGoogle(String email) {
        if (!google.isConnected(email)) {
            return 0;
        }
        List<Task> linked = taskRepository.findByStudentEmail(email).stream()
                .filter(t -> t.getGoogleEventId() != null)
                .toList();
        if (linked.isEmpty()) {
            return 0;
        }

        Set<String> deletedOnGoogle;
        try {
            deletedOnGoogle = google.deletedTaskEventIds(email);
        } catch (Exception e) {
            log.warn("Could not check Google Calendar for deleted tasks", e);
            return 0;
        }

        List<Task> toRemove = linked.stream()
                .filter(t -> deletedOnGoogle.contains(t.getGoogleEventId()))
                .toList();
        taskRepository.deleteAll(toRemove);
        return toRemove.size();
    }

    private List<CalendarItem> calendarItems(String email, ZoneId zone, Instant now) {
        Instant from = now.atZone(zone).toLocalDate().atStartOfDay(zone).toInstant();
        Instant to = from.plusSeconds(CALENDAR_DAYS * 24L * 3600L);

        List<CalendarItem> items = new ArrayList<>(google.events(email, from, to, zone));

        for (CalendarEvent e : eventRepository.findByStudentEmailOrderByStartAtAsc(email)) {
            for (CalendarEvent.Occurrence o : e.occurrencesBetween(from, to, zone)) {
                Instant end = o.end() != null ? o.end() : o.start();
                items.add(new CalendarItem(e.getTitle(), o.start(), end, false, "event"));
            }
        }

        for (Task t : taskRepository.findByStudentEmail(email)) {
            if (!t.getDueAt().isBefore(from) && !t.getDueAt().isAfter(to)) {
                String course = t.getCourse() != null ? " (" + t.getCourse().getCode() + ")" : "";
                items.add(new CalendarItem(t.getTitle() + course, t.getDueAt(), t.getDueAt(), false, "task"));
            }
        }

        items.sort(Comparator.comparing(CalendarItem::start));
        return items;
    }

    private List<DayGroup> groupByDay(List<CalendarItem> items, ZoneId zone) {
        TreeMap<LocalDate, List<CalRow>> byDay = new TreeMap<>();
        for (CalendarItem i : items) {
            LocalDate day = i.start().atZone(zone).toLocalDate();
            String time = i.allDay() ? "All day" : TIME_FORMAT.format(i.start().atZone(zone));
            // QuestLog events show their time range, e.g. "10:00 AM – 11:20 AM".
            if ("event".equals(i.source()) && i.end().isAfter(i.start())) {
                time += " – " + TIME_FORMAT.format(i.end().atZone(zone));
            }
            byDay.computeIfAbsent(day, d -> new ArrayList<>())
                    .add(new CalRow(time, i.title(), i.source()));
        }
        List<DayGroup> groups = new ArrayList<>();
        byDay.forEach((day, rows) -> groups.add(new DayGroup(DAY_FORMAT.format(day), rows)));
        return groups;
    }

    private String format(Instant instant, ZoneId zone) {
        return DUE_FORMAT.format(instant.atZone(zone));
    }

    // "Mon Nov 16, 10:00 AM – 11:20 AM", or the full end date if it ends on another day.
    private String whenLabel(Instant start, Instant end, ZoneId zone) {
        String label = format(start, zone);
        if (end == null) {
            return label;
        }
        boolean sameDay = start.atZone(zone).toLocalDate().equals(end.atZone(zone).toLocalDate());
        return label + " – " + (sameDay ? TIME_FORMAT.format(end.atZone(zone)) : format(end, zone));
    }

    private String fail(RedirectAttributes redirect, String message) {
        redirect.addFlashAttribute("taskError", message);
        return "redirect:/planner";
    }
}