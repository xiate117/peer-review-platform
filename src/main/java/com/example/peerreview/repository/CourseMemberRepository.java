package com.example.peerreview.repository;

import com.example.peerreview.domain.CourseMember;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CourseMemberRepository extends JpaRepository<CourseMember, Long> {
    List<CourseMember> findAllByCourseIdAndActiveTrueOrderByGroupNameAscStudentDisplayNameAsc(Long courseId);

    List<CourseMember> findAllByStudentIdAndActiveTrue(Long studentId);

    Optional<CourseMember> findByCourseIdAndStudentId(Long courseId, Long studentId);

    boolean existsByCourseIdAndStudentIdAndActiveTrue(Long courseId, Long studentId);

    long countByCourseIdAndActiveTrue(Long courseId);
}
