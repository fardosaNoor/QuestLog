package ca.sfu.QuestLog;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CourseMeetingRepository
        extends JpaRepository<CourseMeeting, Long> {

    List<CourseMeeting> findByCourseIdOrderByDayOfWeekAscStartTimeAsc(Long courseId);

    Optional<CourseMeeting> findByIdAndCourseStudentEmail(
            Long id, String studentEmail);
}
