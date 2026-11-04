package com.example.peerreview.service;

import com.example.peerreview.api.ApiModels.*;
import com.example.peerreview.domain.Course;
import com.example.peerreview.domain.CourseMember;
import com.example.peerreview.domain.DomainEnums.CourseStatus;
import com.example.peerreview.domain.DomainEnums.Role;
import com.example.peerreview.domain.UserAccount;
import com.example.peerreview.exception.BusinessException;
import com.example.peerreview.repository.CourseMemberRepository;
import com.example.peerreview.repository.CourseRepository;
import com.example.peerreview.repository.UserAccountRepository;
import com.example.peerreview.security.CurrentUser;
import com.example.peerreview.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CourseService {

    private final CourseRepository courseRepository;
    private final CourseMemberRepository memberRepository;
    private final UserAccountRepository userRepository;
    private final AccessService accessService;
    private final AuditService auditService;

    public CourseService(
            CourseRepository courseRepository,
            CourseMemberRepository memberRepository,
            UserAccountRepository userRepository,
            AccessService accessService,
            AuditService auditService
    ) {
        this.courseRepository = courseRepository;
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
        this.accessService = accessService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<CourseView> listMine() {
        UserPrincipal user = CurrentUser.require();
        List<Course> courses = switch (user.role()) {
            case ADMIN -> courseRepository.findAllByOrderByIdDesc();
            case TEACHER -> courseRepository.findAllByTeacherIdOrderByIdDesc(user.id());
            case STUDENT -> memberRepository.findAllByStudentIdAndActiveTrue(user.id()).stream()
                    .map(CourseMember::getCourse)
                    .distinct()
                    .toList();
        };
        return courses.stream().map(this::view).toList();
    }

    @Transactional
    public CourseView create(CourseRequest request) {
        UserPrincipal current = CurrentUser.require();
        if (current.role() != Role.ADMIN) {
            throw BusinessException.forbidden("只有管理员可以创建课程");
        }
        UserAccount teacher = userRepository.findById(request.teacherId())
                .orElseThrow(() -> BusinessException.notFound("教师不存在"));
        if (teacher.getRole() != Role.TEACHER || !teacher.isActive()) {
            throw BusinessException.badRequest("课程负责人必须是有效教师账号");
        }
        Course course = new Course();
        course.setCode(request.code().trim());
        course.setName(request.name().trim());
        course.setTerm(request.term().trim());
        course.setTeacher(teacher);
        course.setStatus(CourseStatus.ACTIVE);
        courseRepository.save(course);
        auditService.record("COURSE_CREATED", "COURSE", course.getId(), "SUCCESS");
        return view(course);
    }

    @Transactional(readOnly = true)
    public List<MemberView> members(Long courseId) {
        Course course = requireCourse(courseId);
        accessService.requireCourseAccess(course, CurrentUser.require());
        return memberRepository.findAllByCourseIdAndActiveTrueOrderByGroupNameAscStudentDisplayNameAsc(courseId)
                .stream().map(this::memberView).toList();
    }

    @Transactional
    public MemberView addMember(Long courseId, MemberRequest request) {
        Course course = requireCourse(courseId);
        accessService.requireCourseTeacher(course, CurrentUser.require());
        if (memberRepository.findByCourseIdAndStudentId(courseId, request.studentId()).isPresent()) {
            throw BusinessException.conflict("学生已在本课程中");
        }
        UserAccount student = userRepository.findById(request.studentId())
                .orElseThrow(() -> BusinessException.notFound("学生不存在"));
        if (student.getRole() != Role.STUDENT || !student.isActive()) {
            throw BusinessException.badRequest("只能添加有效学生账号");
        }
        CourseMember member = new CourseMember();
        member.setCourse(course);
        member.setStudent(student);
        member.setGroupName(request.groupName());
        member.setGroupLeader(request.groupLeader());
        member.setActive(true);
        memberRepository.save(member);
        auditService.record("MEMBER_ADDED", "COURSE", courseId, "SUCCESS");
        return memberView(member);
    }

    @Transactional(readOnly = true)
    public Course requireCourse(Long courseId) {
        return courseRepository.findById(courseId).orElseThrow(() -> BusinessException.notFound("课程不存在"));
    }

    private CourseView view(Course course) {
        return new CourseView(
                course.getId(),
                course.getCode(),
                course.getName(),
                course.getTerm(),
                course.getTeacher().getId(),
                course.getTeacher().getDisplayName(),
                course.getStatus(),
                memberRepository.countByCourseIdAndActiveTrue(course.getId())
        );
    }

    private MemberView memberView(CourseMember member) {
        return new MemberView(
                member.getId(),
                member.getStudent().getId(),
                member.getStudent().getDisplayName(),
                member.getStudent().getLoginName(),
                member.getGroupName(),
                member.isGroupLeader()
        );
    }
}
