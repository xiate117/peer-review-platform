package com.example.peerreview.repository;

import com.example.peerreview.domain.DomainEnums.ReviewTaskStatus;
import com.example.peerreview.domain.ReviewTask;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ReviewTaskRepository extends JpaRepository<ReviewTask, Long> {
    List<ReviewTask> findAllByReviewerIdOrderByAssignedAtDesc(Long reviewerId);

    List<ReviewTask> findAllByAssignmentIdOrderByIdAsc(Long assignmentId);

    List<ReviewTask> findAllBySubmissionIdAndStatusNot(Long submissionId, ReviewTaskStatus status);

    Optional<ReviewTask> findByIdAndReviewerId(Long id, Long reviewerId);

    boolean existsByAssignmentId(Long assignmentId);

    long countByAssignmentIdAndStatus(Long assignmentId, ReviewTaskStatus status);

    long countByAssignmentId(Long assignmentId);
}
