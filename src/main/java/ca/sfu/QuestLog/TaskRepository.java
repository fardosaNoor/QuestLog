
package ca.sfu.QuestLog;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TaskRepository extends JpaRepository<Task, Long> {

    List<Task> findByStudentEmail(String studentEmail);

    Optional<Task> findByIdAndStudentEmail(Long id, String studentEmail);

    // Unfinished tasks due in [from, to] that haven't had a reminder email yet.
    List<Task> findByDoneFalseAndReminderSentAtIsNullAndDueAtBetween(Instant from, Instant to);
}
