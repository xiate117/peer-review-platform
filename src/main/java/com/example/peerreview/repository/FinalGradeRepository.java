package com.example.peerreview.repository;

import com.example.peerreview.domain.DomainEnums.GradeStatus;
import com.example.peerreview.domain.FinalGrade;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FinalGradeRepository extends JpaRepository<FinalGrade, Long> {
    Optional<FinalGrade> findByAssignmentIdAndStudentId(Long assignmentId, Long studentId);

    List<FinalGrade> findAllByAssignmentIdOrderByStudentIdAsc(Long assignmentId);

    List<FinalGrade> findAllByAssignmentIdAndStatusOrderByStudentIdAsc(Long assignmentId, GradeStatus status);

    List<FinalGrade> findAllByStudentIdAndStatusOrderByPublishedAtDesc(Long studentId, GradeStatus status);
}
