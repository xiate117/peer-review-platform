package com.example.peerreview.repository;

import com.example.peerreview.domain.Assignment;
import com.example.peerreview.domain.DomainEnums.AssignmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {
    List<Assignment> findAllByCourseIdOrderByIdDesc(Long courseId);

    List<Assignment> findAllByCourseIdAndStatusNotOrderByIdDesc(Long courseId, AssignmentStatus status);

    List<Assignment> findAllByCourseIdInAndStatusNotOrderByIdDesc(List<Long> courseIds, AssignmentStatus status);
}
