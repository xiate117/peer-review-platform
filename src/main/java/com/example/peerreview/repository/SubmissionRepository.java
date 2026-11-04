package com.example.peerreview.repository;

import com.example.peerreview.domain.Submission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {
    Optional<Submission> findByAssignmentIdAndStudentIdAndCurrentVersionTrue(Long assignmentId, Long studentId);

    List<Submission> findAllByAssignmentIdAndCurrentVersionTrueOrderByStudentIdAsc(Long assignmentId);

    List<Submission> findAllByAssignmentIdAndStudentIdOrderByVersionNoDesc(Long assignmentId, Long studentId);

    List<Submission> findAllByStudentIdOrderBySubmittedAtDesc(Long studentId);

    long countByAssignmentIdAndCurrentVersionTrue(Long assignmentId);

    boolean existsByAssignmentIdAndCurrentVersionTrue(Long assignmentId);
}
