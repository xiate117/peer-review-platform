package com.example.peerreview.service;

import com.example.peerreview.api.ApiModels.AssignmentRequest;
import com.example.peerreview.api.ApiModels.AssignmentView;
import com.example.peerreview.domain.Assignment;
import com.example.peerreview.domain.Course;
import com.example.peerreview.domain.CourseMember;
import com.example.peerreview.domain.DomainEnums.AssignmentStatus;
import com.example.peerreview.domain.DomainEnums.Role;
import com.example.peerreview.exception.BusinessException;
import com.example.peerreview.repository.AssignmentRepository;
import com.example.peerreview.repository.CourseMemberRepository;
import com.example.peerreview.security.CurrentUser;
import com.example.peerreview.security.UserPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class AssignmentService {

    private final AssignmentRepository assignmentRepository;
    private final CourseMemberRepository memberRepository;
    private final CourseService courseService;
    private final AccessService accessService;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public AssignmentService(
            AssignmentRepository assignmentRepository,
            CourseMemberRepository memberRepository,
            CourseService courseService,
            AccessService accessService,
            NotificationService notificationService,
            AuditService auditService,
            ObjectMapper objectMapper
    ) {
        this.assignmentRepository = assignmentRepository;
        this.memberRepository = memberRepository;
        this.courseService = courseService;
        this.accessService = accessService;
        this.notificationService = notificationService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public AssignmentView create(Long courseId, AssignmentRequest request) {
        Course course = courseService.requireCourse(courseId);
        accessService.requireCourseTeacher(course, CurrentUser.require());
        validateRequest(request);
        Assignment assignment = new Assignment();
        assignment.setCourse(course);
        apply(assignment, request);
        assignment.setStatus(AssignmentStatus.DRAFT);
        assignmentRepository.save(assignment);
        auditService.record("ASSIGNMENT_CREATED", "ASSIGNMENT", assignment.getId(), "SUCCESS");
        return view(assignment);
    }

    @Transactional
    public AssignmentView update(Long id, AssignmentRequest request) {
        Assignment assignment = requireAssignment(id);
        accessService.requireCourseTeacher(assignment.getCourse(), CurrentUser.require());
        if (assignment.getStatus() != AssignmentStatus.DRAFT) {
            throw BusinessException.conflict("已发布作业不能修改核心规则");
        }
        validateRequest(request);
        apply(assignment, request);
        assignmentRepository.save(assignment);
        auditService.record("ASSIGNMENT_UPDATED", "ASSIGNMENT", id, "SUCCESS");
        return view(assignment);
    }

    @Transactional
    public AssignmentView publish(Long id) {
        Assignment assignment = requireAssignment(id);
        accessService.requireCourseTeacher(assignment.getCourse(), CurrentUser.require());
        if (assignment.getStatus() != AssignmentStatus.DRAFT) {
            throw BusinessException.conflict("作业已发布");
        }
        assignment.setStatus(AssignmentStatus.PUBLISHED);
        assignmentRepository.save(assignment);
        for (CourseMember member : memberRepository.findAllByCourseIdAndActiveTrueOrderByGroupNameAscStudentDisplayNameAsc(assignment.getCourse().getId())) {
            notificationService.create(member.getStudent(), "ASSIGNMENT", "新作业已发布：" + assignment.getTitle(),
                    "ASSIGNMENT", assignment.getId());
        }
        auditService.record("ASSIGNMENT_PUBLISHED", "ASSIGNMENT", id, "SUCCESS");
        return view(assignment);
    }

    @Transactional(readOnly = true)
    public List<AssignmentView> list(Long courseId) {
        Course course = courseService.requireCourse(courseId);
        UserPrincipal user = CurrentUser.require();
        accessService.requireCourseAccess(course, user);
        List<Assignment> assignments = user.role() == Role.STUDENT
                ? assignmentRepository.findAllByCourseIdAndStatusNotOrderByIdDesc(courseId, AssignmentStatus.DRAFT)
                : assignmentRepository.findAllByCourseIdOrderByIdDesc(courseId);
        return assignments.stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public List<AssignmentView> listAccessible() {
        UserPrincipal user = CurrentUser.require();
        if (user.role() == Role.ADMIN) {
            return assignmentRepository.findAll().stream().map(this::view).toList();
        }
        List<Long> courseIds = user.role() == Role.TEACHER
                ? courseService.listMine().stream().map(c -> c.id()).toList()
                : memberRepository.findAllByStudentIdAndActiveTrue(user.id()).stream()
                .map(item -> item.getCourse().getId()).distinct().toList();
        if (courseIds.isEmpty()) {
            return List.of();
        }
        List<Assignment> assignments = user.role() == Role.STUDENT
                ? assignmentRepository.findAllByCourseIdInAndStatusNotOrderByIdDesc(courseIds, AssignmentStatus.DRAFT)
                : assignmentRepository.findAllByCourseIdInAndStatusNotOrderByIdDesc(courseIds, AssignmentStatus.DRAFT);
        if (user.role() == Role.TEACHER) {
            assignments = courseIds.stream()
                    .flatMap(courseId -> assignmentRepository.findAllByCourseIdOrderByIdDesc(courseId).stream())
                    .toList();
        }
        return assignments.stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public AssignmentView get(Long id) {
        Assignment assignment = requireAssignment(id);
        UserPrincipal user = CurrentUser.require();
        accessService.requireCourseAccess(assignment.getCourse(), user);
        if (user.role() == Role.STUDENT && assignment.getStatus() == AssignmentStatus.DRAFT) {
            throw BusinessException.notFound("作业不存在");
        }
        return view(assignment);
    }

    @Transactional(readOnly = true)
    public Assignment requireAssignment(Long id) {
        return assignmentRepository.findById(id).orElseThrow(() -> BusinessException.notFound("作业不存在"));
    }

    public Map<String, Integer> parseRubric(Assignment assignment) {
        try {
            return objectMapper.readValue(assignment.getRubricJson(), new TypeReference<>() {
            });
        } catch (JsonProcessingException ex) {
            throw BusinessException.badRequest("评分量表数据损坏");
        }
    }

    private void validateRequest(AssignmentRequest request) {
        if (!request.publishAt().isBefore(request.submitDueAt())
                || !request.submitDueAt().isBefore(request.reviewDueAt())) {
            throw BusinessException.badRequest("时间顺序必须为发布时间早于提交截止，提交截止早于互评截止");
        }
        if (request.teacherWeight() + request.reviewWeight() != 100) {
            throw BusinessException.badRequest("教师权重与互评权重之和必须为 100");
        }
        if (request.rubric().isEmpty() || request.rubric().values().stream().anyMatch(weight -> weight == null || weight <= 0)) {
            throw BusinessException.badRequest("评分量表维度权重必须为正数");
        }
        int total = request.rubric().values().stream().mapToInt(Integer::intValue).sum();
        if (total != 100) {
            throw BusinessException.badRequest("评分量表维度权重之和必须为 100");
        }
    }

    private void apply(Assignment assignment, AssignmentRequest request) {
        assignment.setTitle(request.title().trim());
        assignment.setDescription(request.description().trim());
        assignment.setPublishAt(request.publishAt());
        assignment.setSubmitDueAt(request.submitDueAt());
        assignment.setReviewDueAt(request.reviewDueAt());
        assignment.setReviewCount(request.reviewCount());
        assignment.setTeacherWeight(request.teacherWeight());
        assignment.setReviewWeight(request.reviewWeight());
        assignment.setAnonymous(request.anonymous());
        try {
            assignment.setRubricJson(objectMapper.writeValueAsString(request.rubric()));
        } catch (JsonProcessingException ex) {
            throw BusinessException.badRequest("评分量表格式错误");
        }
    }

    private AssignmentView view(Assignment assignment) {
        return new AssignmentView(
                assignment.getId(),
                assignment.getCourse().getId(),
                assignment.getCourse().getName(),
                assignment.getTitle(),
                assignment.getDescription(),
                assignment.getPublishAt(),
                assignment.getSubmitDueAt(),
                assignment.getReviewDueAt(),
                assignment.getReviewCount(),
                assignment.getTeacherWeight(),
                assignment.getReviewWeight(),
                assignment.isAnonymous(),
                parseRubric(assignment),
                assignment.getStatus()
        );
    }
}
