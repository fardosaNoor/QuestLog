
package ca.sfu.QuestLog;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.time.DayOfWeek;
import java.time.LocalTime;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CourseManagementTest {

        @Autowired
        private MockMvc mockMvc;

        @Autowired
        private CourseRepository courseRepository;

        @Autowired
        private AppUserRepository userRepository;

        @Autowired
        private CourseMeetingRepository courseMeetingRepository;

        @Test
        @WithMockUser(username = "alice@example.com")
        void studentCanAddCourse() throws Exception {
                mockMvc.perform(post("/courses")
                                .with(csrf())
                                .param("code", "cmpt225")
                                .param("name", "Data Structures")
                                .param("semester", "Fall 2026"))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl("/dashboard?added"));

                var courses = courseRepository
                                .findByStudentEmailOrderByCodeAsc("alice@example.com");

                assertEquals(1, courses.size());
                assertEquals("CMPT225", courses.get(0).getCode());
                assertEquals("Data Structures", courses.get(0).getName());
                assertEquals("Fall 2026", courses.get(0).getSemester());
        }

        @Test
        @WithMockUser(username = "alice@example.com")
        void studentCannotAddCourseWithBlankFields() throws Exception {
                mockMvc.perform(post("/courses")
                                .with(csrf())
                                .param("code", "   ")
                                .param("name", "Data Structures")
                                .param("semester", "Fall 2026"))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl("/courses/new?error"));

                var courses = courseRepository
                                .findByStudentEmailOrderByCodeAsc("alice@example.com");

                assertTrue(courses.isEmpty());
        }

        @Test
        @WithMockUser(username = "alice@example.com")
        void studentCannotEditAnotherStudentsCourse() throws Exception {
                Course bobsCourse = courseRepository.save(
                                new Course("CMPT276", "Introduction to Software Engineering",
                                                "Fall 2026", "bob@example.com"));

                mockMvc.perform(get("/courses/" + bobsCourse.getId() + "/edit"))
                                .andExpect(status().isNotFound());

                Course unchanged = courseRepository.findById(bobsCourse.getId())
                                .orElseThrow();

                assertEquals("CMPT276", unchanged.getCode());
                assertEquals("bob@example.com", unchanged.getStudentEmail());
        }

        @Test
        @WithMockUser(username = "alice@example.com")
        void studentCannotUpdateAnotherStudentsCourse() throws Exception {
                Course bobsCourse = courseRepository.save(
                                new Course("CMPT276", "Software Engineering",
                                                "Fall 2026", "bob@example.com"));

                mockMvc.perform(post("/courses/" + bobsCourse.getId() + "/edit")
                                .with(csrf())
                                .param("code", "CMPT999")
                                .param("name", "Hacked Course")
                                .param("semester", "Spring 2027"))
                                .andExpect(status().isNotFound());

                Course unchanged = courseRepository.findById(bobsCourse.getId())
                                .orElseThrow();

                assertEquals("CMPT276", unchanged.getCode());
                assertEquals("Software Engineering", unchanged.getName());
                assertEquals("bob@example.com", unchanged.getStudentEmail());
        }

        @Test
        @WithMockUser(username = "alice@example.com")
        void studentCanEditOwnCourse() throws Exception {
                Course course = courseRepository.save(
                                new Course("CMPT225", "Old Name", "Fall 2026",
                                                "alice@example.com"));

                mockMvc.perform(post("/courses/" + course.getId() + "/edit")
                                .with(csrf())
                                .param("code", "cmpt276")
                                .param("name", "Software Engineering")
                                .param("semester", "Spring 2027"))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl("/dashboard?updated"));

                Course updated = courseRepository.findById(course.getId())
                                .orElseThrow();

                assertEquals("CMPT276", updated.getCode());
                assertEquals("Software Engineering", updated.getName());
                assertEquals("Spring 2027", updated.getSemester());
                assertEquals("alice@example.com", updated.getStudentEmail());
        }

        @Test
        @WithMockUser(username = "alice@example.com")
        void studentCannotDeleteAnotherStudentsCourse() throws Exception {
                Course bobsCourse = courseRepository.save(
                                new Course("CMPT276", "Software Engineering",
                                                "Fall 2026", "bob@example.com"));

                mockMvc.perform(post("/courses/" + bobsCourse.getId() + "/delete")
                                .with(csrf()))
                                .andExpect(status().isNotFound());

                Course unchanged = courseRepository.findById(bobsCourse.getId())
                                .orElseThrow();

                assertEquals("CMPT276", unchanged.getCode());
                assertEquals("bob@example.com", unchanged.getStudentEmail());
        }

        @Test
        @WithMockUser(username = "alice@example.com")
        void studentCanDeleteOwnCourse() throws Exception {
                Course course = courseRepository.save(
                                new Course("CMPT225", "Data Structures",
                                                "Fall 2026", "alice@example.com"));

                mockMvc.perform(post("/courses/" + course.getId() + "/delete")
                                .with(csrf()))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl("/dashboard?deleted"));

                assertFalse(courseRepository.existsById(course.getId()));
        }

        @Test
        @WithMockUser(username = "alice@example.com")
        void dashboardOnlyShowsOwnCourses() throws Exception {

                userRepository.save(
                                new AppUser("Alice", "alice@example.com", "password"));

                courseRepository.save(
                                new Course("CMPT225", "Data Structures",
                                                "Fall 2026", "alice@example.com"));

                courseRepository.save(
                                new Course("CMPT276", "Software Engineering",
                                                "Fall 2026", "bob@example.com"));

                mockMvc.perform(get("/dashboard"))
                                .andExpect(status().isOk())
                                .andExpect(view().name("dashboard"))
                                .andExpect(model().attributeExists("courses"))
                                .andExpect(model().attribute("courses",
                                                org.hamcrest.Matchers.hasSize(1)));
        }

        @Test
        @WithMockUser(username = "alice@example.com")
        void studentCanAddClassMeeting() throws Exception {
                Course course = courseRepository.save(
                                new Course("CMPT225", "Data Structures",
                                                "Fall 2026", "alice@example.com"));

                mockMvc.perform(post("/courses/" + course.getId() + "/meetings")
                                .with(csrf())
                                .param("dayOfWeek", "MONDAY")
                                .param("startTime", "10:30")
                                .param("endTime", "11:20")
                                .param("location", "AQ 3149"))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl(
                                                "/courses/" + course.getId() + "/edit?meetingAdded"));

                var meetings = courseMeetingRepository
                                .findByCourseIdOrderByDayOfWeekAscStartTimeAsc(course.getId());

                assertEquals(1, meetings.size());
                assertEquals(DayOfWeek.MONDAY, meetings.get(0).getDayOfWeek());
                assertEquals(LocalTime.of(10, 30), meetings.get(0).getStartTime());
                assertEquals(LocalTime.of(11, 20), meetings.get(0).getEndTime());
                assertEquals("AQ 3149", meetings.get(0).getLocation());
        }

        @Test
        @WithMockUser(username = "alice@example.com")
        void studentCannotAddMeetingWithInvalidTimeRange() throws Exception {
                Course course = courseRepository.save(
                                new Course("CMPT225", "Data Structures",
                                                "Fall 2026", "alice@example.com"));

                mockMvc.perform(post("/courses/" + course.getId() + "/meetings")
                                .with(csrf())
                                .param("dayOfWeek", "MONDAY")
                                .param("startTime", "11:20")
                                .param("endTime", "10:30")
                                .param("location", "AQ 3149"))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl(
                                                "/courses/" + course.getId() + "/edit?meetingError"));

                assertTrue(courseMeetingRepository
                                .findByCourseIdOrderByDayOfWeekAscStartTimeAsc(course.getId())
                                .isEmpty());
        }

        @Test
        @WithMockUser(username = "alice@example.com")
        void studentCanUpdateOwnClassMeeting() throws Exception {
                Course course = courseRepository.save(
                                new Course("CMPT225", "Data Structures",
                                                "Fall 2026", "alice@example.com"));

                CourseMeeting meeting = courseMeetingRepository.save(
                                new CourseMeeting(course, DayOfWeek.MONDAY,
                                                LocalTime.of(10, 30), LocalTime.of(11, 20),
                                                "AQ 3149"));

                mockMvc.perform(post("/courses/" + course.getId()
                                + "/meetings/" + meeting.getId() + "/edit")
                                .with(csrf())
                                .param("dayOfWeek", "WEDNESDAY")
                                .param("startTime", "12:30")
                                .param("endTime", "13:20")
                                .param("location", "ASB 9801"))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl(
                                                "/courses/" + course.getId() + "/edit?meetingUpdated"));

                CourseMeeting updated = courseMeetingRepository
                                .findById(meeting.getId()).orElseThrow();

                assertEquals(DayOfWeek.WEDNESDAY, updated.getDayOfWeek());
                assertEquals(LocalTime.of(12, 30), updated.getStartTime());
                assertEquals(LocalTime.of(13, 20), updated.getEndTime());
                assertEquals("ASB 9801", updated.getLocation());
        }

        @Test
        @WithMockUser(username = "alice@example.com")
        void studentCanDeleteOwnClassMeeting() throws Exception {
                Course course = courseRepository.save(
                                new Course("CMPT225", "Data Structures",
                                                "Fall 2026", "alice@example.com"));

                CourseMeeting meeting = courseMeetingRepository.save(
                                new CourseMeeting(course, DayOfWeek.MONDAY,
                                                LocalTime.of(10, 30), LocalTime.of(11, 20),
                                                "AQ 3149"));

                mockMvc.perform(post("/courses/" + course.getId()
                                + "/meetings/" + meeting.getId() + "/delete")
                                .with(csrf()))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl(
                                                "/courses/" + course.getId() + "/edit?meetingDeleted"));

                assertFalse(courseMeetingRepository.existsById(meeting.getId()));
        }

        @Test
        @WithMockUser(username = "alice@example.com")
        void studentCannotUpdateAnotherStudentsMeeting() throws Exception {
                Course bobsCourse = courseRepository.save(
                                new Course("CMPT276", "Software Engineering",
                                                "Fall 2026", "bob@example.com"));

                CourseMeeting meeting = courseMeetingRepository.save(
                                new CourseMeeting(bobsCourse, DayOfWeek.MONDAY,
                                                LocalTime.of(10, 30), LocalTime.of(11, 20),
                                                "AQ 3149"));

                mockMvc.perform(post("/courses/" + bobsCourse.getId()
                                + "/meetings/" + meeting.getId() + "/edit")
                                .with(csrf())
                                .param("dayOfWeek", "FRIDAY")
                                .param("startTime", "12:30")
                                .param("endTime", "13:20")
                                .param("location", "ASB 9801"))
                                .andExpect(status().isNotFound());

                CourseMeeting unchanged = courseMeetingRepository
                                .findById(meeting.getId()).orElseThrow();

                assertEquals(DayOfWeek.MONDAY, unchanged.getDayOfWeek());
                assertEquals("AQ 3149", unchanged.getLocation());
        }

        @Test
        @WithMockUser(username = "alice@example.com")
        void studentCannotDeleteAnotherStudentsMeeting() throws Exception {
                Course bobsCourse = courseRepository.save(
                                new Course("CMPT276", "Software Engineering",
                                                "Fall 2026", "bob@example.com"));

                CourseMeeting meeting = courseMeetingRepository.save(
                                new CourseMeeting(bobsCourse, DayOfWeek.MONDAY,
                                                LocalTime.of(10, 30), LocalTime.of(11, 20),
                                                "AQ 3149"));

                mockMvc.perform(post("/courses/" + bobsCourse.getId()
                                + "/meetings/" + meeting.getId() + "/delete")
                                .with(csrf()))
                                .andExpect(status().isNotFound());

                assertTrue(courseMeetingRepository.existsById(meeting.getId()));
        }

        @Test
        @WithMockUser(username = "alice@example.com")
        void deletingCourseAlsoDeletesItsMeetings() throws Exception {
                Course course = courseRepository.save(
                                new Course("CMPT225", "Data Structures",
                                                "Fall 2026", "alice@example.com"));

                CourseMeeting meeting = courseMeetingRepository.save(
                                new CourseMeeting(course, DayOfWeek.MONDAY,
                                                LocalTime.of(10, 30), LocalTime.of(11, 20),
                                                "AQ 3149"));
                course.getMeetings().add(meeting);                                
                courseMeetingRepository.flush();                               

                mockMvc.perform(post("/courses/" + course.getId() + "/delete")
                                .with(csrf()))
                                .andExpect(status().is3xxRedirection());

                assertFalse(courseRepository.existsById(course.getId()));
                assertFalse(courseMeetingRepository.existsById(meeting.getId()));
        }

}
