package com.example.peerreview.service;

import com.example.peerreview.domain.*;
import com.example.peerreview.exception.BusinessException;
import com.example.peerreview.repository.CourseMemberRepository;
import com.example.peerreview.security.UserPrincipal;
import org.springframework.stereotype.Service;

@Service
public class AccessService {

    private final CourseMemberRepository memberRepository;

    public AccessService(CourseMemberRepository memberRepository) {
        this.memberRepository = memberRepository;
    }

    public void requireCourseAccess(Course course, UserPrincipal user) {
        if (user.role() == DomainEnums.Role.ADMIN) {
            return;
        }
        if (user.role() == DomainEnums.Role.TEACHER && course.getTeacher().getId().equals(user.id())) {
            return;
        }
        if (user.role() == DomainEnums.Role.STUDENT
                && memberRepository.existsByCourseIdAndStudentIdAndActiveTrue(course.getId(), user.id())) {
            return;
        }
        throw BusinessException.forbidden("无权访问该课程");
    }

    public void requireCourseTeacher(Course course, UserPrincipal user) {
        if (user.role() == DomainEnums.Role.TEACHER && course.getTeacher().getId().equals(user.id())) {
            return;
        }
        throw BusinessException.forbidden("只有课程负责教师可以执行该操作");
    }

    public CourseMember requireMembership(Course course, Long studentId) {
        return memberRepository.findByCourseIdAndStudentId(course.getId(), studentId)
                .filter(CourseMember::isActive)
                .orElseThrow(() -> BusinessException.forbidden("学生不在该课程名单中"));
    }
}
