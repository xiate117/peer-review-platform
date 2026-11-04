package com.example.peerreview.service;

import com.example.peerreview.api.ApiModels.SubmissionView;
import com.example.peerreview.domain.*;
import com.example.peerreview.exception.BusinessException;
import com.example.peerreview.repository.SubmissionRepository;
import com.example.peerreview.repository.UserAccountRepository;
import com.example.peerreview.security.CurrentUser;
import com.example.peerreview.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class SubmissionService {

    private static final Set<String> ALLOWED_EXTENSIONS =
            Set.of("pdf", "doc", "docx", "txt", "md", "zip", "png", "jpg", "jpeg");

    private final SubmissionRepository submissionRepository;
    private final UserAccountRepository userRepository;
    private final AssignmentService assignmentService;
    private final AccessService accessService;
    private final AuditService auditService;
    private final Path storageRoot;

    public SubmissionService(
            SubmissionRepository submissionRepository,
            UserAccountRepository userRepository,
            AssignmentService assignmentService,
            AccessService accessService,
            AuditService auditService,
            @Value("${app.storage-root:./data/uploads}") String storageRoot
    ) {
        this.submissionRepository = submissionRepository;
        this.userRepository = userRepository;
        this.assignmentService = assignmentService;
        this.accessService = accessService;
        this.auditService = auditService;
        this.storageRoot = Paths.get(storageRoot).toAbsolutePath().normalize();
    }

    @Transactional
    public SubmissionView submit(Long assignmentId, String content, MultipartFile file) {
        UserPrincipal current = CurrentUser.require();
        if (current.role() != DomainEnums.Role.STUDENT) {
            throw BusinessException.forbidden("只有学生可以提交作业");
        }
        Assignment assignment = assignmentService.requireAssignment(assignmentId);
        accessService.requireMembership(assignment.getCourse(), current.id());
        LocalDateTime now = LocalDateTime.now();
        if (assignment.getStatus() != DomainEnums.AssignmentStatus.PUBLISHED) {
            throw BusinessException.conflict("当前作业状态不允许提交");
        }
        if (now.isBefore(assignment.getPublishAt())) {
            throw BusinessException.conflict("作业尚未开始");
        }
        if (!now.isBefore(assignment.getSubmitDueAt())) {
            throw BusinessException.conflict("作业已截止，不能提交");
        }

        String normalizedContent = content == null ? "" : content.trim();
        if (normalizedContent.isBlank() && (file == null || file.isEmpty())) {
            throw BusinessException.badRequest("请填写作业说明或上传附件");
        }
        StoredFile storedFile = storeFile(file);

        List<Submission> previousVersions = submissionRepository
                .findAllByAssignmentIdAndStudentIdOrderByVersionNoDesc(assignmentId, current.id());
        previousVersions.stream().filter(Submission::isCurrentVersion).forEach(item -> {
            item.setCurrentVersion(false);
            submissionRepository.save(item);
        });
        int nextVersion = previousVersions.isEmpty() ? 1 : previousVersions.get(0).getVersionNo() + 1;

        UserAccount student = userRepository.findById(current.id())
                .orElseThrow(() -> BusinessException.notFound("学生账号不存在"));
        Submission submission = new Submission();
        submission.setAssignment(assignment);
        submission.setStudent(student);
        submission.setVersionNo(nextVersion);
        submission.setContent(normalizedContent);
        submission.setFileName(storedFile.originalName());
        submission.setStoredPath(storedFile.storedPath());
        submission.setFileSize(storedFile.size());
        submission.setCurrentVersion(true);
        submission.setStatus(DomainEnums.SubmissionStatus.SUBMITTED);
        submission.setSubmittedAt(now);
        submissionRepository.save(submission);
        auditService.record("SUBMISSION_SUBMITTED", "SUBMISSION", submission.getId(), "SUCCESS");
        return view(submission);
    }

    @Transactional(readOnly = true)
    public List<SubmissionView> listForAssignment(Long assignmentId) {
        Assignment assignment = assignmentService.requireAssignment(assignmentId);
        UserPrincipal user = CurrentUser.require();
        accessService.requireCourseAccess(assignment.getCourse(), user);
        if (user.role() == DomainEnums.Role.STUDENT) {
            return submissionRepository.findByAssignmentIdAndStudentIdAndCurrentVersionTrue(assignmentId, user.id())
                    .stream().map(this::view).toList();
        }
        return submissionRepository.findAllByAssignmentIdAndCurrentVersionTrueOrderByStudentIdAsc(assignmentId)
                .stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public List<SubmissionView> mySubmissions() {
        return submissionRepository.findAllByStudentIdOrderBySubmittedAtDesc(CurrentUser.require().id())
                .stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public Resource download(Long submissionId) {
        Submission submission = submissionRepository.findById(submissionId)
                .orElseThrow(() -> BusinessException.notFound("提交不存在"));
        UserPrincipal user = CurrentUser.require();
        boolean owner = user.role() == DomainEnums.Role.STUDENT && submission.getStudent().getId().equals(user.id());
        if (!owner) {
            accessService.requireCourseTeacher(submission.getAssignment().getCourse(), user);
        }
        return loadResource(submission.getStoredPath());
    }

    @Transactional(readOnly = true)
    public Submission requireCurrentSubmission(Long assignmentId, Long studentId) {
        return submissionRepository.findByAssignmentIdAndStudentIdAndCurrentVersionTrue(assignmentId, studentId)
                .orElseThrow(() -> BusinessException.notFound("学生尚未提交有效作业"));
    }

    public Resource loadResource(String storedPath) {
        if (storedPath == null || storedPath.isBlank()) {
            throw BusinessException.notFound("该提交没有附件");
        }
        try {
            Path path = storageRoot.resolve(storedPath).normalize();
            if (!path.startsWith(storageRoot)) {
                throw BusinessException.forbidden("非法文件路径");
            }
            Resource resource = new UrlResource(path.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                throw BusinessException.notFound("附件不存在");
            }
            return resource;
        } catch (IOException ex) {
            throw BusinessException.notFound("附件无法读取");
        }
    }

    private StoredFile storeFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return new StoredFile(null, null, 0);
        }
        if (file.getSize() > 10L * 1024 * 1024) {
            throw BusinessException.badRequest("文件大小不能超过 10 MB");
        }
        String originalName = file.getOriginalFilename() == null ? "attachment" : file.getOriginalFilename();
        String extension = extensionOf(originalName);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw BusinessException.badRequest("不支持的文件类型：" + extension);
        }
        try {
            Files.createDirectories(storageRoot);
            String storedName = UUID.randomUUID().toString().replace("-", "") + "." + extension;
            Files.copy(file.getInputStream(), storageRoot.resolve(storedName), StandardCopyOption.REPLACE_EXISTING);
            return new StoredFile(originalName, storedName, file.getSize());
        } catch (IOException ex) {
            throw BusinessException.badRequest("文件保存失败");
        }
    }

    private String extensionOf(String filename) {
        int index = filename.lastIndexOf('.');
        if (index < 0 || index == filename.length() - 1) {
            throw BusinessException.badRequest("文件缺少扩展名");
        }
        return filename.substring(index + 1).toLowerCase(Locale.ROOT);
    }

    private SubmissionView view(Submission item) {
        return new SubmissionView(
                item.getId(),
                item.getAssignment().getId(),
                item.getAssignment().getTitle(),
                item.getStudent().getId(),
                item.getStudent().getDisplayName(),
                item.getVersionNo(),
                item.getContent(),
                item.getFileName(),
                item.getFileSize(),
                item.isCurrentVersion(),
                item.getStatus(),
                item.getSubmittedAt()
        );
    }

    private record StoredFile(String originalName, String storedPath, long size) {
    }
}
