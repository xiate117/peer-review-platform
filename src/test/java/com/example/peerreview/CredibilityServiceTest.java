package com.example.peerreview;

import com.example.peerreview.api.ApiModels.CredibilityInsightView;
import com.example.peerreview.domain.Assignment;
import com.example.peerreview.domain.Course;
import com.example.peerreview.domain.DomainEnums;
import com.example.peerreview.domain.ReviewRecord;
import com.example.peerreview.domain.ReviewTask;
import com.example.peerreview.domain.Submission;
import com.example.peerreview.domain.UserAccount;
import com.example.peerreview.repository.ReviewRecordRepository;
import com.example.peerreview.repository.ReviewTaskRepository;
import com.example.peerreview.repository.SubmissionRepository;
import com.example.peerreview.security.UserPrincipal;
import com.example.peerreview.service.AccessService;
import com.example.peerreview.service.AssignmentService;
import com.example.peerreview.service.CredibilityService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CredibilityServiceTest {

    @Mock AssignmentService assignmentService;
    @Mock AccessService accessService;
    @Mock SubmissionRepository submissionRepository;
    @Mock ReviewTaskRepository taskRepository;
    @Mock ReviewRecordRepository recordRepository;

    private CredibilityService service;
    private Assignment assignment;

    @BeforeEach
    void setUp() {
        service = new CredibilityService(
                assignmentService,
                accessService,
                submissionRepository,
                taskRepository,
                recordRepository
        );
        UserPrincipal teacher = new UserPrincipal(
                99L,
                "teacher",
                "Teacher",
                DomainEnums.Role.TEACHER
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(teacher, null, List.of())
        );
        assignment = new Assignment();
        assignment.setId(7L);
        assignment.setCourse(new Course());
        when(assignmentService.requireAssignment(7L)).thenReturn(assignment);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void detectsReciprocalReviewsBiasAndConfidenceIntervals() {
        UserAccount firstAuthor = student(1L, "Student01");
        UserAccount secondAuthor = student(2L, "Student02");
        UserAccount reviewerOne = student(1L, "Student01");
        UserAccount reviewerTwo = student(2L, "Student02");
        UserAccount reviewerThree = student(3L, "Student03");
        Submission first = submission(11L, firstAuthor);
        Submission second = submission(12L, secondAuthor);

        List<ReviewRecord> records = List.of(
                record(first, reviewerTwo, 60),
                record(first, reviewerThree, 84),
                record(second, reviewerOne, 84),
                record(second, reviewerThree, 85)
        );
        List<ReviewTask> tasks = records.stream().map(ReviewRecord::getTask).toList();

        when(submissionRepository.findAllByAssignmentIdAndCurrentVersionTrueOrderByStudentIdAsc(7L))
                .thenReturn(List.of(first, second));
        when(taskRepository.findAllByAssignmentIdOrderByIdAsc(7L)).thenReturn(tasks);
        when(recordRepository.findAllByTaskAssignmentId(7L)).thenReturn(records);

        CredibilityInsightView result = service.analyze(7L);

        assertThat(result.reviewEdges()).hasSize(4);
        assertThat(result.reciprocalPairs()).hasSize(1);
        assertThat(result.reciprocalPairs().get(0).riskPercent()).isGreaterThanOrEqualTo(55);
        assertThat(result.suspiciousReviewerCount()).isEqualTo(1);
        assertThat(result.fairnessIndex()).isBetween(BigDecimal.ZERO, BigDecimal.valueOf(100));

        assertThat(result.reviewers())
                .anySatisfy(item -> {
                    assertThat(item.reviewerId()).isEqualTo(2L);
                    assertThat(item.signedBias()).isNotZero();
                    assertThat(item.reliabilityScore()).isLessThan(65);
                });
        assertThat(result.confidenceGrades())
                .filteredOn(item -> item.studentId().equals(1L))
                .singleElement()
                .satisfies(item -> {
                    assertThat(item.average()).isEqualByComparingTo("72.00");
                    assertThat(item.lowerBound()).isLessThan(item.average());
                    assertThat(item.upperBound()).isGreaterThan(item.average());
                    assertThat(item.reviewCount()).isEqualTo(2);
                });
    }

    @Test
    void returnsZeroFairnessWhenNoReviewRecordsExist() {
        UserAccount firstAuthor = student(1L, "Student01");
        UserAccount secondAuthor = student(2L, "Student02");
        Submission first = submission(21L, firstAuthor);
        Submission second = submission(22L, secondAuthor);

        when(submissionRepository.findAllByAssignmentIdAndCurrentVersionTrueOrderByStudentIdAsc(7L))
                .thenReturn(List.of(first, second));
        when(taskRepository.findAllByAssignmentIdOrderByIdAsc(7L)).thenReturn(List.of());
        when(recordRepository.findAllByTaskAssignmentId(7L)).thenReturn(List.of());

        CredibilityInsightView result = service.analyze(7L);

        assertThat(result.fairnessIndex()).isEqualByComparingTo("0.0");
        assertThat(result.agreementRate()).isEqualByComparingTo("0.00");
        assertThat(result.reviewers()).isEmpty();
        assertThat(result.reciprocalPairs()).isEmpty();
        assertThat(result.confidenceGrades()).hasSize(2);
        assertThat(result.confidenceGrades())
                .allSatisfy(item -> {
                    assertThat(item.reviewCount()).isZero();
                    assertThat(item.confidencePercent()).isEqualTo(35);
                });
    }

    @Test
    void lowersConfidenceForSingleReviewSample() {
        UserAccount author = student(1L, "Student01");
        UserAccount reviewer = student(2L, "Student02");
        Submission submission = submission(31L, author);
        ReviewRecord record = record(submission, reviewer, 84);

        when(submissionRepository.findAllByAssignmentIdAndCurrentVersionTrueOrderByStudentIdAsc(7L))
                .thenReturn(List.of(submission));
        when(taskRepository.findAllByAssignmentIdOrderByIdAsc(7L))
                .thenReturn(List.of(record.getTask()));
        when(recordRepository.findAllByTaskAssignmentId(7L))
                .thenReturn(List.of(record));

        CredibilityInsightView result = service.analyze(7L);

        assertThat(result.fairnessIndex()).isEqualByComparingTo("38.0");
        assertThat(result.reviewers()).hasSize(1);
        assertThat(result.reviewers().get(0).reliabilityScore()).isEqualTo(95);
        assertThat(result.confidenceGrades()).singleElement().satisfies(item -> {
            assertThat(item.average()).isEqualByComparingTo("84.00");
            assertThat(item.lowerBound()).isEqualByComparingTo("0");
            assertThat(item.upperBound()).isEqualByComparingTo("100");
            assertThat(item.confidencePercent()).isEqualTo(35);
        });
    }

    private UserAccount student(Long id, String name) {
        UserAccount user = new UserAccount();
        user.setId(id);
        user.setLoginName(name.toLowerCase());
        user.setDisplayName(name);
        user.setRole(DomainEnums.Role.STUDENT);
        return user;
    }

    private Submission submission(Long id, UserAccount author) {
        Submission submission = new Submission();
        submission.setId(id);
        submission.setAssignment(assignment);
        submission.setStudent(author);
        submission.setCurrentVersion(true);
        submission.setStatus(DomainEnums.SubmissionStatus.SUBMITTED);
        return submission;
    }

    private ReviewRecord record(Submission submission, UserAccount reviewer, int score) {
        ReviewTask task = new ReviewTask();
        task.setAssignment(assignment);
        task.setSubmission(submission);
        task.setReviewer(reviewer);
        task.setStatus(DomainEnums.ReviewTaskStatus.COMPLETED);

        ReviewRecord record = new ReviewRecord();
        record.setTask(task);
        record.setScoresJson("{}");
        record.setComment("Detailed review comment");
        record.setSubmittedAt(LocalDateTime.now());
        record.setTotalScore(BigDecimal.valueOf(score).setScale(2));
        return record;
    }
}
