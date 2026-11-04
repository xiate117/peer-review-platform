package com.example.peerreview.api;

import com.example.peerreview.api.ApiModels.SubmissionView;
import com.example.peerreview.service.SubmissionService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api")
public class SubmissionController {

    private final SubmissionService service;

    public SubmissionController(SubmissionService service) {
        this.service = service;
    }

    @PostMapping(
            value = "/assignments/{assignmentId}/submissions",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    @PreAuthorize("hasRole('STUDENT')")
    public SubmissionView submit(
            @PathVariable Long assignmentId,
            @RequestPart(value = "content", required = false) String content,
            @RequestPart(value = "file", required = false) MultipartFile file
    ) {
        return service.submit(assignmentId, content, file);
    }

    @GetMapping("/assignments/{assignmentId}/submissions")
    public List<SubmissionView> list(@PathVariable Long assignmentId) {
        return service.listForAssignment(assignmentId);
    }

    @GetMapping("/submissions/my")
    @PreAuthorize("hasRole('STUDENT')")
    public List<SubmissionView> mine() {
        return service.mySubmissions();
    }

    @GetMapping("/submissions/{id}/file")
    public ResponseEntity<Resource> download(@PathVariable Long id, HttpServletRequest request) {
        Resource resource = service.download(id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("submission-file", StandardCharsets.UTF_8)
                                .build().toString())
                .body(resource);
    }
}
