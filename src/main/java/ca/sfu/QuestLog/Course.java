
package ca.sfu.QuestLog;

import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;

@Entity
public class Course {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String code;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String semester;

    @Column(nullable = false)
    private String studentEmail;

    @OneToMany(
    mappedBy = "course",
    cascade = CascadeType.ALL,
    orphanRemoval = true
    )
    private List<CourseMeeting> meetings = new ArrayList<>();

    protected Course() {}

    public Course(String code, String name, String semester,
                  String studentEmail) {
        this.code = code;
        this.name = name;
        this.semester = semester;
        this.studentEmail = studentEmail;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getStudentEmail() {
    return studentEmail;
    }

    public List<CourseMeeting> getMeetings() {
    return meetings;
    }

    public void addMeeting(CourseMeeting meeting) {
    meetings.add(meeting);
    }

    public String getSemester() {
        return semester;
    }
    public void setCode(String code) {
        this.code = code;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setSemester(String semester) {
        this.semester = semester;
    }
}
