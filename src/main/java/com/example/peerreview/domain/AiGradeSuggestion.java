package com.example.peerreview.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "ai_grade_suggestion",
        indexes = @Index(
                name = "idx_ai_grade_assignment_student",
                columnList = "assignment_id,student_id,created_at"
        )
)
public class AiGradeSuggestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assignment_id", nullable = false)
    private Assignment assignment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private UserAccount student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submission_id", nullable = false)
    private Submission submission;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "generated_by", nullable = false)
    private UserAccount generatedBy;

    @Column(nullable = false, length = 40)
    private String provider;

    @Column(name = "model_name", nullable = false, length = 80)
    private String modelName;

    @Column(name = "prompt_version", nullable = false, length = 40)
    private String promptVersion;

    @Column(name = "suggested_teacher_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal suggestedTeacherScore;

    @Column(name = "confidence_percent", nullable = false)
    private int confidencePercent;

    @Lob
    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String summary;

    @Lob
    @Column(name = "strengths_json", nullable = false, columnDefinition = "LONGTEXT")
    private String strengthsJson;

    @Lob
    @Column(name = "concerns_json", nullable = false, columnDefinition = "LONGTEXT")
    private String concernsJson;

    @Lob
    @Column(name = "evidence_json", nullable = false, columnDefinition = "LONGTEXT")
    private String evidenceJson;

    @Lob
    @Column(name = "rubric_json", nullable = false, columnDefinition = "LONGTEXT")
    private String rubricJson;

    @Lob
    @Column(name = "raw_response", columnDefinition = "LONGTEXT")
    private String rawResponse;

    @Column(nullable = false, length = 500)
    private String notice;

    @Column(name = "accepted_at")
    private LocalDateTime acceptedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
