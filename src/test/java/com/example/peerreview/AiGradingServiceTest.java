package com.example.peerreview;

import com.example.peerreview.api.ApiModels.AiGradeSuggestionView;
import com.example.peerreview.domain.*;
import com.example.peerreview.repository.AiGradeSuggestionRepository;
import com.example.peerreview.repository.ReviewRecordRepository;
import com.example.peerreview.repository.ReviewTaskRepository;
import com.example.peerreview.repository.SubmissionRepository;
import com.example.peerreview.security.UserPrincipal;
import com.example.peerreview.service.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiGradingServiceTest {

    @Mock AssignmentService assignmentService;
    @Mock AccessService accessService;
    @Mock GradeService gradeService;
    @Mock SubmissionRepository submissionRepository;
    @Mock ReviewTaskRepository taskRepository;
    @Mock ReviewRecordRepository recordRepository;
    @Mock AiGradeSuggestionRepository suggestionRepository;
    @Mock AuditService auditService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private AiGradingService service;
    private Assignment assignment;
    private Submission submission;
    private HttpServer server;

    @BeforeEach
    void setUp() {
        service = new AiGradingService(
                assignmentService,
                accessService,
                gradeService,
                submissionRepository,
                taskRepository,
                recordRepository,
                suggestionRepository,
                auditService,
                objectMapper
        );
        ReflectionTestUtils.setField(service, "aiMode", "demo");
        ReflectionTestUtils.setField(service, "baseUrl", "https://api.openai.com/v1");
        ReflectionTestUtils.setField(service, "apiKey", "");
        ReflectionTestUtils.setField(service, "modelName", "test-model");
        ReflectionTestUtils.setField(service, "timeoutSeconds", 5);
        ReflectionTestUtils.setField(service, "fallbackEnabled", true);

        UserPrincipal teacher = new UserPrincipal(
                10L,
                "teacher",
                "Teacher",
                DomainEnums.Role.TEACHER
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(teacher, null, List.of())
        );

        UserAccount teacherAccount = user(10L, "Teacher", DomainEnums.Role.TEACHER);
        Course course = new Course();
        course.setId(3L);
        course.setTeacher(teacherAccount);
        assignment = new Assignment();
        assignment.setId(7L);
        assignment.setCourse(course);
        assignment.setTitle("需求分析作业");
        assignment.setDescription("检查角色、流程、验收和异常处理。");
        assignment.setReviewCount(2);
        assignment.setStatus(DomainEnums.AssignmentStatus.GRADING);

        UserAccount author = user(1L, "Student01", DomainEnums.Role.STUDENT);
        submission = new Submission();
        submission.setId(31L);
        submission.setAssignment(assignment);
        submission.setStudent(author);
        submission.setCurrentVersion(true);
        submission.setContent("系统包含教师和学生两类用户，主流程包括提交、互评和终评。验收标准要求数据可追溯，异常提交需要提示，接口必须检查权限。");

        when(assignmentService.requireAssignment(7L)).thenReturn(assignment);
        when(assignmentService.parseRubric(assignment)).thenReturn(new LinkedHashMap<>(Map.of(
                "内容完整性", 30,
                "规范性", 20,
                "技术质量", 30,
                "表达清晰度", 20
        )));
        when(submissionRepository.findByAssignmentIdAndStudentIdAndCurrentVersionTrue(7L, 1L))
                .thenReturn(Optional.of(submission));
        when(gradeService.peerSummary(submission))
                .thenReturn(new GradeService.PeerSummary(2, BigDecimal.valueOf(84).setScale(2)));
        doAnswer(invocation -> {
            AiGradeSuggestion suggestion = invocation.getArgument(0);
            suggestion.setId(99L);
            suggestion.setCreatedAt(LocalDateTime.now());
            return suggestion;
        }).when(suggestionRepository).save(any(AiGradeSuggestion.class));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void generatesTransparentLocalBaselineWhenNoModelIsConfigured() {
        AiGradeSuggestionView result = service.generate(7L, 1L);

        assertThat(result.provider()).isEqualTo("DEMO");
        assertThat(result.modelName()).isEqualTo("local-demo-v1");
        assertThat(result.suggestedTeacherScore()).isBetween(BigDecimal.ZERO, BigDecimal.valueOf(100));
        assertThat(result.strengths()).isNotEmpty();
        assertThat(result.concerns()).isNotEmpty();
        assertThat(result.evidence()).isNotEmpty();
        assertThat(result.rubricSuggestions()).containsKeys("内容完整性", "规范性", "技术质量", "表达清晰度");
        assertThat(result.notice()).contains("本地演示模式");
    }

    @Test
    void callsOpenAiCompatibleEndpointAndExposesStructuredEvidence() throws Exception {
        startServer(200, remoteResponse(88.5, 79));
        when(taskRepository.findAllBySubmissionIdAndStatusNot(
                submission.getId(), DomainEnums.ReviewTaskStatus.CANCELLED
        )).thenReturn(List.of());
        ReflectionTestUtils.setField(service, "aiMode", "remote");
        ReflectionTestUtils.setField(service, "baseUrl", "http://127.0.0.1:" + server.getAddress().getPort() + "/v1");

        AiGradeSuggestionView result = service.generate(7L, 1L);

        assertThat(result.provider()).isEqualTo("REMOTE");
        assertThat(result.modelName()).isEqualTo("test-model");
        assertThat(result.suggestedTeacherScore()).isEqualByComparingTo("88.5");
        assertThat(result.confidencePercent()).isEqualTo(79);
        assertThat(result.strengths()).contains("角色和流程清晰");
        assertThat(result.concerns()).contains("缺少运行数据");
        assertThat(result.evidence()).contains("包含用户、流程和验收");
        assertThat(result.rubricSuggestions().get("内容完整性")).isEqualTo(27);
        assertThat(result.notice()).contains("外部AI模型");
    }

    @Test
    void fallsBackToLocalBaselineWhenRemoteModelFails() throws Exception {
        startServer(500, "{\"error\":\"unavailable\"}");
        when(taskRepository.findAllBySubmissionIdAndStatusNot(
                submission.getId(), DomainEnums.ReviewTaskStatus.CANCELLED
        )).thenReturn(List.of());
        ReflectionTestUtils.setField(service, "aiMode", "remote");
        ReflectionTestUtils.setField(service, "baseUrl", "http://127.0.0.1:" + server.getAddress().getPort() + "/v1");

        AiGradeSuggestionView result = service.generate(7L, 1L);

        assertThat(result.provider()).isEqualTo("DEMO");
        assertThat(result.notice()).contains("外部模型暂不可用");
    }

    private void startServer(int status, String responseBody) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            byte[] response = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
    }

    private String remoteResponse(double score, int confidence) throws Exception {
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("suggestedScore", score);
        content.put("confidencePercent", confidence);
        content.put("summary", "材料结构完整，建议教师复核运行数据。");
        content.put("strengths", List.of("角色和流程清晰"));
        content.put("concerns", List.of("缺少运行数据"));
        content.put("evidence", List.of("包含用户、流程和验收"));
        content.put("rubricSuggestions", Map.of(
                "内容完整性", 27,
                "规范性", 17,
                "技术质量", 26,
                "表达清晰度", 18
        ));
        Map<String, Object> response = Map.of(
                "model", "test-model",
                "choices", List.of(Map.of(
                        "message", Map.of(
                                "content", objectMapper.writeValueAsString(content)
                        )
                ))
        );
        return objectMapper.writeValueAsString(response);
    }

    private UserAccount user(Long id, String name, DomainEnums.Role role) {
        UserAccount user = new UserAccount();
        user.setId(id);
        user.setLoginName(name.toLowerCase());
        user.setDisplayName(name);
        user.setRole(role);
        user.setActive(true);
        return user;
    }
}
