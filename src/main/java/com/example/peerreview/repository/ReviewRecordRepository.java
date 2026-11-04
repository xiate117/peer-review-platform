package com.example.peerreview.repository;

import com.example.peerreview.domain.ReviewRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ReviewRecordRepository extends JpaRepository<ReviewRecord, Long> {
    Optional<ReviewRecord> findByTaskId(Long taskId);

    List<ReviewRecord> findAllByTaskAssignmentId(Long assignmentId);

    List<ReviewRecord> findAllByTaskSubmissionId(Long submissionId);
}
