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
@Table(
        name = "submission",
        uniqueConstraints = @UniqueConstraint(name = "uk_submission_version", columnNames = {"assignment_id", "student_id", "version_no"})
)
public class Submission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assignment_id", nullable = false)
    private Assignment assignment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private UserAccount student;

    @Column(name = "version_no", nullable = false)
    private int versionNo;

    @Lob
    @Column(columnDefinition = "LONGTEXT")
    private String content;

    @Column(name = "file_name", length = 255)
    private String fileName;

    @Column(name = "stored_path", length = 500)
    private String storedPath;

    @Column(name = "file_size")
    private long fileSize;

    @Column(name = "current_version", nullable = false)
    private boolean currentVersion = true;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DomainEnums.SubmissionStatus status;

    @Column(name = "submitted_at", nullable = false)
    private LocalDateTime submittedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
