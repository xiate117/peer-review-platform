package com.example.peerreview.config;

import com.example.peerreview.domain.*;
import com.example.peerreview.repository.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Component
@ConditionalOnProperty(name = "app.seed-demo", havingValue = "true", matchIfMissing = true)
public class DataInitializer implements CommandLineRunner {

    private final UserAccountRepository userRepository;
    private final CourseRepository courseRepository;
    private final CourseMemberRepository memberRepository;
    private final AssignmentRepository assignmentRepository;
    private final SubmissionRepository submissionRepository;
    private final ReviewTaskRepository reviewTaskRepository;
    private final ReviewRecordRepository reviewRecordRepository;
    private final FinalGradeRepository finalGradeRepository;
    private final PasswordEncoder passwordEncoder;

    public DataInitializer(
            UserAccountRepository userRepository,
            CourseRepository courseRepository,
            CourseMemberRepository memberRepository,
            AssignmentRepository assignmentRepository,
            SubmissionRepository submissionRepository,
            ReviewTaskRepository reviewTaskRepository,
            ReviewRecordRepository reviewRecordRepository,
            FinalGradeRepository finalGradeRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.courseRepository = courseRepository;
        this.memberRepository = memberRepository;
        this.assignmentRepository = assignmentRepository;
        this.submissionRepository = submissionRepository;
        this.reviewTaskRepository = reviewTaskRepository;
        this.reviewRecordRepository = reviewRecordRepository;
        this.finalGradeRepository = finalGradeRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.count() > 0) {
            return;
        }
        createUser("admin", "系统管理员", DomainEnums.Role.ADMIN, "admin123");
        UserAccount teacher = createUser("teacher1", "王老师", DomainEnums.Role.TEACHER, "123456");
        createUser("teacher2", "李老师", DomainEnums.Role.TEACHER, "123456");

        Course course = new Course();
        course.setCode("ASE-2026");
        course.setName("高级软件工程");
        course.setTerm("2026 秋季");
        course.setTeacher(teacher);
        course.setStatus(DomainEnums.CourseStatus.ACTIVE);
        courseRepository.save(course);

        List<UserAccount> students = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            UserAccount student = createUser(
                    "student" + String.format("%02d", i),
                    "学生" + String.format("%02d", i),
                    DomainEnums.Role.STUDENT,
                    "123456"
            );
            students.add(student);
            CourseMember member = new CourseMember();
            member.setCourse(course);
            member.setStudent(student);
            member.setGroupName("第 " + ((i - 1) / 3 + 1) + " 组");
            member.setGroupLeader((i - 1) % 3 == 0);
            member.setActive(true);
            memberRepository.save(member);
        }

        LocalDateTime now = LocalDateTime.now();
        Assignment upcoming = assignment(
                course,
                "课程大作业需求与设计",
                "完成需求规格说明书、架构图、ER 图和接口设计，并提交团队分工。",
                now.minusHours(2),
                now.plusDays(7),
                now.plusDays(14)
        );
        assignmentRepository.save(upcoming);

        Assignment reviewDemo = assignment(
                course,
                "阶段作业：软件需求分析",
                "请分析校园作业管理场景，给出核心用户故事和验收标准。",
                now.minusDays(10),
                now.minusDays(1),
                now.plusDays(5)
        );
        assignmentRepository.save(reviewDemo);
        List<Submission> reviewSubmissions = new ArrayList<>();
        for (int i = 0; i < students.size(); i++) {
            Submission submission = new Submission();
            submission.setAssignment(reviewDemo);
            submission.setStudent(students.get(i));
            submission.setVersionNo(1);
            submission.setContent("学生" + String.format("%02d", i + 1) + " 的需求分析作业：包含角色、用户故事、验收标准与异常流程。");
            submission.setCurrentVersion(true);
            submission.setStatus(DomainEnums.SubmissionStatus.SUBMITTED);
            submission.setSubmittedAt(now.minusHours(30 + i));
            submissionRepository.save(submission);
            reviewSubmissions.add(submission);
        }

        // This assignment is ready for the grading demonstration.
        for (int i = 0; i < reviewSubmissions.size(); i++) {
            Submission submission = reviewSubmissions.get(i);
            int currentGroup = i / 3;
            for (int offset = 1; offset <= 2; offset++) {
                int reviewerIndex = ((currentGroup + offset) % 4) * 3 + (i % 3);
                ReviewTask task = new ReviewTask();
                task.setAssignment(reviewDemo);
                task.setSubmission(submission);
                task.setReviewer(students.get(reviewerIndex));
                task.setStatus(DomainEnums.ReviewTaskStatus.COMPLETED);
                task.setDueAt(reviewDemo.getReviewDueAt());
                reviewTaskRepository.save(task);

                ReviewRecord record = new ReviewRecord();
                record.setTask(task);
                record.setScoresJson("{\"内容完整性\":25,\"规范性\":17,\"技术质量\":25,\"表达清晰度\":17}");
                record.setTotalScore(java.math.BigDecimal.valueOf(84).setScale(2));
                record.setComment("匿名评审：内容完整、结构清楚，建议进一步补充异常流程与验收数据。");
                record.setSubmittedAt(now.minusHours(4));
                reviewRecordRepository.save(record);
            }
            FinalGrade grade = new FinalGrade();
            grade.setAssignment(reviewDemo);
            grade.setStudent(submission.getStudent());
            grade.setTeacherScore(java.math.BigDecimal.valueOf(80).setScale(2));
            grade.setPeerAverage(java.math.BigDecimal.valueOf(84).setScale(2));
            grade.setFinalScore(java.math.BigDecimal.valueOf(81.2).setScale(2));
            grade.setComment("教师复核通过：需求说明完整，建议补充异常流程与验收数据。");
            grade.setStatus(DomainEnums.GradeStatus.DRAFT);
            grade.setVersion(1);
            grade.setUpdatedAt(now.minusHours(2));
            finalGradeRepository.save(grade);
        }
        reviewDemo.setStatus(DomainEnums.AssignmentStatus.GRADING);
        assignmentRepository.save(reviewDemo);

        // This assignment stays before task allocation so the presenter can demonstrate it live.
        Assignment allocationDemo = assignment(
                course,
                "任务分配演示作业",
                "用于现场展示互评任务随机分配、同组回避和学生匿名互评。",
                now.minusDays(8),
                now.minusDays(1),
                now.plusDays(5)
        );
        assignmentRepository.save(allocationDemo);
        for (int i = 0; i < students.size(); i++) {
            Submission submission = new Submission();
            submission.setAssignment(allocationDemo);
            submission.setStudent(students.get(i));
            submission.setVersionNo(1);
            submission.setContent("任务分配演示提交 " + String.format("%02d", i + 1));
            submission.setCurrentVersion(true);
            submission.setStatus(DomainEnums.SubmissionStatus.SUBMITTED);
            submission.setSubmittedAt(now.minusHours(36 + i));
            submissionRepository.save(submission);
        }
    }

    private UserAccount createUser(String loginName, String displayName, DomainEnums.Role role, String password) {
        UserAccount user = new UserAccount();
        user.setLoginName(loginName);
        user.setDisplayName(displayName);
        user.setRole(role);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setActive(true);
        return userRepository.save(user);
    }

    private Assignment assignment(
            Course course,
            String title,
            String description,
            LocalDateTime publishAt,
            LocalDateTime submitDueAt,
            LocalDateTime reviewDueAt
    ) {
        Assignment assignment = new Assignment();
        assignment.setCourse(course);
        assignment.setTitle(title);
        assignment.setDescription(description);
        assignment.setPublishAt(publishAt);
        assignment.setSubmitDueAt(submitDueAt);
        assignment.setReviewDueAt(reviewDueAt);
        assignment.setReviewCount(2);
        assignment.setTeacherWeight(70);
        assignment.setReviewWeight(30);
        assignment.setAnonymous(true);
        assignment.setRubricJson("{\"内容完整性\":30,\"规范性\":20,\"技术质量\":30,\"表达清晰度\":20}");
        assignment.setStatus(DomainEnums.AssignmentStatus.PUBLISHED);
        return assignment;
    }
}
