package com.example.peerreview.service;

import com.example.peerreview.api.ApiModels.*;
import com.example.peerreview.domain.*;
import com.example.peerreview.repository.*;
import com.example.peerreview.security.CurrentUser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class InsightService {

    private final AssignmentService assignmentService;
    private final AccessService accessService;
    private final CourseMemberRepository memberRepository;
    private final SubmissionRepository submissionRepository;
    private final ReviewTaskRepository taskRepository;
    private final ReviewRecordRepository recordRepository;
    private final ObjectMapper objectMapper;

    public InsightService(
            AssignmentService assignmentService,
            AccessService accessService,
            CourseMemberRepository memberRepository,
            SubmissionRepository submissionRepository,
            ReviewTaskRepository taskRepository,
            ReviewRecordRepository recordRepository,
            ObjectMapper objectMapper
    ) {
        this.assignmentService = assignmentService;
        this.accessService = accessService;
        this.memberRepository = memberRepository;
        this.submissionRepository = submissionRepository;
        this.taskRepository = taskRepository;
        this.recordRepository = recordRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public AssignmentInsights analyze(Long assignmentId) {
        Assignment assignment = assignmentService.requireAssignment(assignmentId);
        accessService.requireCourseTeacher(assignment.getCourse(), CurrentUser.require());

        List<Submission> submissions = submissionRepository
                .findAllByAssignmentIdAndCurrentVersionTrueOrderByStudentIdAsc(assignmentId);
        List<CourseMember> members = memberRepository
                .findAllByCourseIdAndActiveTrueOrderByGroupNameAscStudentDisplayNameAsc(assignment.getCourse().getId());
        List<ReviewTask> tasks = taskRepository.findAllByAssignmentIdOrderByIdAsc(assignmentId);
        List<ReviewRecord> records = recordRepository.findAllByTaskAssignmentId(assignmentId);

        Map<Long, List<ReviewTask>> tasksBySubmission = tasks.stream()
                .collect(Collectors.groupingBy(task -> task.getSubmission().getId()));
        Map<Long, List<ReviewRecord>> recordsBySubmission = records.stream()
                .collect(Collectors.groupingBy(record -> record.getTask().getSubmission().getId()));
        Map<Long, Submission> submissionByStudent = submissions.stream()
                .collect(Collectors.toMap(item -> item.getStudent().getId(), item -> item));

        List<InsightSignal> signals = new ArrayList<>();
        List<RiskStudent> riskStudents = new ArrayList<>();
        Map<Long, BigDecimal> peerAverages = new HashMap<>();
        Map<Long, Integer> shortReviewCounts = new HashMap<>();
        int qualityIssues = 0;

        for (Submission submission : submissions) {
            List<ReviewRecord> submissionRecords = recordsBySubmission.getOrDefault(submission.getId(), List.of());
            List<BigDecimal> scores = submissionRecords.stream().map(ReviewRecord::getTotalScore).toList();
            BigDecimal average = average(scores);
            peerAverages.put(submission.getId(), average);

            if (scores.size() >= 2) {
                long outliers = scores.stream()
                        .filter(score -> score.subtract(average).abs().compareTo(BigDecimal.valueOf(15)) >= 0)
                        .count();
                if (outliers > 0) {
                    signals.add(new InsightSignal(
                            "SCORE_OUTLIER",
                            "MEDIUM",
                            "发现评分离群",
                            submission.getStudent().getDisplayName() + " 的互评分差异超过 15 分，建议教师复核评分标准是否一致。"
                    ));
                }
            }

            int shortComments = (int) submissionRecords.stream()
                    .filter(record -> record.getComment() == null || record.getComment().trim().length() < 20)
                    .count();
            if (shortComments > 0) {
                qualityIssues += shortComments;
                shortReviewCounts.put(submission.getId(), shortComments);
                signals.add(new InsightSignal(
                        "REVIEW_QUALITY",
                        "LOW",
                        "评语信息量不足",
                        submission.getStudent().getDisplayName() + " 有 " + shortComments + " 条互评评语少于 20 字。"
                ));
            }
        }

        for (CourseMember member : members) {
            Submission submission = submissionByStudent.get(member.getStudent().getId());
            int risk = 0;
            List<String> reasons = new ArrayList<>();
            if (submission == null) {
                risk += 60;
                reasons.add("未提交有效作业");
            } else {
                List<ReviewTask> submissionTasks = tasksBySubmission.getOrDefault(submission.getId(), List.of());
                long completed = submissionTasks.stream()
                        .filter(task -> task.getStatus() == DomainEnums.ReviewTaskStatus.COMPLETED)
                        .count();
                if (completed < assignment.getReviewCount()) {
                    risk += 30;
                    reasons.add("互评任务未完成");
                }
                BigDecimal average = peerAverages.getOrDefault(submission.getId(), BigDecimal.ZERO);
                if (average.compareTo(BigDecimal.valueOf(75)) < 0) {
                    risk += 25;
                    reasons.add("互评结果偏低");
                }
                if (shortReviewCounts.getOrDefault(submission.getId(), 0) > 0) {
                    risk += 10;
                    reasons.add("存在过短评语");
                }
                List<BigDecimal> scores = recordsBySubmission.getOrDefault(submission.getId(), List.of())
                        .stream().map(ReviewRecord::getTotalScore).toList();
                if (scores.size() >= 2) {
                    double deviation = Math.sqrt(scores.stream()
                            .mapToDouble(score -> Math.pow(score.subtract(average).doubleValue(), 2))
                            .average().orElse(0));
                    if (deviation >= 10) {
                        risk += 10;
                        reasons.add("评审分数波动较大");
                    }
                }
            }
            if (risk > 0) {
                String level = risk >= 50 ? "HIGH" : risk >= 25 ? "MEDIUM" : "LOW";
                riskStudents.add(new RiskStudent(
                        member.getStudent().getId(),
                        member.getStudent().getDisplayName(),
                        Math.min(risk, 100),
                        level,
                        reasons
                ));
            }
        }
        riskStudents.sort(Comparator.comparingInt(RiskStudent::riskScore).reversed());

        List<SimilarSubmissionPair> similarPairs = findSimilarPairs(submissions);
        if (!similarPairs.isEmpty()) {
            signals.add(0, new InsightSignal(
                    "SIMILAR_SUBMISSION",
                    "HIGH",
                    "发现高度相似提交",
                    "检测到 " + similarPairs.size() + " 组文字相似度较高的提交，相似度只作为复核线索，不直接判定抄袭。"
            ));
        }
        if (riskStudents.isEmpty() && qualityIssues == 0) {
            signals.add(new InsightSignal(
                    "ALL_CLEAR",
                    "INFO",
                    "过程数据稳定",
                    "当前提交、任务完成和评分区间未发现明显异常。"
            ));
        }

        int highRisk = (int) riskStudents.stream().filter(item -> "HIGH".equals(item.riskLevel())).count();
        int mediumRisk = (int) riskStudents.stream().filter(item -> "MEDIUM".equals(item.riskLevel())).count();
        BigDecimal classPeerAverage = average(records.stream().map(ReviewRecord::getTotalScore).toList());

        return new AssignmentInsights(
                highRisk,
                mediumRisk,
                qualityIssues,
                similarPairs.size(),
                classPeerAverage,
                rubricDimensions(assignment, records),
                riskStudents,
                similarPairs,
                signals,
                LocalDateTime.now()
        );
    }

    private List<RubricDimension> rubricDimensions(Assignment assignment, List<ReviewRecord> records) {
        Map<String, Integer> rubric = assignmentService.parseRubric(assignment);
        Map<String, List<Integer>> values = new LinkedHashMap<>();
        rubric.keySet().forEach(name -> values.put(name, new ArrayList<>()));
        for (ReviewRecord record : records) {
            try {
                Map<String, Integer> scores = objectMapper.readValue(record.getScoresJson(), new TypeReference<>() {
                });
                scores.forEach((name, value) -> {
                    if (values.containsKey(name) && value != null) {
                        values.get(name).add(value);
                    }
                });
            } catch (JsonProcessingException ignored) {
                // A damaged historical score row should not prevent the rest of the analysis.
            }
        }
        return values.entrySet().stream()
                .map(entry -> new RubricDimension(
                        entry.getKey(),
                        average(entry.getValue().stream().map(BigDecimal::valueOf).toList()),
                        rubric.get(entry.getKey())
                ))
                .toList();
    }

    private List<SimilarSubmissionPair> findSimilarPairs(List<Submission> submissions) {
        List<Submission> candidates = submissions.stream()
                .filter(item -> item.getContent() != null && normalized(item.getContent()).length() >= 20)
                .limit(200)
                .toList();
        List<SimilarSubmissionPair> pairs = new ArrayList<>();
        for (int first = 0; first < candidates.size(); first++) {
            Set<String> firstTokens = trigrams(candidates.get(first).getContent());
            for (int second = first + 1; second < candidates.size(); second++) {
                Set<String> secondTokens = trigrams(candidates.get(second).getContent());
                if (firstTokens.isEmpty() || secondTokens.isEmpty()) {
                    continue;
                }
                Set<String> intersection = new HashSet<>(firstTokens);
                intersection.retainAll(secondTokens);
                Set<String> union = new HashSet<>(firstTokens);
                union.addAll(secondTokens);
                int similarity = (int) Math.round(intersection.size() * 100.0 / union.size());
                if (similarity >= 78) {
                    pairs.add(new SimilarSubmissionPair(
                            candidates.get(first).getId(),
                            candidates.get(first).getStudent().getDisplayName(),
                            candidates.get(second).getId(),
                            candidates.get(second).getStudent().getDisplayName(),
                            similarity
                    ));
                }
            }
        }
        return pairs.stream()
                .sorted(Comparator.comparingInt(SimilarSubmissionPair::similarityPercent).reversed())
                .limit(5)
                .toList();
    }

    private Set<String> trigrams(String value) {
        String normalized = normalized(value);
        if (normalized.length() < 3) {
            return Set.of();
        }
        Set<String> tokens = new HashSet<>();
        for (int i = 0; i <= normalized.length() - 3; i++) {
            tokens.add(normalized.substring(i, i + 3));
        }
        return tokens;
    }

    private String normalized(String value) {
        return value.toLowerCase(Locale.ROOT)
                .replaceAll("[\\p{P}\\p{S}\\s\\d]", "");
    }

    private BigDecimal average(List<BigDecimal> values) {
        if (values.isEmpty()) {
            return BigDecimal.ZERO.setScale(2);
        }
        return values.stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(values.size()), 2, RoundingMode.HALF_UP);
    }
}
