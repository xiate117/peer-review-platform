package com.example.peerreview;

import com.example.peerreview.domain.*;
import com.example.peerreview.repository.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockPart;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PeerReviewWorkflowIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired UserAccountRepository userRepository;
    @Autowired AuthTokenRepository tokenRepository;
    @Autowired CourseRepository courseRepository;
    @Autowired CourseMemberRepository memberRepository;
    @Autowired AssignmentRepository assignmentRepository;
    @Autowired SubmissionRepository submissionRepository;
    @Autowired ReviewTaskRepository reviewTaskRepository;
    @Autowired ReviewRecordRepository reviewRecordRepository;
    @Autowired AiGradeSuggestionRepository aiGradeSuggestionRepository;
    @Autowired FinalGradeRepository gradeRepository;
    @Autowired NotificationRepository notificationRepository;
    @Autowired AuditLogRepository auditLogRepository;
    @Autowired BusinessEventRepository eventRepository;

    private UserAccount teacher;
    private List<UserAccount> students;

    @BeforeEach
    void setUp() {
        clearData();
        createUser("admin_test", "测试管理员", DomainEnums.Role.ADMIN);
        teacher = createUser("teacher_test", "测试教师", DomainEnums.Role.TEACHER);
        students = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            students.add(createUser("student_test_" + i, "测试学生" + i, DomainEnums.Role.STUDENT));
        }
    }

    @AfterEach
    void tearDown() {
        clearData();
    }

    @Test
    void completePeerReviewGradeAndReportWorkflow() throws Exception {
        mockMvc.perform(get("/m"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("/index.html"));

        String adminToken = login("admin_test", "admin123");
        String teacherToken = login("teacher_test", "teacher123");

        MvcResult courseResult = mockMvc.perform(post("/api/courses")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "code", "TEST-101",
                                "name", "测试课程",
                                "term", "2026 秋",
                                "teacherId", teacher.getId()
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long courseId = body(courseResult).get("id").asLong();

        for (int i = 0; i < students.size(); i++) {
            UserAccount student = students.get(i);
            mockMvc.perform(post("/api/courses/{id}/members", courseId)
                            .header("Authorization", bearer(teacherToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of(
                                    "studentId", student.getId(),
                                    "groupName", "第 " + (i / 3 + 1) + " 组",
                                    "groupLeader", i % 3 == 0
                            ))))
                    .andExpect(status().isOk());
        }

        LocalDateTime now = LocalDateTime.now();
        MvcResult assignmentResult = mockMvc.perform(post("/api/courses/{id}/assignments", courseId)
                        .header("Authorization", bearer(teacherToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "title", "集成测试互评作业",
                                "description", "用于验证完整互评闭环",
                                "publishAt", now.minusDays(10).withNano(0).toString(),
                                "submitDueAt", now.minusDays(1).withNano(0).toString(),
                                "reviewDueAt", now.plusDays(2).withNano(0).toString(),
                                "reviewCount", 2,
                                "teacherWeight", 70,
                                "reviewWeight", 30,
                                "anonymous", true,
                                "rubric", Map.of("内容完整性", 30, "规范性", 20, "技术质量", 30, "表达清晰度", 20)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long assignmentId = body(assignmentResult).get("id").asLong();

        mockMvc.perform(post("/api/assignments/{id}/publish", assignmentId)
                        .header("Authorization", bearer(teacherToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        for (int i = 0; i < students.size(); i++) {
            Submission submission = new Submission();
            submission.setAssignment(assignmentRepository.findById(assignmentId).orElseThrow());
            submission.setStudent(students.get(i));
            submission.setVersionNo(1);
            submission.setContent("集成测试需求分析提交，包含用户角色、业务流程、验收标准和异常处理。编号 " + (i + 1));
            submission.setCurrentVersion(true);
            submission.setStatus(DomainEnums.SubmissionStatus.SUBMITTED);
            submission.setSubmittedAt(now.minusDays(2));
            submissionRepository.save(submission);
        }

        mockMvc.perform(post("/api/assignments/{id}/review-tasks", assignmentId)
                        .header("Authorization", bearer(teacherToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generated").value(12));

        List<Map<String, Object>> scores = List.of(Map.of(
                "内容完整性", 25,
                "规范性", 17,
                "技术质量", 25,
                "表达清晰度", 17
        ));
        for (int i = 0; i < students.size(); i++) {
            String studentToken = login(students.get(i).getLoginName(), "student123");
            MvcResult tasksResult = mockMvc.perform(get("/api/review-tasks/my")
                            .header("Authorization", bearer(studentToken)))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode tasks = body(tasksResult);
            for (JsonNode task : tasks) {
                mockMvc.perform(post("/api/review-tasks/{id}/submit", task.get("id").asLong())
                                .header("Authorization", bearer(studentToken))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json(Map.of(
                                        "scores", scores.get(0),
                                        "comment", "代码结构清晰，需求说明完整，建议补充异常流程。"
                                ))))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.status").value("COMPLETED"))
                        .andExpect(jsonPath("$.totalScore").value(84.0));
            }
        }

        mockMvc.perform(get("/api/assignments/{id}/insights", assignmentId)
                        .header("Authorization", bearer(teacherToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.highRiskCount").value(0))
                .andExpect(jsonPath("$.mediumRiskCount").value(0))
                .andExpect(jsonPath("$.reviewQualityIssues").value(0))
                .andExpect(jsonPath("$.classPeerAverage").value(84.0))
                .andExpect(jsonPath("$.rubricDimensions.length()").value(4))
                .andExpect(jsonPath("$.similarPairCount").value(5));
        mockMvc.perform(get("/api/assignments/{id}/credibility", assignmentId)
                        .header("Authorization", bearer(teacherToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewers.length()").value(5))
                .andExpect(jsonPath("$.confidenceGrades.length()").value(6))
                .andExpect(jsonPath("$.reviewEdges.length()").value(12))
                .andExpect(jsonPath("$.reciprocalPairCount").isNumber())
                .andExpect(jsonPath("$.fairnessIndex").isNumber());

        MvcResult aiResult = mockMvc.perform(post(
                                "/api/assignments/{assignmentId}/ai-grading/{studentId}",
                                assignmentId,
                                students.get(0).getId()
                        )
                        .header("Authorization", bearer(teacherToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("DEMO"))
                .andExpect(jsonPath("$.modelName").value("local-demo-v1"))
                .andExpect(jsonPath("$.suggestedTeacherScore").isNumber())
                .andExpect(jsonPath("$.confidencePercent").isNumber())
                .andExpect(jsonPath("$.rubricSuggestions").isNotEmpty())
                .andExpect(jsonPath("$.accepted").value(false))
                .andReturn();
        long aiSuggestionId = body(aiResult).get("id").asLong();

        mockMvc.perform(get("/api/assignments/{id}/ai-grading", assignmentId)
                        .header("Authorization", bearer(teacherToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].studentId").value(students.get(0).getId()));
        mockMvc.perform(post("/api/ai-grading/{id}/accept", aiSuggestionId)
                        .header("Authorization", bearer(teacherToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(true))
                .andExpect(jsonPath("$.acceptedAt").isNotEmpty());

        mockMvc.perform(get("/api/assignments/{id}/dashboard", assignmentId)
                        .header("Authorization", bearer(teacherToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligibleStudents").value(6))
                .andExpect(jsonPath("$.validSubmissions").value(6))
                .andExpect(jsonPath("$.reviewTasks").value(12))
                .andExpect(jsonPath("$.completedReviewTasks").value(12))
                .andExpect(jsonPath("$.reviewCoverage").value(100.0));

        MvcResult workbenchResult = mockMvc.perform(get("/api/assignments/{id}/grade-workbench", assignmentId)
                        .header("Authorization", bearer(teacherToken)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode workbench = body(workbenchResult);
        for (JsonNode item : workbench) {
            mockMvc.perform(post("/api/assignments/{id}/grades", assignmentId)
                            .header("Authorization", bearer(teacherToken))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of(
                                    "studentId", item.get("studentId").asLong(),
                                    "teacherScore", 80,
                                    "comment", "教师复核通过，满足要求。"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.finalScore").value(81.2));
        }

        mockMvc.perform(post("/api/assignments/{id}/publish-grades", assignmentId)
                        .header("Authorization", bearer(teacherToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.published").value(6));

        String studentToken = login("student_test_1", "student123");
        mockMvc.perform(get("/api/assignments/{id}/insights", assignmentId)
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/assignments/{id}/credibility", assignmentId)
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/assignments/{id}/ai-grading/{studentId}", assignmentId, students.get(0).getId())
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/grades/my").header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].finalScore").value(81.2))
                .andExpect(jsonPath("$[0].status").value("PUBLISHED"));
        mockMvc.perform(get("/api/grades/{id}/feedback", assignmentId)
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isNotEmpty())
                .andExpect(jsonPath("$.items[0].anonymousLabel").value("匿名评审 1"))
                .andExpect(jsonPath("$.items[0].reviewer").doesNotExist());

        mockMvc.perform(get("/api/audit").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].traceId").isNotEmpty());
    }

    @Test
    void submissionVersioningAndFileAuthorizationAreEnforced() throws Exception {
        Course course = createCourse("FILE-101", "文件测试课程");
        addMembers(course);
        Assignment assignment = createPublishedAssignment(
                course,
                "文件提交测试",
                LocalDateTime.now().minusHours(1),
                LocalDateTime.now().plusDays(3),
                LocalDateTime.now().plusDays(5)
        );

        String studentToken = login(students.get(0).getLoginName(), "student123");
        MockMultipartFile file = new MockMultipartFile(
                "file", "report.pdf", "application/pdf", "%PDF-test".getBytes(StandardCharsets.UTF_8)
        );
        MvcResult first = mockMvc.perform(multipart("/api/assignments/{id}/submissions", assignment.getId())
                        .file(file)
                        .part(new MockPart("content", "第一版说明".getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versionNo").value(1))
                .andReturn();
        long firstSubmissionId = body(first).get("id").asLong();

        mockMvc.perform(multipart("/api/assignments/{id}/submissions", assignment.getId())
                        .part(new MockPart("content", "第二版说明".getBytes(StandardCharsets.UTF_8)))
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versionNo").value(2));

        assertThat(submissionRepository.findByAssignmentIdAndStudentIdAndCurrentVersionTrue(
                assignment.getId(), students.get(0).getId())).isPresent();
        assertThat(submissionRepository.findAllByAssignmentIdAndStudentIdOrderByVersionNoDesc(
                assignment.getId(), students.get(0).getId())).hasSize(2);

        mockMvc.perform(get("/api/submissions/{id}/file", firstSubmissionId)
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk());

        String otherStudentToken = login(students.get(1).getLoginName(), "student123");
        mockMvc.perform(get("/api/submissions/{id}/file", firstSubmissionId)
                        .header("Authorization", bearer(otherStudentToken)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/users").header("Authorization", bearer(studentToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidCredentialsAndInvalidAssignmentAreRejected() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", "teacher_test", "password", "wrong"))))
                .andExpect(status().isUnauthorized());

        String teacherToken = login("teacher_test", "teacher123");
        Course course = createCourse("VALID-101", "校验课程");
        LocalDateTime now = LocalDateTime.now();
        mockMvc.perform(post("/api/courses/{id}/assignments", course.getId())
                        .header("Authorization", bearer(teacherToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "title", "非法时间作业",
                                "description", "测试时间顺序校验",
                                "publishAt", now.plusDays(2).toString(),
                                "submitDueAt", now.plusDays(1).toString(),
                                "reviewDueAt", now.plusDays(3).toString(),
                                "reviewCount", 2,
                                "teacherWeight", 60,
                                "reviewWeight", 30,
                                "anonymous", true,
                                "rubric", Map.of("内容", 60, "表达", 40)
                        ))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void accountLocksAfterFiveFailedLogins() throws Exception {
        for (int attempt = 1; attempt <= 4; attempt++) {
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("username", "student_test_1", "password", "wrong"))))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", "student_test_1", "password", "wrong"))))
                .andExpect(status().isLocked());
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", "student_test_1", "password", "student123"))))
                .andExpect(status().isLocked());
    }

    @Test
    void adminAccountNotificationUpdateAndExportEndpointsAreCovered() throws Exception {
        String adminToken = login("admin_test", "admin123");
        String teacherToken = login("teacher_test", "teacher123");

        MvcResult createdUser = mockMvc.perform(post("/api/admin/users")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "username", "created_student",
                                "displayName", "新建学生",
                                "password", "student123",
                                "role", "STUDENT"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("created_student"))
                .andReturn();
        long createdUserId = body(createdUser).get("id").asLong();

        mockMvc.perform(get("/api/admin/users").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.username == 'created_student')]").exists());
        mockMvc.perform(get("/api/directory/teachers").header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/directory/students").header("Authorization", bearer(teacherToken)))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/admin/users/{id}/status", createdUserId)
                        .queryParam("active", "false")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        Course course = createCourse("NOTICE-101", "通知课程");
        addMembers(course);
        LocalDateTime now = LocalDateTime.now();
        MvcResult createdAssignment = mockMvc.perform(post("/api/courses/{id}/assignments", course.getId())
                        .header("Authorization", bearer(teacherToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "title", "通知与导出测试作业",
                                "description", "测试通知、更新和导出接口",
                                "publishAt", now.minusHours(1).withNano(0).toString(),
                                "submitDueAt", now.plusDays(2).withNano(0).toString(),
                                "reviewDueAt", now.plusDays(3).withNano(0).toString(),
                                "reviewCount", 1,
                                "teacherWeight", 60,
                                "reviewWeight", 40,
                                "anonymous", true,
                                "rubric", Map.of("内容", 60, "表达", 40)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long assignmentId = body(createdAssignment).get("id").asLong();

        mockMvc.perform(put("/api/assignments/{id}", assignmentId)
                        .header("Authorization", bearer(teacherToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "title", "通知与导出测试作业（更新）",
                                "description", "更新后的说明",
                                "publishAt", now.minusHours(1).withNano(0).toString(),
                                "submitDueAt", now.plusDays(2).withNano(0).toString(),
                                "reviewDueAt", now.plusDays(3).withNano(0).toString(),
                                "reviewCount", 1,
                                "teacherWeight", 60,
                                "reviewWeight", 40,
                                "anonymous", true,
                                "rubric", Map.of("内容", 60, "表达", 40)
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("通知与导出测试作业（更新）"));
        mockMvc.perform(post("/api/assignments/{id}/publish", assignmentId)
                        .header("Authorization", bearer(teacherToken)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/courses/{id}/assignments", course.getId())
                        .header("Authorization", bearer(teacherToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(assignmentId));
        mockMvc.perform(post("/api/assignments/{id}/review-tasks", assignmentId)
                        .header("Authorization", bearer(teacherToken)))
                .andExpect(status().isConflict());

        String studentToken = login(students.get(0).getLoginName(), "student123");
        MvcResult notifications = mockMvc.perform(get("/api/notifications")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isNotEmpty())
                .andReturn();
        long notificationId = body(notifications).get(0).get("id").asLong();
        mockMvc.perform(post("/api/notifications/{id}/read", notificationId)
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/assignments/{id}/export.csv", assignmentId)
                        .header("Authorization", bearer(teacherToken)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", MediaType.parseMediaType("text/csv;charset=UTF-8").toString()));
        mockMvc.perform(get("/api/grades/my").header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        mockMvc.perform(post("/api/auth/logout").header("Authorization", bearer(teacherToken)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/courses").header("Authorization", bearer(teacherToken)))
                .andExpect(status().isUnauthorized());
    }

    private UserAccount createUser(String login, String name, DomainEnums.Role role) {
        UserAccount user = new UserAccount();
        user.setLoginName(login);
        user.setDisplayName(name);
        user.setRole(role);
        user.setPasswordHash(passwordEncoder.encode(
                role == DomainEnums.Role.ADMIN ? "admin123" : role == DomainEnums.Role.TEACHER ? "teacher123" : "student123"
        ));
        user.setActive(true);
        return userRepository.save(user);
    }

    private Course createCourse(String code, String name) {
        Course course = new Course();
        course.setCode(code);
        course.setName(name);
        course.setTerm("2026 秋");
        course.setTeacher(teacher);
        course.setStatus(DomainEnums.CourseStatus.ACTIVE);
        return courseRepository.save(course);
    }

    private void addMembers(Course course) {
        for (int i = 0; i < students.size(); i++) {
            CourseMember member = new CourseMember();
            member.setCourse(course);
            member.setStudent(students.get(i));
            member.setGroupName("第 " + (i / 3 + 1) + " 组");
            member.setGroupLeader(i % 3 == 0);
            member.setActive(true);
            memberRepository.save(member);
        }
    }

    private Assignment createPublishedAssignment(
            Course course,
            String title,
            LocalDateTime publishAt,
            LocalDateTime submitDueAt,
            LocalDateTime reviewDueAt
    ) {
        Assignment assignment = new Assignment();
        assignment.setCourse(course);
        assignment.setTitle(title);
        assignment.setDescription("测试作业");
        assignment.setPublishAt(publishAt);
        assignment.setSubmitDueAt(submitDueAt);
        assignment.setReviewDueAt(reviewDueAt);
        assignment.setReviewCount(2);
        assignment.setTeacherWeight(70);
        assignment.setReviewWeight(30);
        assignment.setAnonymous(true);
        assignment.setRubricJson("{\"内容完整性\":30,\"规范性\":20,\"技术质量\":30,\"表达清晰度\":20}");
        assignment.setStatus(DomainEnums.AssignmentStatus.PUBLISHED);
        return assignmentRepository.save(assignment);
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return body(result).get("token").asText();
    }

    private JsonNode body(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private void clearData() {
        aiGradeSuggestionRepository.deleteAllInBatch();
        reviewRecordRepository.deleteAllInBatch();
        reviewTaskRepository.deleteAllInBatch();
        gradeRepository.deleteAllInBatch();
        submissionRepository.deleteAllInBatch();
        assignmentRepository.deleteAllInBatch();
        memberRepository.deleteAllInBatch();
        courseRepository.deleteAllInBatch();
        tokenRepository.deleteAllInBatch();
        notificationRepository.deleteAllInBatch();
        auditLogRepository.deleteAllInBatch();
        eventRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }
}
