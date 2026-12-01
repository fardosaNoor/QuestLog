
package ca.sfu.QuestLog;

import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;
import java.time.DayOfWeek;
import java.time.LocalTime;

@Controller
public class LoginController {

        private final AppUserRepository repository;
        private final CourseRepository courseRepository;
        private final CourseMeetingRepository courseMeetingRepository;
        private final PasswordEncoder passwordEncoder;

        public LoginController(
                        AppUserRepository repository,
                        CourseRepository courseRepository,
                        CourseMeetingRepository courseMeetingRepository,
                        PasswordEncoder passwordEncoder) {
                this.repository = repository;
                this.courseRepository = courseRepository;
                this.courseMeetingRepository = courseMeetingRepository;
                this.passwordEncoder = passwordEncoder;
        }

        @GetMapping("/login")
        public String login() {
                return "login";
        }

        @GetMapping("/dashboard")
        public String dashboard(
                        Authentication authentication,
                        Model model) {

                AppUser user = repository.findByEmail(authentication.getName()).orElseThrow();

                model.addAttribute("coins", user.getCoins());
                model.addAttribute("theme", user.getTheme());

                model.addAttribute(
                                "courses",
                                courseRepository.findByStudentEmailOrderByCodeAsc(
                                                authentication.getName()));

                return "dashboard";
        }

        @GetMapping("/courses/{id}/edit")
        public String showEditCourse(
                        @PathVariable Long id,
                        Authentication authentication,
                        Model model) {

                Course course = courseRepository
                                .findByIdAndStudentEmail(id, authentication.getName())
                                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

                model.addAttribute("course", course);

                model.addAttribute(
                                "meetings",
                                courseMeetingRepository
                                                .findByCourseIdOrderByDayOfWeekAscStartTimeAsc(course.getId()));

                return "edit-course";
        }

        @PostMapping("/courses/{id}/meetings")
        public String addCourseMeeting(
                        @PathVariable Long id,
                        @RequestParam DayOfWeek dayOfWeek,
                        @RequestParam String startTime,
                        @RequestParam String endTime,
                        @RequestParam String location,
                        Authentication authentication) {

                Course course = courseRepository
                                .findByIdAndStudentEmail(id, authentication.getName())
                                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

                LocalTime start = LocalTime.parse(startTime);
                LocalTime end = LocalTime.parse(endTime);
                location = location.trim();

                if (!end.isAfter(start) || location.isBlank()) {
                        return "redirect:/courses/" + id + "/edit?meetingError";
                }

                CourseMeeting meeting = new CourseMeeting(
                                course,
                                dayOfWeek,
                                start,
                                end,
                                location);

                courseMeetingRepository.save(meeting);

                return "redirect:/courses/" + id + "/edit?meetingAdded";
        }

        @PostMapping("/courses/{id}/meetings/{meetingId}/edit")
        public String updateCourseMeeting(
                        @PathVariable Long id,
                        @PathVariable Long meetingId,
                        @RequestParam DayOfWeek dayOfWeek,
                        @RequestParam String startTime,
                        @RequestParam String endTime,
                        @RequestParam String location,
                        Authentication authentication) {

                Course course = courseRepository
                                .findByIdAndStudentEmail(id, authentication.getName())
                                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

                CourseMeeting meeting = courseMeetingRepository
                                .findByIdAndCourseStudentEmail(
                                                meetingId, authentication.getName())
                                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

                if (!meeting.getCourse().getId().equals(course.getId())) {
                        throw new ResponseStatusException(HttpStatus.NOT_FOUND);
                }

                LocalTime start = LocalTime.parse(startTime);
                LocalTime end = LocalTime.parse(endTime);
                location = location.trim();

                if (!end.isAfter(start) || location.isBlank()) {
                        return "redirect:/courses/" + id + "/edit?meetingError";
                }

                meeting.setDayOfWeek(dayOfWeek);
                meeting.setStartTime(start);
                meeting.setEndTime(end);
                meeting.setLocation(location);

                courseMeetingRepository.save(meeting);

                return "redirect:/courses/" + id + "/edit?meetingUpdated";
        }

        @PostMapping("/courses/{id}/meetings/{meetingId}/delete")
        public String deleteCourseMeeting(
                        @PathVariable Long id,
                        @PathVariable Long meetingId,
                        Authentication authentication) {

                Course course = courseRepository
                                .findByIdAndStudentEmail(id, authentication.getName())
                                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

                CourseMeeting meeting = courseMeetingRepository
                                .findByIdAndCourseStudentEmail(
                                                meetingId, authentication.getName())
                                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

                if (!meeting.getCourse().getId().equals(course.getId())) {
                        throw new ResponseStatusException(HttpStatus.NOT_FOUND);
                }

                courseMeetingRepository.delete(meeting);

                return "redirect:/courses/" + id + "/edit?meetingDeleted";
        }

        @PostMapping("/courses/{id}/edit")
        public String updateCourse(
                        @PathVariable Long id,
                        @RequestParam String code,
                        @RequestParam String name,
                        @RequestParam String semester,
                        Authentication authentication) {

                Course course = courseRepository
                                .findByIdAndStudentEmail(id, authentication.getName())
                                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

                code = code.trim().toUpperCase();
                name = name.trim();
                semester = semester.trim();

                if (code.isBlank() || name.isBlank() || semester.isBlank()) {
                        return "redirect:/courses/" + id + "/edit?error";
                }

                course.setCode(code);
                course.setName(name);
                course.setSemester(semester);

                courseRepository.save(course);

                return "redirect:/dashboard?updated";
        }

        @PostMapping("/courses/{id}/delete")
        public String deleteCourse(
                        @PathVariable Long id,
                        Authentication authentication) {

                Course course = courseRepository
                                .findByIdAndStudentEmail(id, authentication.getName())
                                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

                courseRepository.delete(course);
                return "redirect:/dashboard?deleted";
        }

        @GetMapping("/courses/new")
        public String showAddCourse(
                        Authentication authentication,
                        Model model) {

                AppUser user = repository.findByEmail(authentication.getName()).orElseThrow();

                model.addAttribute("theme", user.getTheme());

                return "add-course";
        }

        @PostMapping("/courses")
        public String addCourse(
                        @RequestParam String code,
                        @RequestParam String name,
                        @RequestParam String semester,
                        Authentication authentication) {

                code = code.trim().toUpperCase();
                name = name.trim();
                semester = semester.trim();

                if (code.isBlank() || name.isBlank() || semester.isBlank()) {
                        return "redirect:/courses/new?error";
                }

                Course course = new Course(
                                code,
                                name,
                                semester,
                                authentication.getName());

                courseRepository.save(course);

                return "redirect:/dashboard?added";
        }

        @GetMapping("/register")
        public String showRegister() {
                return "register";
        }

        @PostMapping("/register")
        public String register(
                        @RequestParam String name,
                        @RequestParam String email,
                        @RequestParam String password,
                        @RequestParam String confirmPassword,
                        Model model) {

                name = name.trim();
                email = email.trim().toLowerCase();

                if (name.isBlank() || email.isBlank()
                                || password.isBlank()) {
                        model.addAttribute(
                                        "error", "Please fill in all fields.");
                        return "register";
                }

                if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
                        model.addAttribute(
                                        "error", "Enter a valid email address.");
                        return "register";
                }

                if (password.length() < 8) {
                        model.addAttribute(
                                        "error", "Password must be at least 8 characters.");
                        return "register";
                }

                if (!password.equals(confirmPassword)) {
                        model.addAttribute(
                                        "error", "Passwords do not match.");
                        return "register";
                }

                if (repository.existsByEmail(email)) {
                        model.addAttribute(
                                        "error",
                                        "An account with this email already exists.");
                        return "register";
                }

                AppUser account = new AppUser(
                                name,
                                email,
                                passwordEncoder.encode(password));

                repository.save(account);

                return "redirect:/login?registered";
        }
}