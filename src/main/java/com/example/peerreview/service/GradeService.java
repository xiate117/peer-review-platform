package com.example.peerreview.service;

import com.example.peerreview.api.ApiModels.GradeSaveRequest;
import com.example.peerreview.api.ApiModels.GradeView;
import com.example.peerreview.api.ApiModels.GradeWorkItem;
import com.example.peerreview.api.ApiModels.PeerFeedbackItem;
import com.example.peerreview.api.ApiModels.PeerFeedbackView;
import com.example.peerreview.domain.*;
import com.example.peerreview.exception.BusinessException;
import com.example.peerreview.repository.*;
import com.example.peerreview.security.CurrentUser;
import com.example.peerreview.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class GradeService {

    private final FinalGradeRepository gradeRepository;
    private final SubmissionRepository submissionRepository;
    private final ReviewTaskRepository taskRepository;
    private final ReviewRecordRepository recordRepository;
    private final AssignmentService assignmentService;
    private final AccessService accessService;
    private final NotificationService notificationService;
    private final AuditService auditService;

    public GradeService(
            FinalGradeRepository gradeRepository,
            SubmissionRepository submissionRepository,
            ReviewTaskRepository taskRepository,
            ReviewRecordRepository recordRepository,
            AssignmentService assignmentService,
            AccessService accessService,
            NotificationService notificationService,
            AuditService auditService
    ) {
        this.gradeRepository = gradeRepository;
        this.submissionRepository = submissionRepository;
        this.taskRepository = taskRepository;
        this.recordRepository = recordRepository;
        this.assignmentService = assignmentService;
        this.accessService = accessService;
        this.notificationService = notificationService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<GradeWorkItem> workbench(Long assignmentId) {
        Assignment assignment = assignmentService.requireAssignment(assignmentId);
        accessService.requireCourseTeacher(assignment.getCourse(), CurrentUser.require());
        List<Submission> submissions = submissionRepository
                .findAllByAssignmentIdAndCurrentVersionTrueOrderByStudentIdAsc(assignmentId);
        Map<Long, FinalGrade> grades = gradeRepository.findAllByAssignmentIdOrderByStudentIdAsc(assignmentId)
                .stream().collect(Collectors.toMap(item -> item.getStudent().getId(), item -> item));
        return submissions.stream().map(submission -> {
            PeerSummary peer = peerSummary(submission);
            FinalGrade grade = grades.get(submission.getStudent().getId());
            return new GradeWorkItem(
                    grade == null ? null : grade.getId(),
                    submission.getStudent().getId(),
                    submission.getStudent().getDisplayName(),
                    peer.completedCount(),
                    peer.average(),
                    grade == null ? null : grade.getTeacherScore(),
                    grade == null ? null : grade.getFinalScore(),
                    grade == null ? null : grade.getComment(),
                    grade == null ? null : grade.getStatus()
            );
        }).toList();
    }

    @Transactional
    public GradeWorkItem save(Long assignmentId, GradeSaveRequest request) {
        Assignment assignment = assignmentService.requireAssignment(assignmentId);
        accessService.requireCourseTeacher(assignment.getCourse(), CurrentUser.require());
        if (assignment.getStatus() == DomainEnums.AssignmentStatus.RELEASED) {
            throw BusinessException.conflict("成绩已发布，不能直接覆盖；请走重算流程");
        }
        Submission submission = submissionRepository
                .findByAssignmentIdAndStudentIdAndCurrentVersionTrue(assignmentId, request.studentId())
                .orElseThrow(() -> BusinessException.notFound("学生尚未提交有效作业"));
        PeerSummary peer = peerSummary(submission);
        if (peer.completedCount() < assignment.getReviewCount()) {
            throw BusinessException.conflict("有效互评尚未达到规定数量，不能计算最终成绩");
        }
        FinalGrade grade = gradeRepository.findByAssignmentIdAndStudentId(assignmentId, request.studentId())
                .orElseGet(FinalGrade::new);
        grade.setAssignment(assignment);
        grade.setStudent(submission.getStudent());
        grade.setTeacherScore(request.teacherScore().setScale(2, RoundingMode.HALF_UP));
        grade.setPeerAverage(peer.average());
        BigDecimal finalScore = request.teacherScore()
                .multiply(BigDecimal.valueOf(assignment.getTeacherWeight()))
                .add(peer.average().multiply(BigDecimal.valueOf(assignment.getReviewWeight())))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        grade.setFinalScore(finalScore);
        grade.setComment(request.comment().trim());
        grade.setStatus(DomainEnums.GradeStatus.DRAFT);
        grade.setUpdatedAt(LocalDateTime.now());
        if (grade.getId() != null) {
            grade.setVersion(grade.getVersion() + 1);
        }
        gradeRepository.save(grade);
        assignment.setStatus(DomainEnums.AssignmentStatus.GRADING);
        auditService.recordWithProperties("FINAL_SCORE_SAVED", "SUBMISSION", submission.getId(), "SUCCESS",
                Map.of("teacherScore", grade.getTeacherScore(), "peerAverage", grade.getPeerAverage(), "finalScore", finalScore));
        return new GradeWorkItem(
                grade.getId(),
                submission.getStudent().getId(),
                submission.getStudent().getDisplayName(),
                peer.completedCount(),
                peer.average(),
                grade.getTeacherScore(),
                grade.getFinalScore(),
                grade.getComment(),
                grade.getStatus()
        );
    }

    @Transactional
    public int publish(Long assignmentId) {
        Assignment assignment = assignmentService.requireAssignment(assignmentId);
        accessService.requireCourseTeacher(assignment.getCourse(), CurrentUser.require());
        long submissionCount = submissionRepository.countByAssignmentIdAndCurrentVersionTrue(assignmentId);
        List<FinalGrade> grades = gradeRepository.findAllByAssignmentIdOrderByStudentIdAsc(assignmentId);
        if (submissionCount == 0 || grades.size() != submissionCount) {
            throw BusinessException.conflict("存在尚未完成教师评分的提交，不能发布");
        }
        if (grades.stream().anyMatch(item -> item.getStatus() == DomainEnums.GradeStatus.PUBLISHED)) {
            throw BusinessException.conflict("成绩已发布");
        }
        LocalDateTime now = LocalDateTime.now();
        for (FinalGrade grade : grades) {
            grade.setStatus(DomainEnums.GradeStatus.PUBLISHED);
            grade.setPublishedAt(now);
            grade.setUpdatedAt(now);
            gradeRepository.save(grade);
            notificationService.create(grade.getStudent(), "GRADE", "作业成绩已发布：" + assignment.getTitle(),
                    "ASSIGNMENT", assignment.getId());
        }
        assignment.setStatus(DomainEnums.AssignmentStatus.RELEASED);
        auditService.recordWithProperties("GRADES_PUBLISHED", "ASSIGNMENT", assignmentId, "SUCCESS",
                Map.of("count", grades.size()));
        return grades.size();
    }

    @Transactional(readOnly = true)
    public List<GradeView> myGrades() {
        UserPrincipal user = CurrentUser.require();
        if (user.role() != DomainEnums.Role.STUDENT) {
            throw BusinessException.forbidden("只有学生可以查看个人成绩");
        }
        return gradeRepository.findAllByStudentIdAndStatusOrderByPublishedAtDesc(user.id(), DomainEnums.GradeStatus.PUBLISHED)
                .stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public List<GradeView> publishedGrades(Long assignmentId) {
        Assignment assignment = assignmentService.requireAssignment(assignmentId);
        UserPrincipal user = CurrentUser.require();
        accessService.requireCourseAccess(assignment.getCourse(), user);
        if (user.role() == DomainEnums.Role.STUDENT) {
            return gradeRepository.findByAssignmentIdAndStudentId(assignmentId, user.id())
                    .filter(item -> item.getStatus() == DomainEnums.GradeStatus.PUBLISHED)
                    .stream().map(this::view).toList();
        }
        return gradeRepository.findAllByAssignmentIdAndStatusOrderByStudentIdAsc(assignmentId, DomainEnums.GradeStatus.PUBLISHED)
                .stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public PeerFeedbackView peerFeedback(Long assignmentId, Long studentId) {
        FinalGrade grade = gradeRepository.findByAssignmentIdAndStudentId(assignmentId, studentId)
                .filter(item -> item.getStatus() == DomainEnums.GradeStatus.PUBLISHED)
                .orElseThrow(() -> BusinessException.forbidden("成绩尚未发布"));
        Submission submission = submissionRepository
                .findByAssignmentIdAndStudentIdAndCurrentVersionTrue(assignmentId, studentId)
                .orElseThrow(() -> BusinessException.notFound("提交不存在"));
        List<PeerFeedbackItem> items = new ArrayList<>();
        int anonymousIndex = 1;
        for (ReviewTask task : taskRepository.findAllBySubmissionIdAndStatusNot(
                submission.getId(), DomainEnums.ReviewTaskStatus.CANCELLED)) {
            if (task.getStatus() == DomainEnums.ReviewTaskStatus.COMPLETED) {
                Optional<ReviewRecord> record = recordRepository.findByTaskId(task.getId());
                if (record.isPresent()) {
                    items.add(new PeerFeedbackItem(
                            "匿名评审 " + anonymousIndex++,
                            record.get().getTotalScore(),
                            record.get().getComment()
                    ));
                }
            }
        }
        return new PeerFeedbackView(assignmentId, grade.getPeerAverage(), items, grade.getComment());
    }

    public PeerSummary peerSummary(Submission submission) {
        List<ReviewTask> tasks = taskRepository.findAllBySubmissionIdAndStatusNot(
                submission.getId(), DomainEnums.ReviewTaskStatus.CANCELLED);
        List<BigDecimal> scores = new ArrayList<>();
        int completed = 0;
        for (ReviewTask task : tasks) {
            if (task.getStatus() == DomainEnums.ReviewTaskStatus.COMPLETED) {
                Optional<ReviewRecord> record = recordRepository.findByTaskId(task.getId());
                if (record.isPresent()) {
                    scores.add(record.get().getTotalScore());
                    completed++;
                }
            }
        }
        BigDecimal average = scores.isEmpty()
                ? BigDecimal.ZERO.setScale(2)
                : scores.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(scores.size()), 2, RoundingMode.HALF_UP);
        return new PeerSummary(completed, average);
    }

    private GradeView view(FinalGrade grade) {
        return new GradeView(
                grade.getId(),
                grade.getAssignment().getId(),
                grade.getAssignment().getTitle(),
                grade.getTeacherScore(),
                grade.getPeerAverage(),
                grade.getFinalScore(),
                grade.getComment(),
                grade.getStatus(),
                grade.getVersion(),
                grade.getPublishedAt()
        );
    }

    public record PeerSummary(int completedCount, BigDecimal average) {
    }
}
