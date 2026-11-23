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

    private static final List<String> REVIEW_SUBMISSION_CONTENTS = List.of(
            "校园二手交易系统面向买家、卖家和平台管理员。核心功能包括商品发布、分类检索、收藏、留言和违规下架。验收时需要覆盖商品状态变化、联系方式隐藏和异常删除流程。",
            "实验室预约系统面向学生、任课教师和设备管理员。用户可以查询空闲时段、提交预约、取消预约；系统需要检查时间冲突、设备状态和越权预约。",
            "图书馆座位预约系统包含选座、签到、暂离和超时释放。需求重点是高峰时段并发冲突、爽约记录、座位状态同步以及异常恢复。",
            "课程学习打卡系统面向学生和任课教师，支持学习计划、每日打卡、进度提醒和班级统计。学生可以申请补卡，教师负责审核异常记录并查看学习趋势。",
            "课程学习打卡系统面向学生和任课教师，支持学习计划、每日打卡、进度提醒和班级统计。学生可以申请补卡，教师负责审核异常记录并查看学习趋势。请补充异常处理。",
            "社团活动管理系统用于活动发布、报名、签到和活动总结。系统需要限制报名人数、处理重复报名，并允许社团负责人导出参与记录。",
            "宿舍报修系统包含学生报修、维修员接单、进度更新和完成评价。异常流程包括重复报修、超时未处理和维修结果退回。",
            "校园失物招领系统面向学生和保卫处，支持失物登记、招领发布、认领申请和身份核验。需求需要说明敏感物品处理和虚假信息撤回。",
            "在线考试系统面向教师和学生，包含试卷发布、限时作答、自动保存、提交和成绩查询。重点需求是断网恢复、防重复提交和考试截止校验。",
            "毕业设计过程管理系统包含选题、任务书、周报、中期检查和答辩安排。教师可以评阅阶段材料，学生可以查看反馈并继续修改。",
            "校园跑腿系统支持任务发布、接单、配送状态和确认完成。需求需要规定任务取消、超时、纠纷处理和双方身份验证。",
            "会议室预约系统面向教师和行政人员，支持空闲查询、预约、审批和取消。系统需要处理时间冲突、审批权限和迟到自动释放。"
    );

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
            submission.setContent(REVIEW_SUBMISSION_CONTENTS.get(i));
            submission.setCurrentVersion(true);
            submission.setStatus(DomainEnums.SubmissionStatus.SUBMITTED);
            submission.setSubmittedAt(now.minusHours(30 + i));
            submissionRepository.save(submission);
            reviewSubmissions.add(submission);
        }

        // This assignment is ready for the grading demonstration.
        for (int i = 0; i < reviewSubmissions.size(); i++) {
            Submission submission = reviewSubmissions.get(i);
            int[] reviewTotals = {84, 84};
            for (int offset = 1; offset <= 2; offset++) {
                int reviewerIndex;
                if (i == 0 && offset == 1) {
                    reviewerIndex = 3;
                } else if (i == 3 && offset == 1) {
                    reviewerIndex = 0;
                } else {
                    reviewerIndex = (i + offset * 2) % students.size();
                }
                ReviewTask task = new ReviewTask();
                task.setAssignment(reviewDemo);
                task.setSubmission(submission);
                task.setReviewer(students.get(reviewerIndex));
                task.setStatus(DomainEnums.ReviewTaskStatus.COMPLETED);
                task.setDueAt(reviewDemo.getReviewDueAt());
                reviewTaskRepository.save(task);

                ReviewRecord record = new ReviewRecord();
                record.setTask(task);
                int total = reviewTotals[offset - 1];
                if (reviewerIndex == 0) {
                    total = 60;
                } else if (reviewerIndex == 3) {
                    total = 95;
                }
                record.setScoresJson(scoresJson(total));
                record.setTotalScore(java.math.BigDecimal.valueOf(total).setScale(2));
                record.setComment((i == 5 && offset == 1) || reviewerIndex == 0
                        ? "很好"
                        : "匿名评审：需求内容完整，用户角色和流程较清楚，建议进一步补充异常流程与验收数据。");
                record.setSubmittedAt(now.minusHours(4));
                reviewRecordRepository.save(record);
            }
            FinalGrade grade = new FinalGrade();
            grade.setAssignment(reviewDemo);
            grade.setStudent(submission.getStudent());
            grade.setTeacherScore(java.math.BigDecimal.valueOf(80).setScale(2));
            int firstTotal = reviewerIndexForSubmission(i, 1, students.size()) == 0 ? 60
                    : reviewerIndexForSubmission(i, 1, students.size()) == 3 ? 95 : reviewTotals[0];
            int secondTotal = reviewerIndexForSubmission(i, 2, students.size()) == 0 ? 60
                    : reviewerIndexForSubmission(i, 2, students.size()) == 3 ? 95 : reviewTotals[1];
            java.math.BigDecimal peerAverage = java.math.BigDecimal.valueOf(firstTotal + secondTotal)
                    .divide(java.math.BigDecimal.valueOf(2), 2, java.math.RoundingMode.HALF_UP);
            grade.setPeerAverage(peerAverage);
            grade.setFinalScore(java.math.BigDecimal.valueOf(80)
                    .multiply(java.math.BigDecimal.valueOf(0.7))
                    .add(peerAverage.multiply(java.math.BigDecimal.valueOf(0.3)))
                    .setScale(2, java.math.RoundingMode.HALF_UP));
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

    private String scoresJson(int total) {
        int content = Math.min(30, (int) Math.round(total * 0.30));
        int structure = Math.min(20, (int) Math.round(total * 0.20));
        int technical = Math.min(30, (int) Math.round(total * 0.30));
        int expression = Math.max(0, Math.min(20, total - content - structure - technical));
        return String.format(
                "{\"内容完整性\":%d,\"规范性\":%d,\"技术质量\":%d,\"表达清晰度\":%d}",
                content,
                structure,
                technical,
                expression
        );
    }

    private int reviewerIndexForSubmission(int submissionIndex, int offset, int studentCount) {
        if (submissionIndex == 0 && offset == 1) {
            return 3;
        }
        if (submissionIndex == 3 && offset == 1) {
            return 0;
        }
        return (submissionIndex + offset * 2) % studentCount;
    }
}
