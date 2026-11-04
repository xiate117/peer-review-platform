package com.example.peerreview.service;

import com.example.peerreview.api.ApiModels.DashboardView;
import com.example.peerreview.api.ApiModels.AuditView;
import com.example.peerreview.domain.*;
import com.example.peerreview.exception.BusinessException;
import com.example.peerreview.repository.*;
import com.example.peerreview.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ReportService {

    private final CourseMemberRepository memberRepository;
    private final SubmissionRepository submissionRepository;
    private final ReviewTaskRepository taskRepository;
    private final FinalGradeRepository gradeRepository;
    private final AuditLogRepository auditLogRepository;
    private final AssignmentService assignmentService;
    private final AccessService accessService;
    private final AuditService auditService;

    public ReportService(
            CourseMemberRepository memberRepository,
            SubmissionRepository submissionRepository,
            ReviewTaskRepository taskRepository,
            FinalGradeRepository gradeRepository,
            AuditLogRepository auditLogRepository,
            AssignmentService assignmentService,
            AccessService accessService,
            AuditService auditService
    ) {
        this.memberRepository = memberRepository;
        this.submissionRepository = submissionRepository;
        this.taskRepository = taskRepository;
        this.gradeRepository = gradeRepository;
        this.auditLogRepository = auditLogRepository;
        this.assignmentService = assignmentService;
        this.accessService = accessService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public DashboardView dashboard(Long assignmentId) {
        Assignment assignment = assignmentService.requireAssignment(assignmentId);
        accessService.requireCourseTeacher(assignment.getCourse(), CurrentUser.require());
        int eligibleStudents = Math.toIntExact(memberRepository.countByCourseIdAndActiveTrue(assignment.getCourse().getId()));
        List<Submission> submissions = submissionRepository
                .findAllByAssignmentIdAndCurrentVersionTrueOrderByStudentIdAsc(assignmentId);
        long validSubmissions = submissions.size();
        BigDecimal submissionRate = percent(validSubmissions, eligibleStudents);
        long taskCount = taskRepository.countByAssignmentId(assignmentId);
        long completedTasks = taskRepository.countByAssignmentIdAndStatus(assignmentId, DomainEnums.ReviewTaskStatus.COMPLETED);
        BigDecimal completionRate = percent(completedTasks, taskCount);
        long covered = submissions.stream().filter(submission ->
                taskRepository.findAllBySubmissionIdAndStatusNot(submission.getId(), DomainEnums.ReviewTaskStatus.CANCELLED)
                        .stream()
                        .filter(task -> task.getStatus() == DomainEnums.ReviewTaskStatus.COMPLETED)
                        .count() >= assignment.getReviewCount()
        ).count();
        BigDecimal coverage = percent(covered, validSubmissions);
        long late = submissions.stream().filter(item -> item.getStatus() == DomainEnums.SubmissionStatus.LATE).count();
        List<FinalGrade> publishedGrades = gradeRepository.findAllByAssignmentIdAndStatusOrderByStudentIdAsc(
                assignmentId, DomainEnums.GradeStatus.PUBLISHED);
        BigDecimal averageFinal = publishedGrades.isEmpty()
                ? BigDecimal.ZERO.setScale(2)
                : publishedGrades.stream().map(FinalGrade::getFinalScore)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(publishedGrades.size()), 2, RoundingMode.HALF_UP);
        Map<String, Long> distribution = new LinkedHashMap<>();
        distribution.put("0-59", 0L);
        distribution.put("60-69", 0L);
        distribution.put("70-79", 0L);
        distribution.put("80-89", 0L);
        distribution.put("90-100", 0L);
        for (FinalGrade grade : publishedGrades) {
            double score = grade.getFinalScore().doubleValue();
            String bucket = score < 60 ? "0-59" : score < 70 ? "60-69" : score < 80 ? "70-79" : score < 90 ? "80-89" : "90-100";
            distribution.compute(bucket, (key, value) -> value == null ? 1L : value + 1);
        }
        return new DashboardView(
                assignmentId,
                eligibleStudents,
                validSubmissions,
                submissionRate,
                taskCount,
                completedTasks,
                completionRate,
                covered,
                coverage,
                late,
                averageFinal,
                distribution,
                LocalDateTime.now()
        );
    }

    @Transactional(readOnly = true)
    public String exportCsv(Long assignmentId) {
        Assignment assignment = assignmentService.requireAssignment(assignmentId);
        accessService.requireCourseTeacher(assignment.getCourse(), CurrentUser.require());
        List<FinalGrade> grades = gradeRepository.findAllByAssignmentIdOrderByStudentIdAsc(assignmentId);
        StringBuilder csv = new StringBuilder("\uFEFF学号,姓名,教师分,互评均分,最终分,状态,评语\n");
        for (FinalGrade grade : grades) {
            csv.append(csv(grade.getStudent().getLoginName())).append(',')
                    .append(csv(grade.getStudent().getDisplayName())).append(',')
                    .append(grade.getTeacherScore()).append(',')
                    .append(grade.getPeerAverage()).append(',')
                    .append(grade.getFinalScore()).append(',')
                    .append(grade.getStatus()).append(',')
                    .append(csv(grade.getComment())).append('\n');
        }
        auditService.record("EXPORT_PERFORMED", "ASSIGNMENT", assignmentId, "SUCCESS");
        return csv.toString();
    }

    @Transactional(readOnly = true)
    public List<AuditView> recentAudit() {
        if (CurrentUser.require().role() != DomainEnums.Role.ADMIN) {
            throw BusinessException.forbidden("只有管理员可以查看审计日志");
        }
        return auditLogRepository.findTop200ByOrderByCreatedAtDesc().stream()
                .map(item -> new AuditView(
                        item.getId(),
                        item.getActorId(),
                        item.getActorRole(),
                        item.getAction(),
                        item.getObjectType(),
                        item.getObjectId(),
                        item.getResult(),
                        item.getIp(),
                        item.getTraceId(),
                        item.getCreatedAt()
                )).toList();
    }

    private BigDecimal percent(long numerator, long denominator) {
        if (denominator == 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        return BigDecimal.valueOf(numerator)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP);
    }

    private String csv(String value) {
        if (value == null) {
            return "";
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }
}
