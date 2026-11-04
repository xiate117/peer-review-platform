package com.example.peerreview.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "assignment")
public class Assignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @Column(nullable = false, length = 160)
    private String title;

    @Lob
    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String description;

    @Column(name = "publish_at", nullable = false)
    private LocalDateTime publishAt;

    @Column(name = "submit_due_at", nullable = false)
    private LocalDateTime submitDueAt;

    @Column(name = "review_due_at", nullable = false)
    private LocalDateTime reviewDueAt;

    @Column(name = "review_count", nullable = false)
    private int reviewCount = 2;

    @Column(name = "teacher_weight", nullable = false)
    private int teacherWeight = 70;

    @Column(name = "review_weight", nullable = false)
    private int reviewWeight = 30;

    @Column(nullable = false)
    private boolean anonymous = true;

    @Lob
    @Column(name = "rubric_json", nullable = false, columnDefinition = "LONGTEXT")
    private String rubricJson;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DomainEnums.AssignmentStatus status = DomainEnums.AssignmentStatus.DRAFT;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
