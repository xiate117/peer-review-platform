package com.example.peerreview.service;

import com.example.peerreview.api.ApiModels.*;
import com.example.peerreview.domain.Assignment;
import com.example.peerreview.domain.DomainEnums;
import com.example.peerreview.domain.ReviewRecord;
import com.example.peerreview.domain.ReviewTask;
import com.example.peerreview.domain.Submission;
import com.example.peerreview.repository.ReviewRecordRepository;
import com.example.peerreview.repository.ReviewTaskRepository;
import com.example.peerreview.repository.SubmissionRepository;
import com.example.peerreview.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class CredibilityService {

    private final AssignmentService assignmentService;
    private final AccessService accessService;
    private final SubmissionRepository submissionRepository;
    private final ReviewTaskRepository taskRepository;
    private final ReviewRecordRepository recordRepository;

    public CredibilityService(
            AssignmentService assignmentService,
            AccessService accessService,
            SubmissionRepository submissionRepository,
            ReviewTaskRepository taskRepository,
            ReviewRecordRepository recordRepository
    ) {
        this.assignmentService = assignmentService;
        this.accessService = accessService;
        this.submissionRepository = submissionRepository;
        this.taskRepository = taskRepository;
        this.recordRepository = recordRepository;
    }

    @Transactional(readOnly = true)
    public CredibilityInsightView analyze(Long assignmentId) {
        Assignment assignment = assignmentService.requireAssignment(assignmentId);
        accessService.requireCourseTeacher(assignment.getCourse(), CurrentUser.require());

        List<Submission> submissions = submissionRepository
                .findAllByAssignmentIdAndCurrentVersionTrueOrderByStudentIdAsc(assignmentId);
        List<ReviewTask> tasks = taskRepository.findAllByAssignmentIdOrderByIdAsc(assignmentId);
        List<ReviewRecord> records = recordRepository.findAllByTaskAssignmentId(assignmentId);
        Map<Long, List<ReviewRecord>> recordsBySubmission = records.stream()
                .collect(Collectors.groupingBy(record -> record.getTask().getSubmission().getId()));

        List<ReviewGraphEdge> edges = records.stream()
                .map(record -> edge(record, records))
                .toList();
        List<ReciprocalPairView> reciprocalPairs = reciprocalPairs(records);
        List<ReviewerReliabilityView> reviewers = reviewerReliability(records);
        List<ConfidenceGradeView> confidenceGrades = submissions.stream()
                .map(submission -> confidence(submission, recordsBySubmission.getOrDefault(submission.getId(), List.of())))
                .toList();

        BigDecimal agreementRate = agreementRate(recordsBySubmission);
        long completedTasks = tasks.stream()
                .filter(task -> task.getStatus() == DomainEnums.ReviewTaskStatus.COMPLETED)
                .count();
        BigDecimal completionRate = tasks.isEmpty()
                ? BigDecimal.ZERO.setScale(2)
                : BigDecimal.valueOf(completedTasks * 100.0 / tasks.size()).setScale(2, RoundingMode.HALF_UP);
        int suspiciousCount = (int) reviewers.stream()
                .filter(reviewer -> reviewer.reliabilityScore() < 65)
                .count();
        BigDecimal fairness = agreementRate.multiply(BigDecimal.valueOf(0.62))
                .add(completionRate.multiply(BigDecimal.valueOf(0.38)))
                .subtract(BigDecimal.valueOf(reciprocalPairs.size() * 2.5))
                .subtract(BigDecimal.valueOf(suspiciousCount * 1.5))
                .max(BigDecimal.ZERO)
                .min(BigDecimal.valueOf(100))
                .setScale(1, RoundingMode.HALF_UP);

        return new CredibilityInsightView(
                fairness,
                agreementRate,
                reciprocalPairs.size(),
                suspiciousCount,
                reviewers,
                reciprocalPairs,
                confidenceGrades,
                edges,
                LocalDateTime.now()
        );
    }

    private ReviewGraphEdge edge(ReviewRecord record, List<ReviewRecord> allRecords) {
        ReviewTask task = record.getTask();
        boolean reciprocal = allRecords.stream().anyMatch(other ->
                other.getTask().getReviewer().getId().equals(task.getSubmission().getStudent().getId())
                        && other.getTask().getSubmission().getStudent().getId().equals(task.getReviewer().getId()));
        return new ReviewGraphEdge(
                task.getReviewer().getId(),
                task.getReviewer().getDisplayName(),
                task.getSubmission().getStudent().getId(),
                task.getSubmission().getStudent().getDisplayName(),
                task.getSubmission().getId(),
                record.getTotalScore(),
                reciprocal
        );
    }

    private List<ReciprocalPairView> reciprocalPairs(List<ReviewRecord> records) {
        Map<String, ReviewRecord> directed = records.stream().collect(Collectors.toMap(
                record -> key(record.getTask().getReviewer().getId(), record.getTask().getSubmission().getStudent().getId()),
                record -> record,
                (first, ignored) -> first
        ));
        Set<String> visited = new HashSet<>();
        List<ReciprocalPairView> pairs = new ArrayList<>();
        for (ReviewRecord record : records) {
            Long reviewerId = record.getTask().getReviewer().getId();
            Long authorId = record.getTask().getSubmission().getStudent().getId();
            String unordered = Math.min(reviewerId, authorId) + ":" + Math.max(reviewerId, authorId);
            if (!visited.add(unordered)) {
                continue;
            }
            ReviewRecord reverse = directed.get(key(authorId, reviewerId));
            if (reverse == null) {
                continue;
            }
            int scoreGap = record.getTotalScore().subtract(reverse.getTotalScore()).abs().intValue();
            int risk = Math.min(100, 55 + scoreGap);
            pairs.add(new ReciprocalPairView(
                    reviewerId,
                    record.getTask().getReviewer().getDisplayName(),
                    authorId,
                    record.getTask().getSubmission().getStudent().getDisplayName(),
                    record.getTotalScore(),
                    reverse.getTotalScore(),
                    risk
            ));
        }
        return pairs.stream()
                .sorted(Comparator.comparingInt(ReciprocalPairView::riskPercent).reversed())
                .toList();
    }

    private List<ReviewerReliabilityView> reviewerReliability(List<ReviewRecord> records) {
        BigDecimal classReference = median(records.stream().map(ReviewRecord::getTotalScore).toList());
        Map<Long, List<ReviewRecord>> byReviewer = records.stream()
                .collect(Collectors.groupingBy(record -> record.getTask().getReviewer().getId()));
        List<ReviewerReliabilityView> result = new ArrayList<>();
        for (Map.Entry<Long, List<ReviewRecord>> entry : byReviewer.entrySet()) {
            List<BigDecimal> deviations = entry.getValue().stream()
                    .map(record -> record.getTotalScore().subtract(classReference))
                    .toList();
            BigDecimal meanDeviation = average(deviations.stream().map(BigDecimal::abs).toList());
            BigDecimal signedBias = average(deviations);
            double lowEvidencePenalty = entry.getValue().size() < 2 ? 5 : 0;
            int score = (int) Math.round(Math.max(0,
                    100 - Math.min(88, meanDeviation.doubleValue() * 4.0) - lowEvidencePenalty));
            String biasLabel = signedBias.compareTo(BigDecimal.valueOf(8)) > 0
                    ? "偏宽松"
                    : signedBias.compareTo(BigDecimal.valueOf(-8)) < 0 ? "偏严格" : "较一致";
            String level = score >= 80 ? "可信" : score >= 65 ? "需关注" : "高风险";
            ReviewRecord first = entry.getValue().get(0);
            result.add(new ReviewerReliabilityView(
                    entry.getKey(),
                    first.getTask().getReviewer().getDisplayName(),
                    entry.getValue().size(),
                    meanDeviation,
                    signedBias,
                    score,
                    biasLabel,
                    level
            ));
        }
        return result.stream()
                .sorted(Comparator.comparingInt(ReviewerReliabilityView::reliabilityScore))
                .toList();
    }

    private ConfidenceGradeView confidence(Submission submission, List<ReviewRecord> records) {
        List<BigDecimal> scores = records.stream().map(ReviewRecord::getTotalScore).toList();
        BigDecimal average = average(scores);
        if (scores.size() <= 1) {
            return new ConfidenceGradeView(
                    submission.getStudent().getId(),
                    submission.getStudent().getDisplayName(),
                    average,
                    BigDecimal.ZERO,
                    BigDecimal.valueOf(100),
                    35,
                    scores.size()
            );
        }
        double variance = scores.stream()
                .mapToDouble(score -> Math.pow(score.subtract(average).doubleValue(), 2))
                .sum() / (scores.size() - 1);
        double margin = 1.96 * Math.sqrt(variance) / Math.sqrt(scores.size());
        BigDecimal lower = average.subtract(BigDecimal.valueOf(margin)).max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal upper = average.add(BigDecimal.valueOf(margin)).min(BigDecimal.valueOf(100))
                .setScale(2, RoundingMode.HALF_UP);
        int confidence = (int) Math.round(Math.max(35, Math.min(99,
                100 - Math.sqrt(variance) * 4.2)));
        return new ConfidenceGradeView(
                submission.getStudent().getId(),
                submission.getStudent().getDisplayName(),
                average,
                lower,
                upper,
                confidence,
                scores.size()
        );
    }

    private BigDecimal agreementRate(Map<Long, List<ReviewRecord>> recordsBySubmission) {
        List<Double> withinSubmissionSpread = new ArrayList<>();
        for (List<ReviewRecord> records : recordsBySubmission.values()) {
            if (records.size() < 2) {
                continue;
            }
            BigDecimal mean = average(records.stream().map(ReviewRecord::getTotalScore).toList());
            double deviation = Math.sqrt(records.stream()
                    .mapToDouble(record -> Math.pow(record.getTotalScore().subtract(mean).doubleValue(), 2))
                    .average()
                    .orElse(0));
            withinSubmissionSpread.add(deviation);
        }
        if (withinSubmissionSpread.isEmpty()) {
            return BigDecimal.ZERO.setScale(2);
        }
        double averageSpread = withinSubmissionSpread.stream()
                .mapToDouble(Double::doubleValue)
                .average()
                .orElse(0);
        return BigDecimal.valueOf(Math.max(0, Math.min(100, 100 - averageSpread * 5)))
                .setScale(2, RoundingMode.HALF_UP);
    }

    private String key(Long reviewerId, Long authorId) {
        return reviewerId + ":" + authorId;
    }

    private BigDecimal median(List<BigDecimal> values) {
        if (values.isEmpty()) {
            return BigDecimal.ZERO.setScale(2);
        }
        List<BigDecimal> sorted = values.stream().sorted().toList();
        int middle = sorted.size() / 2;
        if (sorted.size() % 2 == 1) {
            return sorted.get(middle).setScale(2, RoundingMode.HALF_UP);
        }
        return sorted.get(middle - 1).add(sorted.get(middle))
                .divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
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
