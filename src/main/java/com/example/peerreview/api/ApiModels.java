package com.example.peerreview.api;

import com.example.peerreview.domain.DomainEnums.AssignmentStatus;
import com.example.peerreview.domain.DomainEnums.CourseStatus;
import com.example.peerreview.domain.DomainEnums.GradeStatus;
import com.example.peerreview.domain.DomainEnums.ReviewTaskStatus;
import com.example.peerreview.domain.DomainEnums.Role;
import com.example.peerreview.domain.DomainEnums.SubmissionStatus;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public final class ApiModels {

    private ApiModels() {
    }

    public record LoginRequest(
            @NotBlank(message = "账号不能为空") String username,
            @NotBlank(message = "密码不能为空") String password
    ) {
    }

    public record UserView(
            Long id,
            String username,
            String displayName,
            Role role,
            boolean active
    ) {
    }

    public record LoginResponse(String token, UserView user) {
    }

    public record CreateUserRequest(
            @NotBlank(message = "账号不能为空") @Size(max = 64) String username,
            @NotBlank(message = "姓名不能为空") @Size(max = 80) String displayName,
            @NotBlank(message = "密码不能为空") @Size(min = 6, max = 72) String password,
            @NotNull(message = "角色不能为空") Role role
    ) {
    }

    public record CourseRequest(
            @NotBlank(message = "课程编号不能为空") @Size(max = 40) String code,
            @NotBlank(message = "课程名称不能为空") @Size(max = 120) String name,
            @NotBlank(message = "学期不能为空") @Size(max = 40) String term,
            @NotNull(message = "负责教师不能为空") Long teacherId
    ) {
    }

    public record CourseView(
            Long id,
            String code,
            String name,
            String term,
            Long teacherId,
            String teacherName,
            CourseStatus status,
            long memberCount
    ) {
    }

    public record MemberRequest(
            @NotNull(message = "学生不能为空") Long studentId,
            @Size(max = 80) String groupName,
            boolean groupLeader
    ) {
    }

    public record MemberView(
            Long id,
            Long studentId,
            String studentName,
            String username,
            String groupName,
            boolean groupLeader
    ) {
    }

    public record AssignmentRequest(
            @NotBlank(message = "作业标题不能为空") @Size(max = 160) String title,
            @NotBlank(message = "作业说明不能为空") String description,
            @NotNull(message = "发布时间不能为空") LocalDateTime publishAt,
            @NotNull(message = "提交截止时间不能为空") LocalDateTime submitDueAt,
            @NotNull(message = "互评截止时间不能为空") LocalDateTime reviewDueAt,
            @Min(value = 1, message = "互评人数至少为 1") @Max(value = 3, message = "互评人数最多为 3") int reviewCount,
            @Min(value = 0, message = "教师权重不能小于 0") @Max(value = 100, message = "教师权重不能大于 100") int teacherWeight,
            @Min(value = 0, message = "互评权重不能小于 0") @Max(value = 100, message = "互评权重不能大于 100") int reviewWeight,
            boolean anonymous,
            @NotEmpty(message = "评分量表不能为空") Map<String, Integer> rubric
    ) {
    }

    public record AssignmentView(
            Long id,
            Long courseId,
            String courseName,
            String title,
            String description,
            LocalDateTime publishAt,
            LocalDateTime submitDueAt,
            LocalDateTime reviewDueAt,
            int reviewCount,
            int teacherWeight,
            int reviewWeight,
            boolean anonymous,
            Map<String, Integer> rubric,
            AssignmentStatus status
    ) {
    }

    public record SubmissionView(
            Long id,
            Long assignmentId,
            String assignmentTitle,
            Long studentId,
            String studentName,
            int versionNo,
            String content,
            String fileName,
            long fileSize,
            boolean currentVersion,
            SubmissionStatus status,
            LocalDateTime submittedAt
    ) {
    }

    public record ReviewTaskView(
            Long id,
            Long assignmentId,
            String assignmentTitle,
            Long submissionId,
            String submissionContent,
            String fileName,
            ReviewTaskStatus status,
            LocalDateTime dueAt,
            Map<String, Integer> scores,
            String comment,
            BigDecimal totalScore
    ) {
    }

    public record ReviewSubmitRequest(
            @NotEmpty(message = "评分不能为空") Map<String, Integer> scores,
            @NotBlank(message = "评语不能为空") @Size(min = 10, max = 500, message = "评语长度应为 10—500 字")
            String comment
    ) {
    }

    public record GradeSaveRequest(
            @NotNull(message = "学生不能为空") Long studentId,
            @NotNull(message = "教师评分不能为空") @DecimalMin("0") @DecimalMax("100") BigDecimal teacherScore,
            @NotBlank(message = "教师评语不能为空") @Size(max = 1000) String comment
    ) {
    }

    public record GradeWorkItem(
            Long gradeId,
            Long studentId,
            String studentName,
            long completedReviews,
            BigDecimal peerAverage,
            BigDecimal teacherScore,
            BigDecimal finalScore,
            String comment,
            GradeStatus status
    ) {
    }

    public record GradeView(
            Long id,
            Long assignmentId,
            String assignmentTitle,
            BigDecimal teacherScore,
            BigDecimal peerAverage,
            BigDecimal finalScore,
            String comment,
            GradeStatus status,
            int version,
            LocalDateTime publishedAt
    ) {
    }

    public record PeerFeedbackItem(String anonymousLabel, BigDecimal totalScore, String comment) {
    }

    public record PeerFeedbackView(
            Long assignmentId,
            BigDecimal peerAverage,
            List<PeerFeedbackItem> items,
            String teacherComment
    ) {
    }

    public record DashboardView(
            Long assignmentId,
            int eligibleStudents,
            long validSubmissions,
            BigDecimal submissionRate,
            long reviewTasks,
            long completedReviewTasks,
            BigDecimal reviewCompletionRate,
            long coveredSubmissions,
            BigDecimal reviewCoverage,
            long lateSubmissions,
            BigDecimal averageFinalScore,
            Map<String, Long> scoreDistribution,
            LocalDateTime calculatedAt
    ) {
    }

    public record InsightSignal(
            String category,
            String severity,
            String title,
            String detail
    ) {
    }

    public record RiskStudent(
            Long studentId,
            String studentName,
            int riskScore,
            String riskLevel,
            List<String> reasons
    ) {
    }

    public record SimilarSubmissionPair(
            Long firstSubmissionId,
            String firstStudentName,
            Long secondSubmissionId,
            String secondStudentName,
            int similarityPercent
    ) {
    }

    public record RubricDimension(
            String name,
            BigDecimal average,
            int maximum
    ) {
    }

    public record AssignmentInsights(
            int highRiskCount,
            int mediumRiskCount,
            int reviewQualityIssues,
            int similarPairCount,
            BigDecimal classPeerAverage,
            List<RubricDimension> rubricDimensions,
            List<RiskStudent> riskStudents,
            List<SimilarSubmissionPair> similarSubmissions,
            List<InsightSignal> signals,
            LocalDateTime calculatedAt
    ) {
    }

    public record ReviewerReliabilityView(
            Long reviewerId,
            String reviewerName,
            int reviewCount,
            BigDecimal meanDeviation,
            BigDecimal signedBias,
            int reliabilityScore,
            String biasLabel,
            String reliabilityLevel
    ) {
    }

    public record ReviewGraphEdge(
            Long reviewerId,
            String reviewerName,
            Long authorId,
            String authorName,
            Long submissionId,
            BigDecimal score,
            boolean reciprocal
    ) {
    }

    public record ReciprocalPairView(
            Long firstReviewerId,
            String firstReviewerName,
            Long secondReviewerId,
            String secondReviewerName,
            BigDecimal firstScore,
            BigDecimal secondScore,
            int riskPercent
    ) {
    }

    public record ConfidenceGradeView(
            Long studentId,
            String studentName,
            BigDecimal average,
            BigDecimal lowerBound,
            BigDecimal upperBound,
            int confidencePercent,
            int reviewCount
    ) {
    }

    public record CredibilityInsightView(
            BigDecimal fairnessIndex,
            BigDecimal agreementRate,
            int reciprocalPairCount,
            int suspiciousReviewerCount,
            List<ReviewerReliabilityView> reviewers,
            List<ReciprocalPairView> reciprocalPairs,
            List<ConfidenceGradeView> confidenceGrades,
            List<ReviewGraphEdge> reviewEdges,
            LocalDateTime calculatedAt
    ) {
    }

    public record AiGradeSuggestionView(
            Long id,
            Long studentId,
            String studentName,
            String provider,
            String modelName,
            BigDecimal suggestedTeacherScore,
            int confidencePercent,
            String summary,
            List<String> strengths,
            List<String> concerns,
            List<String> evidence,
            Map<String, Integer> rubricSuggestions,
            boolean accepted,
            LocalDateTime generatedAt,
            LocalDateTime acceptedAt,
            String notice
    ) {
    }

    public record NotificationView(
            Long id,
            String type,
            String message,
            String objectType,
            Long objectId,
            boolean read,
            LocalDateTime createdAt
    ) {
    }

    public record AuditView(
            Long id,
            Long actorId,
            String actorRole,
            String action,
            String objectType,
            Long objectId,
            String result,
            String ip,
            String traceId,
            LocalDateTime createdAt
    ) {
    }

    public record CsvExport(String filename, String content, List<Object> ignored) {
    }
}
