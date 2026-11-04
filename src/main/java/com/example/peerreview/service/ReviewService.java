package com.example.peerreview.service;

import com.example.peerreview.api.ApiModels.ReviewSubmitRequest;
import com.example.peerreview.api.ApiModels.ReviewTaskView;
import com.example.peerreview.domain.*;
import com.example.peerreview.exception.BusinessException;
import com.example.peerreview.repository.*;
import com.example.peerreview.security.CurrentUser;
import com.example.peerreview.security.UserPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ReviewService {

    private final ReviewTaskRepository taskRepository;
    private final ReviewRecordRepository recordRepository;
    private final SubmissionRepository submissionRepository;
    private final CourseMemberRepository memberRepository;
    private final AssignmentService assignmentService;
    private final AccessService accessService;
    private final NotificationService notificationService;
    private final SubmissionService submissionService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public ReviewService(
            ReviewTaskRepository taskRepository,
            ReviewRecordRepository recordRepository,
            SubmissionRepository submissionRepository,
            CourseMemberRepository memberRepository,
            AssignmentService assignmentService,
            AccessService accessService,
            NotificationService notificationService,
            SubmissionService submissionService,
            AuditService auditService,
            ObjectMapper objectMapper
    ) {
        this.taskRepository = taskRepository;
        this.recordRepository = recordRepository;
        this.submissionRepository = submissionRepository;
        this.memberRepository = memberRepository;
        this.assignmentService = assignmentService;
        this.accessService = accessService;
        this.notificationService = notificationService;
        this.submissionService = submissionService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public int generateTasks(Long assignmentId) {
        Assignment assignment = assignmentService.requireAssignment(assignmentId);
        accessService.requireCourseTeacher(assignment.getCourse(), CurrentUser.require());
        if (assignment.getStatus() != DomainEnums.AssignmentStatus.PUBLISHED) {
            throw BusinessException.conflict("只有已发布且尚未开始互评的作业可以生成任务");
        }
        if (LocalDateTime.now().isBefore(assignment.getSubmitDueAt())) {
            throw BusinessException.conflict("提交截止后才能生成互评任务");
        }
        if (taskRepository.existsByAssignmentId(assignmentId)) {
            throw BusinessException.conflict("该作业已经生成互评任务，如需调整请重新创建作业版本");
        }
        List<Submission> submissions = submissionRepository.findAllByAssignmentIdAndCurrentVersionTrueOrderByStudentIdAsc(assignmentId);
        if (submissions.isEmpty()) {
            throw BusinessException.conflict("没有有效提交可分配互评");
        }
        List<CourseMember> members = memberRepository.findAllByCourseIdAndActiveTrueOrderByGroupNameAscStudentDisplayNameAsc(assignment.getCourse().getId());
        Map<Long, CourseMember> memberByStudent = members.stream()
                .collect(Collectors.toMap(item -> item.getStudent().getId(), Function.identity()));
        if (submissions.size() < 2) {
            throw BusinessException.conflict("至少需要两名学生提交后才能互评");
        }

        long seed = assignmentId * 1009L + assignment.getCourse().getId() * 31L;
        List<ReviewTask> tasks = new ArrayList<>();
        for (Submission submission : submissions) {
            List<UserAccount> candidates = submissions.stream()
                    .map(Submission::getStudent)
                    .filter(student -> !student.getId().equals(submission.getStudent().getId()))
                    .sorted(Comparator
                            .comparing((UserAccount student) -> sameGroup(memberByStudent, submission.getStudent().getId(), student.getId()))
                            .thenComparingLong(student -> deterministicRank(seed, submission.getId(), student.getId())))
                    .toList();
            if (candidates.size() < assignment.getReviewCount()) {
                throw BusinessException.conflict("学生“" + submission.getStudent().getDisplayName()
                        + "”的可选互评人不足，需调整规则或补充提交");
            }
            for (UserAccount reviewer : candidates.subList(0, assignment.getReviewCount())) {
                ReviewTask task = new ReviewTask();
                task.setAssignment(assignment);
                task.setSubmission(submission);
                task.setReviewer(reviewer);
                task.setDueAt(assignment.getReviewDueAt());
                task.setStatus(DomainEnums.ReviewTaskStatus.ASSIGNED);
                tasks.add(task);
                notificationService.create(reviewer, "REVIEW_TASK", "你收到一条互评任务：" + assignment.getTitle(),
                        "ASSIGNMENT", assignment.getId());
            }
        }
        taskRepository.saveAll(tasks);
        assignment.setStatus(DomainEnums.AssignmentStatus.REVIEWING);
        auditService.recordWithProperties("REVIEW_TASKS_GENERATED", "ASSIGNMENT", assignmentId, "SUCCESS",
                Map.of("tasks", tasks.size(), "submissions", submissions.size(), "seed", seed));
        return tasks.size();
    }

    @Transactional(readOnly = true)
    public List<ReviewTaskView> myTasks() {
        UserPrincipal user = CurrentUser.require();
        if (user.role() != DomainEnums.Role.STUDENT) {
            throw BusinessException.forbidden("只有学生可以查看互评任务");
        }
        return taskRepository.findAllByReviewerIdOrderByAssignedAtDesc(user.id())
                .stream().map(this::view).toList();
    }

    @Transactional
    public ReviewTaskView saveDraft(Long taskId, ReviewSubmitRequest request) {
        return save(taskId, request, false);
    }

    @Transactional
    public ReviewTaskView submit(Long taskId, ReviewSubmitRequest request) {
        return save(taskId, request, true);
    }

    @Transactional(readOnly = true)
    public Resource downloadTaskFile(Long taskId) {
        ReviewTask task = ownedTask(taskId);
        return submissionService.loadResource(task.getSubmission().getStoredPath());
    }

    private ReviewTaskView save(Long taskId, ReviewSubmitRequest request, boolean completed) {
        ReviewTask task = ownedTask(taskId);
        if (task.getStatus() == DomainEnums.ReviewTaskStatus.CANCELLED) {
            throw BusinessException.conflict("该互评任务已取消");
        }
        if (!LocalDateTime.now().isBefore(task.getDueAt())) {
            throw BusinessException.conflict("互评已截止");
        }
        Map<String, Integer> rubric = assignmentService.parseRubric(task.getAssignment());
        validateScores(request.scores(), rubric);
        String comment = request.comment().trim();
        if (completed && (comment.length() < 10 || comment.length() > 500)) {
            throw BusinessException.badRequest("评语长度应为 10—500 字");
        }
        int total = request.scores().values().stream().mapToInt(Integer::intValue).sum();
        ReviewRecord record = recordRepository.findByTaskId(taskId).orElseGet(ReviewRecord::new);
        record.setTask(task);
        try {
            record.setScoresJson(objectMapper.writeValueAsString(request.scores()));
        } catch (JsonProcessingException ex) {
            throw BusinessException.badRequest("评分格式错误");
        }
        record.setTotalScore(BigDecimal.valueOf(total).setScale(2));
        record.setComment(comment);
        record.setSubmittedAt(LocalDateTime.now());
        recordRepository.save(record);
        task.setStatus(completed ? DomainEnums.ReviewTaskStatus.COMPLETED : DomainEnums.ReviewTaskStatus.DRAFT);
        taskRepository.save(task);
        if (completed) {
            auditService.record("REVIEW_SUBMITTED", "REVIEW_TASK", taskId, "SUCCESS");
        }
        return view(task);
    }

    private void validateScores(Map<String, Integer> scores, Map<String, Integer> rubric) {
        if (!scores.keySet().equals(rubric.keySet())) {
            throw BusinessException.badRequest("评分维度必须与作业评分量表一致");
        }
        for (Map.Entry<String, Integer> entry : scores.entrySet()) {
            Integer value = entry.getValue();
            if (value == null || value < 0 || value > rubric.get(entry.getKey())) {
                throw BusinessException.badRequest("评分项“" + entry.getKey() + "”超出允许范围");
            }
        }
    }

    private ReviewTask ownedTask(Long taskId) {
        UserPrincipal user = CurrentUser.require();
        return taskRepository.findByIdAndReviewerId(taskId, user.id())
                .orElseThrow(() -> BusinessException.forbidden("无权访问该互评任务"));
    }

    private ReviewTaskView view(ReviewTask task) {
        ReviewRecord record = recordRepository.findByTaskId(task.getId()).orElse(null);
        Map<String, Integer> scores = Map.of();
        if (record != null) {
            try {
                scores = objectMapper.readValue(record.getScoresJson(), new TypeReference<>() {
                });
            } catch (JsonProcessingException ex) {
                scores = Map.of();
            }
        }
        Submission submission = task.getSubmission();
        return new ReviewTaskView(
                task.getId(),
                task.getAssignment().getId(),
                task.getAssignment().getTitle(),
                submission.getId(),
                submission.getContent(),
                submission.getFileName(),
                task.getStatus(),
                task.getDueAt(),
                scores,
                record == null ? null : record.getComment(),
                record == null ? null : record.getTotalScore()
        );
    }

    private boolean sameGroup(Map<Long, CourseMember> members, Long firstStudentId, Long secondStudentId) {
        String first = members.get(firstStudentId) == null ? null : members.get(firstStudentId).getGroupName();
        String second = members.get(secondStudentId) == null ? null : members.get(secondStudentId).getGroupName();
        return first != null && first.equals(second);
    }

    private long deterministicRank(long seed, Long submissionId, Long reviewerId) {
        long value = seed ^ (submissionId * 31L) ^ (reviewerId * 131L);
        value ^= (value >>> 33);
        value *= 0xff51afd7ed558ccdL;
        value ^= (value >>> 33);
        return value & Long.MAX_VALUE;
    }
}
