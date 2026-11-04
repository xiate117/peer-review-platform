package com.example.peerreview.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "final_grade",
        uniqueConstraints = @UniqueConstraint(name = "uk_grade_student", columnNames = {"assignment_id", "student_id"})
)
public class FinalGrade {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assignment_id", nullable = false)
    private Assignment assignment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private UserAccount student;

    @Column(name = "teacher_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal teacherScore;

    @Column(name = "peer_average", nullable = false, precision = 5, scale = 2)
    private BigDecimal peerAverage;

    @Column(name = "final_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal finalScore;

    @Lob
    @Column(name = "grade_comment", columnDefinition = "LONGTEXT")
    private String comment;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DomainEnums.GradeStatus status = DomainEnums.GradeStatus.DRAFT;

    @Column(nullable = false)
    private int version = 1;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "published_at")
    private LocalDateTime publishedAt;
}
